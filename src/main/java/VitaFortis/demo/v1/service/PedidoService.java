package VitaFortis.demo.v1.service;

import VitaFortis.demo.exception.RevisaoDivergenteException;
import VitaFortis.demo.v1.dto.*;
import VitaFortis.demo.v1.entity.*;
import VitaFortis.demo.v1.enums.*;
import VitaFortis.demo.v1.integration.PagamentoGateway;
import VitaFortis.demo.v1.integration.PagBankSandboxClient;
import VitaFortis.demo.v1.repository.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Service
public class PedidoService {
    @org.springframework.beans.factory.annotation.Value("${PAGBANK_SANDBOX_ENABLED:false}")
    private boolean pagBankSandbox;
    @org.springframework.beans.factory.annotation.Value("${PAGBANK_SANDBOX_TOKEN:}")
    private String pagBankToken;
    private final CupomRegrasService regrasCupom;
    private static final BigDecimal CEM = new BigDecimal("100");

    private final PedidoRepository pedidos;
    private final UsuarioRepository usuarios;
    private final ProdutoRepository produtos;
    private final CupomRepository cupons;
    private final EnderecoService enderecos;
    private final FreteService fretes;
    private final PagamentoGateway pagamentos;
    private final CashbackService cashback;
    private final ApplicationEventPublisher eventos;
    private final CarrinhoService carrinhos;

    public PedidoService(PedidoRepository pedidos, UsuarioRepository usuarios, ProdutoRepository produtos,
                         CupomRepository cupons, EnderecoService enderecos, FreteService fretes,
                         PagamentoGateway pagamentos, CashbackService cashback, CupomRegrasService regrasCupom,
                         ApplicationEventPublisher eventos, CarrinhoService carrinhos) {
        this.regrasCupom = regrasCupom;
        this.pedidos = pedidos;
        this.usuarios = usuarios;
        this.produtos = produtos;
        this.cupons = cupons;
        this.enderecos = enderecos;
        this.fretes = fretes;
        this.pagamentos = pagamentos;
        this.cashback = cashback;
        this.eventos = eventos;
        this.carrinhos = carrinhos;
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED,
            noRollbackFor = RevisaoDivergenteException.class)
    public PedidoResponseDto criar(PedidoRequestDto dto, String emailAutenticado) {
        Usuario usuario = usuarioAutenticado(emailAutenticado);
        if (!usuario.getId().equals(dto.getUsuarioId())) {
            throw new AccessDeniedException("Nao e permitido criar pedido para outro usuario");
        }
        CarrinhoService.ResultadoReconciliacao reconciliacao = carrinhos.reconciliarParaPedido(usuario.getId(), emailAutenticado);
        Carrinho carrinho = reconciliacao.carrinho();
        if (dto.getRevisaoVersao() == null || !reconciliacao.alteracoesPreco().isEmpty()
                || !dto.getRevisaoVersao().equals(carrinho.getVersao())) {
            throw new RevisaoDivergenteException("A sacola mudou desde a revisão. Confira os valores atualizados antes de confirmar.");
        }
        validarSolicitacaoContraCarrinho(dto, carrinho);
        Pedido pedido = novoPedido(usuario, dto);
        BigDecimal subtotal = adicionarItens(pedido, dto.getItens());
        Cupom cupom = obterCupom(dto.getCupomId(), subtotal, true);
        BigDecimal desconto = calcularDesconto(cupom, subtotal);
        aplicarRecebimento(pedido, dto, subtotal.subtract(desconto));

        pedido.setCupomUtilizado(cupom);
        pedido.setSubtotal(subtotal);
        pedido.setDesconto(desconto);
        pedido.setTotal(subtotal.subtract(desconto).add(pedido.getFrete()).setScale(2, RoundingMode.HALF_UP));
        if (dto.getTotalRevisado() == null || dto.getTotalRevisado().compareTo(pedido.getTotal()) != 0) {
            throw new RevisaoDivergenteException("O valor do pedido mudou. Revise novamente antes de confirmar.");
        }
        adicionarHistorico(pedido, StatusCompra.PENDENTE, "Pedido criado e aguardando pagamento");

        if (!pagBankSandbox && dto.getCartaoCriptografado() != null) {
            throw new IllegalArgumentException("O cartão de sandbox não está habilitado.");
        }
        if (pagBankSandbox) {
            return cobrarSandbox(pedido, carrinho, usuario, dto.getCartaoCriptografado());
        }
        Pedido salvo = pedidos.save(pedido);
        PagamentoGateway.PagamentoPendente pagamento = pagamentos.iniciar(
                salvo.getId(), salvo.getTotal(), salvo.getFormaPagamento());
        salvo.setReferenciaPagamento(pagamento.referencia());
        Pedido finalizado = pedidos.save(salvo);
        carrinhos.esvaziarAposPedido(carrinho);
        publicarNotificacao(finalizado);
        return toDto(finalizado);
    }

