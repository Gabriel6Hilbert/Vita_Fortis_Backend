package VitaFortis.demo.v1.controller;

import VitaFortis.demo.v1.entity.Cupom;
import VitaFortis.demo.v1.entity.Produto;
import VitaFortis.demo.v1.entity.Usuario;
import VitaFortis.demo.v1.enums.CupomTipo;
import VitaFortis.demo.v1.enums.TipoMovimentoCashback;
import VitaFortis.demo.v1.enums.TipoUsuario;
import VitaFortis.demo.v1.integration.PagBankSandboxClient;
import VitaFortis.demo.v1.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** Cenários locais com banco/transações reais e respostas fictícias; não comprovam aceite do PagBank. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pix_recovery_edges;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "PAGBANK_SANDBOX_ENABLED=true", "PAGBANK_SANDBOX_TOKEN=token-ficticio", "EMAIL_ENABLED=false",
        "logging.level.org.hibernate.SQL=WARN", "spring.jpa.open-in-view=false"})
@AutoConfigureMockMvc
class PixRecoveryEdgeIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UsuarioRepository usuarios;
    @Autowired ProdutoRepository produtos;
    @Autowired PedidoRepository pedidos;
    @Autowired CupomRepository cupons;
    @Autowired MovimentoCashbackRepository movimentos;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    void timeoutSacolaAlteradaBloqueiaOutraIntencaoERecuperacaoPreservaNovosItens() throws Exception {
        Fixture f = fixture();
        JsonNode original = adicionar(f);
        Map<String, Object> corpo = revisar(f, 1, null);
        List<String> chaves = new ArrayList<>();
        try (var clientes = mockConstruction(PagBankSandboxClient.class, (client, context) -> {
            when(client.criarPix(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
                chaves.add(inv.getArgument(0));
                if (chaves.size() == 1) throw new ResourceAccessException("timeout de fixture");
                return ordem(inv.getArgument(0), "WAITING", 1000);
            });
        })) {
            call("POST", "/pedidos", f, corpo, 502);
            long id = pedidoId(f);
            call("PUT", "/carrinhos/" + f.uid() + "/itens", f,
                    Map.of("itemId", original.path("carrinhoItens").path(0).path("itemId").asLong(), "quantidade", 2), 200);
            Map<String, Object> novaRevisao = revisar(f, 2, null);
            call("POST", "/pedidos", f, novaRevisao, 409);
            assertEquals(1, chaves.size(), "bloqueio deve ocorrer antes de chamar o provedor de novo");
            assertEquals(1, pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).size());
            JsonNode recuperado = call("POST", "/pedidos/" + id + "/conciliar", f, null, 200);
            assertEquals(id, recuperado.path("id").asLong());
            assertEquals("PENDENTE", recuperado.path("statusPagamento").asText());
            assertEquals(chaves.get(0), chaves.get(1));
            JsonNode sacola = call("GET", "/carrinhos/" + f.uid(), f, null, 200);
            assertEquals(2, sacola.path("carrinhoItens").path(0).path("quantidade").asInt());
            assertEquals(5, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
        }
    }

    @Test
    void conciliarTimeoutLimpaSacolaOriginalEReutilizaCompradorMesmoAposEdicaoDePerfil() throws Exception {
        Fixture f = fixture();
        adicionar(f);
        Map<String, Object> corpo = revisar(f, 1, null);
        List<PagBankSandboxClient.Cliente> compradores = new ArrayList<>();
        List<String> chaves = new ArrayList<>();
        try (var clientes = mockConstruction(PagBankSandboxClient.class, (client, context) -> {
            when(client.criarPix(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
                compradores.add(inv.getArgument(2));
                chaves.add(inv.getArgument(0));
                if (compradores.size() == 1) throw new ResourceAccessException("timeout de fixture");
                return ordem(inv.getArgument(0), "WAITING", 1000);
            });
        })) {
            call("POST", "/pedidos", f, corpo, 502);
            long id = pedidoId(f);
            call("PUT", "/me", f, Map.of("nome", "Cliente com nome alterado"), 200);
            assertEquals("Cliente com nome alterado", usuarios.findById(f.uid()).orElseThrow().getNome());
            JsonNode recuperado = call("POST", "/pedidos/" + id + "/conciliar", f, null, 200);
            assertEquals("PIX-FIXTURE-NAO-PAGAR", recuperado.path("pixCopiaECola").asText());
            assertEquals(2, compradores.size());
            assertEquals(compradores.get(0), compradores.get(1), "retry deve usar snapshot do comprador original");
            assertEquals(f.nome(), compradores.get(1).name());
            assertEquals(chaves.get(0), chaves.get(1));
            assertEquals(0, call("GET", "/carrinhos/" + f.uid(), f, null, 200).path("carrinhoItens").size());
            assertEquals(1, pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).size());
            assertEquals(5, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
        }
    }

    @Test
    void somenteEstornoIntegralConfirmadoRepoeEstoqueECashbackUmaVez() throws Exception {
        Fixture f = fixture();
        Usuario colaborador = usuario(TipoUsuario.COLABORADOR);
        Cupom cupom = new Cupom(); cupom.setCodigo("PIX-EDGE-" + UUID.randomUUID().toString().substring(0, 8));
        cupom.setTipo(CupomTipo.PERCENTUAL); cupom.setDesconto(BigDecimal.TEN);
        cupom.setColaborador(colaborador); cupom.setPercentualCashback(new BigDecimal("5.00"));
        cupom = cupons.saveAndFlush(cupom);
        adicionar(f);
        call("POST", "/carrinhos/" + f.uid() + "/cupom/" + cupom.getCodigo(), f, null, 200);
        Map<String, Object> corpo = revisar(f, 1, cupom.getId());
        java.util.concurrent.atomic.AtomicInteger consultas = new java.util.concurrent.atomic.AtomicInteger();
        try (var clientes = mockConstruction(PagBankSandboxClient.class, (client, context) -> {
            when(client.criarPix(anyString(), any(), any(), anyString()))
                    .thenAnswer(inv -> ordem(inv.getArgument(0), "PAID", 900));
            when(client.consultarCobranca("CHAR_edge_fixture")).thenAnswer(inv -> {
                int consulta = consultas.incrementAndGet();
                return cobranca("CANCELED", 900, consulta == 1 ? null : consulta == 2 ? 450L : 900L);
            });
        })) {
            long id = call("POST", "/pedidos", f, corpo, 201).path("id").asLong();
            assertEquals(4, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
            assertEquals(new BigDecimal("0.50"), usuarios.findById(colaborador.getId()).orElseThrow().getSaldoCashback());
            for (int i = 0; i < 2; i++) {
                JsonNode semEstorno = call("POST", "/pedidos/" + id + "/conciliar", f, null, 200);
                assertEquals("APROVADO", semEstorno.path("statusPagamento").asText(),
                        "CANCELED sem valor integral devolvido não comprova estorno");
                assertEquals(4, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
                assertEquals(new BigDecimal("0.50"), usuarios.findById(colaborador.getId()).orElseThrow().getSaldoCashback());
                assertFalse(movimentos.existsByPedidoIdAndTipo(id, TipoMovimentoCashback.ESTORNO));
            }
            for (int i = 0; i < 2; i++) {
                JsonNode estornado = call("POST", "/pedidos/" + id + "/conciliar", f, null, 200);
                assertEquals("ESTORNADO", estornado.path("statusPagamento").asText());
                assertEquals("CANCELADO", estornado.path("status").asText());
                assertEquals(5, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
                assertEquals(0L, produtos.findById(f.pid()).orElseThrow().getTotalVendido());
                assertEquals(new BigDecimal("0.00"), usuarios.findById(colaborador.getId()).orElseThrow().getSaldoCashback());
            }
            var lancamentos = movimentos.findAllByColaboradorIdOrderByCriadoEmDesc(colaborador.getId());
            assertEquals(1, lancamentos.stream().filter(m -> m.getTipo() == TipoMovimentoCashback.CREDITO).count());
            assertEquals(1, lancamentos.stream().filter(m -> m.getTipo() == TipoMovimentoCashback.ESTORNO).count());
            assertEquals(3, consultas.get(), "estorno já confirmado não deve executar nova conciliação financeira");
            assertEquals(1, pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).size());
        }
    }

    @Test
    void rejeicaoHTTP400Codigo40002PreservaSacolaERegistraRecusaSemEstorno() throws Exception {
        org.springframework.http.HttpStatus erro = org.springframework.http.HttpStatus.BAD_REQUEST;
            Fixture f = fixture();
            adicionar(f);
            Map<String, Object> corpo = revisar(f, 1, null);
            try (var clientes = mockConstruction(PagBankSandboxClient.class, (client, context) -> {
                when(client.criarPix(anyString(), any(), any(), anyString())).thenThrow(
                        org.springframework.web.client.HttpClientErrorException.create(erro, "fixture",
                                org.springframework.http.HttpHeaders.EMPTY,
                                "{\"error_messages\":[{\"code\":\"40002\"}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                java.nio.charset.StandardCharsets.UTF_8));
            })) {
                JsonNode recusado = call("POST", "/pedidos", f, corpo, 201);
                long id = recusado.path("id").asLong();
                assertEquals("CANCELADO", recusado.path("status").asText());
                assertEquals("RECUSADO", recusado.path("statusPagamento").asText());
                assertEquals(5, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
                assertEquals(1, call("GET", "/carrinhos/" + f.uid(), f, null, 200).path("carrinhoItens").path(0).path("quantidade").asInt());
                assertFalse(movimentos.existsByPedidoIdAndTipo(id, TipoMovimentoCashback.ESTORNO));
                assertEquals(1, pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).size());
            }
    }

    @Test
    void HTTP422Ou40004RateLimitNaoComprovamRecusa() throws Exception {
        for (var erro : List.of(Map.entry(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY, "40002"),
                Map.entry(org.springframework.http.HttpStatus.BAD_REQUEST, "40004"),
                Map.entry(org.springframework.http.HttpStatus.BAD_REQUEST, "EMPTY"))) {
            Fixture f = fixture();
            adicionar(f);
            Map<String, Object> corpo = revisar(f, 1, null);
            try (var clientes = mockConstruction(PagBankSandboxClient.class, (client, context) -> {
                when(client.criarPix(anyString(), any(), any(), anyString())).thenThrow(
                        org.springframework.web.client.HttpClientErrorException.create(erro.getKey(), "fixture",
                                org.springframework.http.HttpHeaders.EMPTY,
                                ("EMPTY".equals(erro.getValue()) ? "" : "{\"error_messages\":[{\"code\":\"" + erro.getValue() + "\"}]}").getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                java.nio.charset.StandardCharsets.UTF_8));
            })) {
                call("POST", "/pedidos", f, corpo, 502);
                long id = pedidoId(f);
                assertEquals("PENDENTE", call("GET", "/pedidos/" + id, f, null, 200).path("statusPagamento").asText());
                assertEquals(5, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
                assertEquals(1, call("GET", "/carrinhos/" + f.uid(), f, null, 200).path("carrinhoItens").path(0).path("quantidade").asInt());
                assertFalse(movimentos.existsByPedidoIdAndTipo(id, TipoMovimentoCashback.ESTORNO));
                assertEquals(1, pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).size());
                assertNull(pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).get(0).getReferenciaPagamento());
            }
        }
    }

    @Test
    void tentativaInconclusivaAntigaNaoReenviaAoProvedorMesmoComMesmaChave() throws Exception {
        Fixture f = fixture();
        adicionar(f);
        Map<String, Object> corpo = revisar(f, 1, null);
        java.util.concurrent.atomic.AtomicInteger envios = new java.util.concurrent.atomic.AtomicInteger();
        try (var clientes = mockConstruction(PagBankSandboxClient.class, (client, context) -> {
            when(client.criarPix(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
                envios.incrementAndGet();
                throw new ResourceAccessException("timeout de fixture");
            });
        })) {
            call("POST", "/pedidos", f, corpo, 502);
            long id = pedidoId(f);
            // Backdate somente do banco H2 exclusivo deste teste; não altera pedidos externos.
            jdbc.update("update pedido set data_pedido=? where pedido_id=?",
                    java.sql.Timestamp.valueOf(java.time.LocalDateTime.now().minusMinutes(16)), id);
            call("POST", "/pedidos", f, corpo, 409);
            call("POST", "/pedidos/" + id + "/conciliar", f, null, 409);
            assertEquals(1, envios.get());
            assertEquals(1, clientes.constructed().size(), "tentativa antiga deve bloquear antes de construir cliente remoto");
            assertEquals("PENDENTE", call("GET", "/pedidos/" + id, f, null, 200).path("statusPagamento").asText());
            assertEquals(1, pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).size());
            assertEquals(5, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
        }
    }

    @Test
    void falhaHTTP5xxContinuaInconclusivaSemPerderIntencaoOuSacola() throws Exception {
        for (org.springframework.http.HttpStatus erro : List.of(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR,
                org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE)) {
            Fixture f = fixture();
            adicionar(f);
            Map<String, Object> corpo = revisar(f, 1, null);
            try (var clientes = mockConstruction(PagBankSandboxClient.class, (client, context) -> {
                when(client.criarPix(anyString(), any(), any(), anyString())).thenThrow(
                        org.springframework.web.client.HttpServerErrorException.create(erro, "fixture",
                                org.springframework.http.HttpHeaders.EMPTY, new byte[0], java.nio.charset.StandardCharsets.UTF_8));
            })) {
                call("POST", "/pedidos", f, corpo, 502);
                JsonNode pendente = call("GET", "/pedidos/" + pedidoId(f), f, null, 200);
                assertEquals("PENDENTE", pendente.path("statusPagamento").asText());
                assertEquals(5, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
                assertEquals(1, call("GET", "/carrinhos/" + f.uid(), f, null, 200).path("carrinhoItens").path(0).path("quantidade").asInt());
                assertEquals(1, pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).size());
                assertNull(pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).get(0).getReferenciaPagamento());
            }
        }
    }

    @Test
    void confirmacoesSimultaneasCriamUmaIntencaoEUmaChamadaAoProvedor() throws Exception {
        Fixture f = fixture(); adicionar(f); var corpo = revisar(f, 1, null);
        var chamadas = new java.util.concurrent.atomic.AtomicInteger();
        var prontas = new java.util.concurrent.CountDownLatch(2);
        var iniciar = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Callable<JsonNode> enviar = () -> {
            try (var clientes = mockConstruction(PagBankSandboxClient.class, (client, ctx) -> {
                when(client.criarPix(anyString(), any(), any(), anyString())).thenAnswer(inv -> {
                    chamadas.incrementAndGet();
                    return json.valueToTree(Map.of("id", "ORDE_concorrente", "reference_id", (String) inv.getArgument(0),
                            "charges", List.of(Map.of("id", "CHAR_concorrente", "status", "WAITING",
                            "amount", Map.of("value", 1000, "currency", "BRL"),
                            "qr_code", Map.of("text", "PIX-FIXTURE-NAO-PAGAR")))));
                });
            })) {
                prontas.countDown(); iniciar.await();
                return call("POST", "/pedidos", f, corpo, 201);
            }
        };
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var a = executor.submit(enviar); var b = executor.submit(enviar);
            assertTrue(prontas.await(10, java.util.concurrent.TimeUnit.SECONDS)); iniciar.countDown();
            assertEquals(a.get(30, java.util.concurrent.TimeUnit.SECONDS).path("id").asLong(),
                    b.get(30, java.util.concurrent.TimeUnit.SECONDS).path("id").asLong());
        } finally { iniciar.countDown(); executor.shutdownNow(); }
        assertEquals(1, chamadas.get());
        assertEquals(1, pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).size());
        assertEquals(5, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
        assertEquals(0, call("GET", "/carrinhos/" + f.uid(), f, null, 200).path("carrinhoItens").size());
    }

    @Test
    void estornoDepoisDoEnvioOuEntregaNaoComprovaRetornoFisicoNemRepoeEstoque() throws Exception {
        for (var estado : List.of(VitaFortis.demo.v1.enums.StatusCompra.ENVIADO, VitaFortis.demo.v1.enums.StatusCompra.ENTREGUE)) {
            Fixture f = fixture(); adicionar(f); var corpo = revisar(f, 1, null);
            try (var clientes = mockConstruction(PagBankSandboxClient.class, (client, ctx) -> {
                when(client.criarPix(anyString(), any(), any(), anyString())).thenAnswer(inv ->
                        json.valueToTree(Map.of("id", "ORDE_posvenda", "reference_id", (String) inv.getArgument(0),
                                "charges", List.of(Map.of("id", "CHAR_posvenda", "status", "PAID",
                                "amount", Map.of("value", 1000, "currency", "BRL"))))));
                when(client.consultarCobranca("CHAR_posvenda")).thenReturn(json.valueToTree(Map.of(
                        "id", "CHAR_posvenda", "status", "CANCELED", "amount", Map.of("value", 1000,
                        "currency", "BRL", "summary", Map.of("refunded", 1000)))));
            })) {
                long id = call("POST", "/pedidos", f, corpo, 201).path("id").asLong();
                var pedido = pedidos.findById(id).orElseThrow(); pedido.setStatus(estado); pedidos.saveAndFlush(pedido);
                for (int i=0;i<2;i++) {
                    var resultado = call("POST", "/pedidos/"+id+"/conciliar", f, null, 200);
                    assertEquals("ESTORNADO", resultado.path("statusPagamento").asText());
                    assertEquals(estado.name(), resultado.path("status").asText());
                    assertEquals(4, produtos.findById(f.pid()).orElseThrow().getQuantidadeEstoque());
                }
            }
        }
    }

    private Fixture fixture() {
        Usuario u = usuario(TipoUsuario.CLIENTE);
        Produto p = new Produto(); p.setNome("Fixture Pix isolada"); p.setCodigo("PIX-EDGE-" + UUID.randomUUID());
        p.setCategoria("PROTEINAS"); p.setPreco(new BigDecimal("10.00")); p.setQuantidadeEstoque(5); p.setAtivo(true);
        p = produtos.saveAndFlush(p);
        return new Fixture(u.getId(), u.getEmail(), u.getNome(), p.getId());
    }

    private Usuario usuario(TipoUsuario tipo) {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        Usuario u = new Usuario(); u.setNome("Cliente Pix " + sufixo); u.setEmail("pix-edge-" + sufixo + "@example.test");
        u.setCpf(String.format("%011d", Long.remainderUnsigned(UUID.randomUUID().getLeastSignificantBits(), 100000000000L)));
        u.setSenha("hash-fixture"); u.setTipo(tipo); u.setAtivo(true);
        return usuarios.saveAndFlush(u);
    }

    private JsonNode adicionar(Fixture f) throws Exception {
        return call("POST", "/carrinhos/" + f.uid() + "/itens", f, Map.of("produtoId", f.pid(), "quantidade", 1), 200);
    }

    private Map<String, Object> revisar(Fixture f, int quantidade, Long cupomId) throws Exception {
        Map<String, Object> corpo = new HashMap<>(Map.of("usuarioId", f.uid(), "formaRecebimento", "RETIRADA",
                "formaPagamento", "PIX", "itens", List.of(Map.of("produtoId", f.pid(), "quantidade", quantidade))));
        if (cupomId != null) corpo.put("cupomId", cupomId);
        JsonNode revisao = call("POST", "/pedidos/revisao", f, corpo, 200);
        corpo.put("revisaoVersao", revisao.path("revisaoVersao").asLong());
        corpo.put("totalRevisado", revisao.path("total").decimalValue());
        return corpo;
    }

    private long pedidoId(Fixture f) {
        return pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(f.uid()).get(0).getId();
    }

    private JsonNode ordem(String chave, String status, long valor) {
        return json.valueToTree(Map.of("id", "ORDE_edge_fixture", "reference_id", chave,
                "charges", List.of(Map.of("id", "CHAR_edge_fixture", "status", status,
                        "amount", Map.of("value", valor, "currency", "BRL"),
                        "qr_code", Map.of("text", "PIX-FIXTURE-NAO-PAGAR")))));
    }

    private JsonNode cobranca(String status, long valor, Long reembolsado) {
        Map<String, Object> amount = new HashMap<>(Map.of("value", valor, "currency", "BRL"));
        if (reembolsado != null) amount.put("summary", Map.of("refunded", reembolsado));
        return json.valueToTree(Map.of("id", "CHAR_edge_fixture", "status", status, "amount", amount));
    }

    private JsonNode call(String metodo, String caminho, Fixture f, Object corpo, int esperado) throws Exception {
        var requisicao = request(HttpMethod.valueOf(metodo), "/api/v1" + caminho)
                .with(user(f.email()).roles("CLIENTE")).with(csrf());
        if (corpo != null) requisicao.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corpo));
        var resultado = mvc.perform(requisicao).andReturn();
        var resposta = resultado.getResponse();
        assertEquals(esperado, resposta.getStatus(), resposta.getContentAsString() + " " + resultado.getResolvedException());
        return json.readTree(resposta.getContentAsString());
    }

    private record Fixture(long uid, String email, String nome, long pid) {}
}