    private PedidoResponseDto cobrarSandbox(Pedido pedido, Carrinho carrinho, Usuario usuario,
                                                  String criptograma) {
        String cpf = somenteDigitos(usuario.getCpf());
        if (cpf == null || cpf.length() != 11) {
            throw new IllegalArgumentException("Cadastre um CPF válido para pagar pelo PagBank.");
        }
        boolean pix = "PIX".equals(pedido.getFormaPagamento());
        if (!pix && (criptograma == null || criptograma.isBlank())) {
            throw new IllegalArgumentException("Preencha os dados do cartão antes de confirmar.");
        }
        String chave = java.util.UUID.nameUUIDFromBytes(
                (carrinho.getId() + ":" + carrinho.getCriadoEm() + ":" + carrinho.getVersao())
                        .getBytes(StandardCharsets.UTF_8)).toString();
        var cliente = clientePagBankSandbox();
        com.fasterxml.jackson.databind.JsonNode resposta;
        try {
            var comprador = new PagBankSandboxClient.Cliente(usuario.getNome(), usuario.getEmail(), cpf);
            resposta = pix ? cliente.criarPix(chave, pedido.getTotal(), comprador)
                    : cliente.criarCartao(chave, pedido.getTotal(), comprador, criptograma);
        } catch (org.springframework.web.client.RestClientException e) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_GATEWAY, "Resultado do pagamento não confirmado.");
        }
        var cobranca = resposta == null ? null : resposta.path("charges").path(0);
        String status = cobranca == null ? "" : cobranca.path("status").asText();
        if (cobranca == null || !chave.equals(resposta.path("reference_id").asText())
                || !cobranca.path("id").asText().startsWith("CHAR_")
                || cobranca.path("amount").path("value").asLong(-1)
                    != pedido.getTotal().movePointRight(2).longValueExact()
                || !"BRL".equals(cobranca.path("amount").path("currency").asText())
                || !java.util.Set.of("PAID", "DECLINED", "IN_ANALYSIS", "AUTHORIZED", "WAITING").contains(status)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_GATEWAY, "Resposta de pagamento não confirmada.");
        }
        pedido.setReferenciaPagamento(cobranca.path("id").asText());
        Pedido salvo = pedidos.save(pedido);
        PedidoResponseDto dto;
        if ("PAID".equals(status)) {
            dto = alterarStatus(salvo, StatusCompra.PAGAMENTO_APROVADO, "Pagamento aprovado no sandbox PagBank");
            carrinhos.esvaziarAposPedido(carrinho);
        } else if ("DECLINED".equals(status)) {
            dto = alterarStatus(salvo, StatusCompra.CANCELADO, "Pagamento recusado no sandbox PagBank");
            carrinho.setAtualizadoEm(java.time.LocalDateTime.now());
        } else {
            carrinhos.esvaziarAposPedido(carrinho);
            dto = toDto(salvo);
        }
        dto.setStatusPagBank(status);
        preencherPix(dto, cobranca);
        persistirPix(salvo, dto);
        return dto;
    }

    @Transactional
    public PedidoResponseDto conciliarSandbox(Long id, String email) {
        Usuario usuario = usuarioAutenticado(email);
        Pedido pedido = buscarParaAtualizacao(id);
        if (!pedido.getUsuario().getId().equals(usuario.getId())) {
            throw new AccessDeniedException("Acesso negado ao pedido");
        }
        if (!pagBankSandbox || !integradoPagBank(pedido)) {
            throw new IllegalArgumentException("Pedido sem cobrança de sandbox PagBank.");
        }
        if (pedido.getStatusPagamento() != StatusPagamento.PENDENTE) return toDto(pedido);
        com.fasterxml.jackson.databind.JsonNode cobranca;
        try {
            cobranca = clientePagBankSandbox().consultarCobranca(pedido.getReferenciaPagamento());
        } catch (org.springframework.web.client.RestClientException e) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_GATEWAY, "Não foi possível consultar o pagamento.");
        }
        if (cobranca == null || !pedido.getReferenciaPagamento().equals(cobranca.path("id").asText())
                || cobranca.path("amount").path("value").asLong(-1) != pedido.getTotal().movePointRight(2).longValueExact()
                || !"BRL".equals(cobranca.path("amount").path("currency").asText())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_GATEWAY, "Resposta de pagamento não confirmada.");
        }
        String status = cobranca.path("status").asText();
        PedidoResponseDto dto = switch (status) {
            case "PAID" -> alterarStatus(pedido, StatusCompra.PAGAMENTO_APROVADO, "Pagamento conciliado no sandbox PagBank");
            case "DECLINED", "CANCELED" -> alterarStatus(pedido, StatusCompra.CANCELADO, "Pagamento encerrado no sandbox PagBank");
            default -> toDto(pedido);
        };
        dto.setStatusPagBank(status);
        preencherPix(dto, cobranca);
        persistirPix(pedido, dto);
        return dto;
    }

    private static void preencherPix(PedidoResponseDto dto, com.fasterxml.jackson.databind.JsonNode cobranca) {
        if (!"PIX".equals(dto.getFormaPagamento()) || !"PENDENTE".equals(dto.getStatusPagamento())) return;
        var qr = cobranca.path("qr_code");
        String text = qr.path("text").asText("");
        if (!text.isBlank() && text.length() <= 4096) dto.setPixCopiaECola(text);
        for (var link : qr.path("links")) {
            String href = link.path("href").asText("");
            if ("image/png".equals(link.path("media").asText())
                    && href.matches("https://sandbox\\.api\\.pagseguro\\.com/qrcode/QRCO_[a-fA-F0-9-]{36}/png")) {
                dto.setPixQrCodeUrl(href);
                break;
            }
        }
    }

    private void persistirPix(Pedido pedido, PedidoResponseDto dto) {
        if (dto.getPixCopiaECola() != null) pedido.setPixCopiaECola(dto.getPixCopiaECola());
        if (dto.getPixQrCodeUrl() != null) pedido.setPixQrCodeUrl(dto.getPixQrCodeUrl());
        pedidos.save(pedido);
    }

    public String modoPagamento() {
        if (!pagBankSandbox) return "LOCAL_SIMULADO";
        return pagBankToken == null || pagBankToken.isBlank() ? "INDISPONIVEL" : "PAGBANK_SANDBOX";
    }

    public String chavePublicaCartaoSandbox() {
        if (!pagBankSandbox) return null;
        try {
            return clientePagBankSandbox().consultarChaveCartao();
        } catch (org.springframework.web.client.RestClientException | IllegalStateException e) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_GATEWAY, "Chave de cartão de sandbox indisponível.");
        }
    }

    private PagBankSandboxClient clientePagBankSandbox() {
        if (pagBankToken == null || pagBankToken.isBlank()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Sandbox de cartão indisponível.");
        }
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(15000);
        return new PagBankSandboxClient(org.springframework.web.client.RestClient.builder()
                .requestFactory(factory), pagBankToken);
    }

    @Transactional
    public PedidoResponseDto revisar(PedidoRequestDto dto, String emailAutenticado) {
        Usuario usuario = usuarioAutenticado(emailAutenticado);
        if (!usuario.getId().equals(dto.getUsuarioId())) throw new AccessDeniedException("Acesso negado ao pedido");
        CarrinhoService.ResultadoReconciliacao reconciliacao = carrinhos.reconciliarParaPedido(usuario.getId(), emailAutenticado);
        Carrinho carrinho = reconciliacao.carrinho();
        validarSolicitacaoContraCarrinho(dto, carrinho);
        Pedido pedido = novoPedido(usuario, dto);
        BigDecimal subtotal = BigDecimal.ZERO;
        var quantidades = new java.util.LinkedHashMap<Long, Integer>();
        for (var item : dto.getItens()) quantidades.merge(item.getProdutoId(), item.getQuantidade(), Math::addExact);
        for (var item : quantidades.entrySet()) {
            Produto produto = produtos.findByIdAndAtivoTrue(item.getKey())
                    .orElseThrow(() -> new IllegalArgumentException("Produto indisponivel: " + item.getKey()));
            if (produto.getQuantidadeEstoque() < item.getValue()) throw new IllegalArgumentException("Estoque insuficiente para " + produto.getNome());
            ItemCompra compra = criarItem(pedido, produto, item.getValue());
            pedido.getItems().add(compra);
            subtotal = subtotal.add(compra.getSubtotal());
        }
        Cupom cupom = obterCupom(dto.getCupomId(), subtotal, false);
        pedido.setCupomUtilizado(cupom);
        pedido.setSubtotal(subtotal);
        pedido.setDesconto(calcularDesconto(cupom, subtotal));
        aplicarRecebimento(pedido, dto, subtotal.subtract(pedido.getDesconto()));
        pedido.setTotal(subtotal.subtract(pedido.getDesconto()).add(pedido.getFrete()).setScale(2, RoundingMode.HALF_UP));
        PedidoResponseDto resposta = toDto(pedido);
        resposta.setRevisaoVersao(carrinho.getVersao());
        resposta.setPrecoAlterado(!reconciliacao.alteracoesPreco().isEmpty());
        resposta.setAlteracoesPreco(reconciliacao.alteracoesPreco());
        return resposta;
    }

    private void validarSolicitacaoContraCarrinho(PedidoRequestDto dto, Carrinho carrinho) {
        LinkedHashMap<Long, Integer> solicitados = new LinkedHashMap<>();
        for (ItemCompraRequestDto item : dto.getItens()) {
            solicitados.merge(item.getProdutoId(), item.getQuantidade(), Math::addExact);
        }
        LinkedHashMap<Long, Integer> atuais = new LinkedHashMap<>();
        for (CarrinhoItem item : carrinho.getItens()) atuais.put(item.getProduto().getId(), item.getQuantidade());
        if (atuais.isEmpty() || !atuais.equals(solicitados)) {
            throw new RevisaoDivergenteException("Os itens ou quantidades da sacola mudaram. Revise novamente antes de confirmar.");
        }
        Long cupomAtual = carrinho.getCupomCodigo() == null ? null : cupons.findByCodigoIgnoreCase(carrinho.getCupomCodigo())
                .map(Cupom::getId).orElse(null);
        if (!java.util.Objects.equals(cupomAtual, dto.getCupomId())) {
            throw new RevisaoDivergenteException("O cupom da sacola mudou. Revise novamente antes de confirmar.");
        }
    }

    @Transactional
    public PedidoResponseDto alterarStatus(Long id, StatusCompra novoStatus, String observacao) {
        Pedido pedido = buscarParaAtualizacao(id);
        if (integradoPagBank(pedido) && (novoStatus == StatusCompra.PAGAMENTO_APROVADO
                || novoStatus == StatusCompra.CANCELADO)) {
            throw new IllegalArgumentException("Este pagamento depende de confirmação do PagBank.");
        }
        return alterarStatus(pedido, novoStatus, observacao);
    }

    private boolean integradoPagBank(Pedido pedido) {
        return pedido.getReferenciaPagamento() != null && pedido.getReferenciaPagamento().startsWith("CHAR_");
    }

    private PedidoResponseDto alterarStatus(Pedido pedido, StatusCompra novoStatus, String observacao) {
        validarTransicao(pedido.getStatus(), novoStatus);
        if (novoStatus == StatusCompra.PAGAMENTO_APROVADO) {
            if (pedido.getStatusPagamento() == StatusPagamento.APROVADO) {
                throw new IllegalArgumentException("Pagamento do pedido ja foi aprovado");
            }
            pedido.setStatusPagamento(StatusPagamento.APROVADO);
            pedido.getItems().forEach(item -> {
                if (produtos.debitarEstoque(item.getProduto().getId(), item.getQuantidade()) == 0) {
                    throw new IllegalArgumentException("Estoque insuficiente para " + item.getProduto().getNome());
                }
                produtos.alterarTotalVendido(item.getProduto().getId(), item.getQuantidade());
            });
            cashback.creditarPedido(pedido);
        }
        if (novoStatus == StatusCompra.CANCELADO) {
            cancelar(pedido);
        }
        pedido.setStatus(novoStatus);
        adicionarHistorico(pedido, novoStatus, observacao);
        Pedido salvo = pedidos.save(pedido);
        publicarNotificacao(salvo);
        return toDto(salvo);
    }

    @Transactional
    public PedidoResponseDto confirmarPagamento(Long id, boolean aprovado, String observacao) {
        Pedido pedido = buscarParaAtualizacao(id);
        if (integradoPagBank(pedido)) {
            throw new IllegalArgumentException("Este pagamento depende de confirmação do PagBank.");
        }
        if (pedido.getStatusPagamento() != StatusPagamento.PENDENTE || pedido.getStatus() != StatusCompra.PENDENTE) {
            throw new IllegalArgumentException("Pagamento deste pedido ja foi processado");
        }
        String texto = observacao == null || observacao.isBlank()
                ? (aprovado ? "Pagamento simulado aprovado pelo administrador" : "Pagamento simulado recusado pelo administrador")
                : observacao.trim();
        return alterarStatus(pedido, aprovado ? StatusCompra.PAGAMENTO_APROVADO : StatusCompra.CANCELADO, texto);
    }

    @Transactional(readOnly = true)
    public List<PedidoResponseDto> listarUsuario(Long usuarioId, String emailAutenticado) {
        Usuario usuario = usuarioAutenticado(emailAutenticado);
        if (!usuario.getId().equals(usuarioId) && usuario.getTipo() != TipoUsuario.ADMIN) {
            throw new AccessDeniedException("Acesso negado aos pedidos");
        }
        return pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(usuarioId).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<PedidoResponseDto> listarTodos() {
        return pedidos.findAll().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public List<PedidoResponseDto> listarTodos(PedidoFiltroDto filtro) {
        if (filtro.inicio() != null && filtro.fim() != null && filtro.fim().isBefore(filtro.inicio())) {
            throw new IllegalArgumentException("A data final deve ser igual ou posterior a data inicial.");
        }
        String pagamento = filtro.pagamento() == null ? "" : filtro.pagamento().trim().toUpperCase(java.util.Locale.ROOT);
        if (!pagamento.isEmpty() && !java.util.Set.of("PIX", "CARTAO", "BOLETO").contains(pagamento)) {
            throw new IllegalArgumentException("Forma de pagamento invalida");
        }
        return pedidos.findAll((root, query, cb) -> {
            var filtros = new ArrayList<jakarta.persistence.criteria.Predicate>();
            if (filtro.numero() != null && !filtro.numero().isBlank())
                filtros.add(cb.like(root.get("id").as(String.class), contemLiteral(filtro.numero()), '!'));
            if (filtro.inicio() != null)
                filtros.add(cb.greaterThanOrEqualTo(root.get("dataPedido"), filtro.inicio().atStartOfDay()));
            // Limite exclusivo inclui todo o ultimo dia, independentemente da precisao do banco.
            if (filtro.fim() != null)
                filtros.add(cb.lessThan(root.get("dataPedido"), filtro.fim().plusDays(1).atStartOfDay()));
            if (filtro.cliente() != null && !filtro.cliente().isBlank()) {
                String cliente = contemLiteral(filtro.cliente().toLowerCase(java.util.Locale.ROOT));
                filtros.add(cb.or(cb.like(cb.lower(root.get("usuario").get("nome")), cliente, '!'),
                        cb.like(cb.lower(root.get("usuario").get("email")), cliente, '!')));
            }
            if (filtro.status() != null) filtros.add(cb.equal(root.get("status"), filtro.status()));
            if (filtro.recebimento() != null) filtros.add(cb.equal(root.get("formaRecebimento"), filtro.recebimento()));
            if (!pagamento.isEmpty()) filtros.add(cb.equal(root.get("formaPagamento"), pagamento));
            if (filtro.statusPagamento() != null) filtros.add(cb.equal(root.get("statusPagamento"), filtro.statusPagamento()));
            return cb.and(filtros.toArray(jakarta.persistence.criteria.Predicate[]::new));
        }).stream().map(this::toDto).toList();
    }

    private static String contemLiteral(String texto) {
        return "%" + texto.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    @Transactional(readOnly = true)
    public PedidoResponseDto acompanhar(Long id, String emailAutenticado) {
        Pedido pedido = buscar(id);
        Usuario atual = usuarioAutenticado(emailAutenticado);
        if (!pedido.getUsuario().getId().equals(atual.getId()) && atual.getTipo() != TipoUsuario.ADMIN) {
            throw new AccessDeniedException("Acesso negado ao pedido");
        }
        return toDto(pedido);
    }

    @Transactional(readOnly = true)
    public PedidoAdminDetalheDto detalharParaAdministracao(Long id) {
        Pedido pedido = buscar(id);
        String telefone = somenteDigitos(pedido.getUsuario().getTelefone());
        String url = null;
        if (!telefone.isBlank()) {
            if (!telefone.startsWith("55")) telefone = "55" + telefone;
            String mensagem = "Olá, " + pedido.getUsuario().getNome() + ". Aqui é a equipe Vita Fortis sobre o pedido #" +
                    pedido.getId() + ". Estamos organizando " +
                    (pedido.getFormaRecebimento() == FormaRecebimento.ENTREGA ? "a entrega própria" : "a retirada") +
                    ". Podemos confirmar as informações por aqui?";
            url = "https://wa.me/" + telefone + "?text=" +
                    URLEncoder.encode(mensagem, StandardCharsets.UTF_8).replace("+", "%20");
        }
        return new PedidoAdminDetalheDto(toDto(pedido), pedido.getUsuario().getNome(),
                pedido.getUsuario().getEmail(), pedido.getUsuario().getTelefone(),
                pedido.getEnderecoEntrega(), url);
    }

    private String somenteDigitos(String valor) {
        return valor == null ? "" : valor.replaceAll("\\D", "");
    }

    private Pedido novoPedido(Usuario usuario, PedidoRequestDto dto) {
        if (!java.util.Set.of("PIX", "CARTAO").contains(dto.getFormaPagamento().trim().toUpperCase())) {
            throw new IllegalArgumentException("Forma de pagamento invalida");
        }
        Pedido pedido = new Pedido();
        pedido.setUsuario(usuario);
        pedido.setStatus(StatusCompra.PENDENTE);
        pedido.setStatusPagamento(StatusPagamento.PENDENTE);
        pedido.setFormaPagamento(dto.getFormaPagamento().trim().toUpperCase());
        pedido.setItems(new ArrayList<>());
        pedido.setHistoricoStatus(new LinkedHashSet<>());
        return pedido;
    }

    private BigDecimal adicionarItens(Pedido pedido, List<ItemCompraRequestDto> solicitados) {
        BigDecimal subtotal = BigDecimal.ZERO;
        for (ItemCompraRequestDto solicitado : solicitados) {
            Produto produto = produtos.findByIdAndAtivoTrue(solicitado.getProdutoId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Produto indisponivel: " + solicitado.getProdutoId()));
            if (produto.getQuantidadeEstoque() < solicitado.getQuantidade()) {
                throw new IllegalArgumentException("Estoque insuficiente para " + produto.getNome());
            }
            ItemCompra item = criarItem(pedido, produto, solicitado.getQuantidade());
            pedido.getItems().add(item);
            subtotal = subtotal.add(item.getSubtotal());
        }
        return subtotal.setScale(2, RoundingMode.HALF_UP);
    }

    private ItemCompra criarItem(Pedido pedido, Produto produto, int quantidade) {
        BigDecimal preco = produto.getPrecoFinal();
        if (preco == null || preco.signum() <= 0) throw new IllegalArgumentException("Produto sem preco valido: " + produto.getNome());
        ItemCompra item = new ItemCompra();
        item.setPedido(pedido);
        item.setProduto(produto);
        item.setQuantidade(quantidade);
        item.setPrecoUnitario(preco);
        item.setSubtotal(preco.multiply(BigDecimal.valueOf(quantidade)).setScale(2, RoundingMode.HALF_UP));
        return item;
    }

    private void aplicarRecebimento(Pedido pedido, PedidoRequestDto dto, BigDecimal valorProdutosAposDesconto) {
        pedido.setFormaRecebimento(dto.getFormaRecebimento());
        if (dto.getFormaRecebimento() == FormaRecebimento.RETIRADA) {
            pedido.setFrete(BigDecimal.ZERO.setScale(2));
            return;
        }
        if (dto.getEnderecoId() == null) {
            throw new IllegalArgumentException("Endereco obrigatorio para entrega");
        }
        Endereco endereco = enderecos.buscarParaCheckout(dto.getUsuarioId(), dto.getEnderecoId());
        FreteService.CotacaoFrete cotacao = fretes.calcular(endereco, valorProdutosAposDesconto);
        pedido.setEnderecoEntrega(endereco.formatado());
        pedido.setPrazoEntregaDias(cotacao.prazoDias());
        pedido.setFrete(cotacao.valor());
    }

    private Cupom obterCupom(Long cupomId, BigDecimal subtotal, boolean reservar) {
        if (cupomId == null) return null;
        Cupom cupom = (reservar ? cupons.buscarParaUso(cupomId) : cupons.findById(cupomId))
                .orElseThrow(() -> new IllegalArgumentException("Cupom nao encontrado"));
        validarCupom(cupom, subtotal);
        return cupom;
    }

    private BigDecimal calcularDesconto(Cupom cupom, BigDecimal subtotal) {
        if (cupom == null) return BigDecimal.ZERO.setScale(2);
        BigDecimal desconto = cupom.getTipo() == CupomTipo.PERCENTUAL
                ? subtotal.multiply(cupom.getDesconto()).divide(CEM, 2, RoundingMode.HALF_UP)
                : cupom.getDesconto();
        return desconto.min(subtotal).setScale(2, RoundingMode.HALF_UP);
    }

    private void cancelar(Pedido pedido) {
        boolean pagamentoAprovado = pedido.getStatusPagamento() == StatusPagamento.APROVADO;
        pedido.getItems().forEach(item -> {
            if (pagamentoAprovado) {
                produtos.creditarEstoque(item.getProduto().getId(), item.getQuantidade());
                produtos.alterarTotalVendido(item.getProduto().getId(), -item.getQuantidade());
            }
        });
        if (pagamentoAprovado) cashback.estornarPedido(pedido);
        pedido.setStatusPagamento(pedido.getStatusPagamento() == StatusPagamento.APROVADO
                ? StatusPagamento.ESTORNADO : StatusPagamento.RECUSADO);
    }

    private void validarTransicao(StatusCompra atual, StatusCompra novoStatus) {
        if (atual == StatusCompra.CANCELADO || atual == StatusCompra.ENTREGUE) {
            throw new IllegalArgumentException("Pedido finalizado nao pode mudar de status");
        }
        if (atual == novoStatus) throw new IllegalArgumentException("Pedido ja esta com o status informado");
        if (atual == StatusCompra.PENDENTE && novoStatus != StatusCompra.PAGAMENTO_APROVADO && novoStatus != StatusCompra.CANCELADO) {
            throw new IllegalArgumentException("Confirme o pagamento antes de iniciar a separacao");
        }
        if (atual == StatusCompra.PAGAMENTO_APROVADO && novoStatus != StatusCompra.EM_SEPARACAO && novoStatus != StatusCompra.CANCELADO) {
            throw new IllegalArgumentException("Pedido aprovado deve seguir para separacao");
        }
        if (atual == StatusCompra.EM_SEPARACAO && novoStatus != StatusCompra.ENVIADO && novoStatus != StatusCompra.DISPONIVEL_RETIRADA && novoStatus != StatusCompra.CANCELADO) {
            throw new IllegalArgumentException("Pedido em separacao deve seguir para envio ou ficar disponivel para retirada");
        }
        if (atual == StatusCompra.DISPONIVEL_RETIRADA && novoStatus != StatusCompra.ENTREGUE && novoStatus != StatusCompra.CANCELADO) {
            throw new IllegalArgumentException("Pedido disponivel para retirada deve ser entregue ou cancelado");
        }
        if (atual == StatusCompra.ENVIADO && novoStatus != StatusCompra.ENTREGUE && novoStatus != StatusCompra.CANCELADO) {
            throw new IllegalArgumentException("Pedido enviado deve seguir para entrega");
        }
    }

    private void validarCupom(Cupom cupom, BigDecimal subtotal) {
        regrasCupom.validar(cupom, subtotal);
    }

    private Usuario usuarioAutenticado(String email) {
        return usuarios.findByEmail(email.trim().toLowerCase())
                .orElseThrow(() -> new AccessDeniedException("Usuario nao autenticado"));
    }

    private Pedido buscarParaAtualizacao(Long id) {
        pedidos.bloquearParaAtualizacao(id)
                .orElseThrow(() -> new IllegalArgumentException("Pedido nao encontrado"));
        return buscar(id);
    }

    private Pedido buscar(Long id) {
        Pedido pedido = pedidos.buscarComCupomEColaborador(id)
                .orElseThrow(() -> new IllegalArgumentException("Pedido nao encontrado"));
        // Carregar as duas coleções separadamente evita multiplicar os itens pelo histórico.
        // O histórico precisa estar inicializado antes das operações de estoque limparem o contexto JPA.
        pedido.getHistoricoStatus().size();
        return pedido;
    }

    private void adicionarHistorico(Pedido pedido, StatusCompra status, String observacao) {
        HistoricoStatusPedido historico = new HistoricoStatusPedido();
        historico.setPedido(pedido);
        historico.setStatus(status);
        historico.setObservacao(observacao);
        pedido.getHistoricoStatus().add(historico);
    }

    private void publicarNotificacao(Pedido pedido) {
        eventos.publishEvent(new PedidoStatusAlteradoEvent(pedido.getId(), pedido.getUsuario().getEmail(),
                pedido.getUsuario().getNome(), pedido.getStatus(), pedido.getFormaRecebimento()));
    }

    public PedidoResponseDto toDto(Pedido pedido) {
        PedidoResponseDto dto = new PedidoResponseDto();
        dto.setId(pedido.getId());
        dto.setUsuarioId(pedido.getUsuario().getId());
        dto.setDataPedido(pedido.getDataPedido());
        dto.setSubtotal(pedido.getSubtotal());
        dto.setDesconto(pedido.getDesconto());
        dto.setFrete(pedido.getFrete());
        dto.setTotal(pedido.getTotal());
        dto.setStatus(pedido.getStatus().name());
        dto.setCupomCodigo(pedido.getCupomUtilizado() == null ? null : pedido.getCupomUtilizado().getCodigo());
        if (pedido.getCupomUtilizado() != null && pedido.getCupomUtilizado().getColaborador() != null
                && pedido.getCupomUtilizado().getPercentualCashback() != null) {
            dto.setCashbackColaborador(CashbackService.calcularSobreSubtotal(
                    pedido.getSubtotal(), pedido.getCupomUtilizado().getPercentualCashback()));
        }
        dto.setFormaRecebimento(pedido.getFormaRecebimento().name());
        dto.setEnderecoMascarado(mascararEndereco(pedido.getEnderecoEntrega()));
        dto.setPrazoEntregaDias(pedido.getPrazoEntregaDias());
        dto.setFormaPagamento(pedido.getFormaPagamento());
        dto.setPagBankSandbox(pagBankSandbox && integradoPagBank(pedido));
        dto.setStatusPagamento(pedido.getStatusPagamento().name());
        if (dto.isPagBankSandbox() && "PIX".equals(pedido.getFormaPagamento())
                && pedido.getStatusPagamento() == StatusPagamento.PENDENTE) {
            dto.setPixCopiaECola(pedido.getPixCopiaECola());
            dto.setPixQrCodeUrl(pedido.getPixQrCodeUrl());
        }
        dto.setReferenciaPagamentoMascarada(mascararReferencia(pedido.getReferenciaPagamento()));
        dto.setHistoricoStatus(pedido.getHistoricoStatus().stream().map(historico ->
                new HistoricoStatusPedidoDto(historico.getStatus().name(), historico.getObservacao(),
                        historico.getData())).toList());
        dto.setItens(pedido.getItems().stream().map(this::toItemDto).toList());
        return dto;
    }

    private ItemCompraResponseDto toItemDto(ItemCompra item) {
        ItemCompraResponseDto dto = new ItemCompraResponseDto();
        dto.setId(item.getItemId());
        dto.setProdutoId(item.getProduto().getId());
        dto.setProdutoNome(item.getProduto().getNome());
        dto.setProdutoImagemUrl(item.getProduto().getImagemUrl());
        dto.setQuantidade(item.getQuantidade());
        dto.setPrecoUnitario(item.getPrecoUnitario());
        dto.setSubtotal(item.getSubtotal());
        return dto;
    }

    private String mascararEndereco(String endereco) {
        if (endereco == null || endereco.isBlank()) return null;
        int separador = endereco.indexOf(',');
        return separador < 0 ? "Endereco cadastrado" : endereco.substring(0, separador) + ", ***";
    }

    private String mascararReferencia(String referencia) {
        if (referencia == null || referencia.isBlank()) return null;
        return "***" + referencia.substring(Math.max(0, referencia.length() - 4));
    }
}
