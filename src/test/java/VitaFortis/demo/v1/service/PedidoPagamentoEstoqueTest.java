package VitaFortis.demo.v1.service;

import VitaFortis.demo.v1.entity.*;
import VitaFortis.demo.v1.dto.*;
import VitaFortis.demo.v1.enums.*;
import VitaFortis.demo.v1.integration.PagamentoGateway;
import VitaFortis.demo.v1.integration.PagBankSandboxClient;
import VitaFortis.demo.v1.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.ArgumentCaptor;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PedidoPagamentoEstoqueTest {
    @Mock PedidoRepository pedidos; @Mock UsuarioRepository usuarios; @Mock ProdutoRepository produtos;
    @Mock CupomRepository cupons; @Mock EnderecoService enderecos; @Mock FreteService fretes;
    @Mock PagamentoGateway pagamentos; @Mock CashbackService cashback;
    @Mock ApplicationEventPublisher eventos;
    @Mock CarrinhoService carrinhos;
    PedidoService service;

    @BeforeEach void setup() {
        service = new PedidoService(pedidos, usuarios, produtos, cupons, enderecos, fretes,
                pagamentos, cashback, new CupomRegrasService(pedidos), eventos, carrinhos, new PagamentoTentativaService());
    }

    @Test void pagamentoRecusadoNaoBaixaEstoque() {
        Pedido pedido = pedidoPendente();
        when(pedidos.bloquearParaAtualizacao(1L)).thenReturn(Optional.of(pedido));
        when(pedidos.buscarComCupomEColaborador(1L)).thenReturn(Optional.of(pedido));
        when(pedidos.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.confirmarPagamento(1L, false, null);

        verify(produtos, never()).debitarEstoque(anyLong(), anyInt());
        verify(produtos, never()).creditarEstoque(anyLong(), anyInt());
    }

    @Test void pedidoPendenteValidaDisponibilidadeSemBaixarEstoque() {
        Usuario cliente = new Usuario(); cliente.setId(2L); cliente.setTipo(TipoUsuario.CLIENTE);
        cliente.setNome("Cliente Teste"); cliente.setEmail("cliente@teste.com");
        Produto produto = new Produto(); produto.setId(10L); produto.setNome("Produto");
        produto.setPreco(new BigDecimal("15.00")); produto.setQuantidadeEstoque(5); produto.setAtivo(true);
        ItemCompraRequestDto item = new ItemCompraRequestDto(); item.setProdutoId(10L); item.setQuantidade(2);
        PedidoRequestDto dto = new PedidoRequestDto(); dto.setUsuarioId(2L); dto.setItens(List.of(item));
        dto.setFormaRecebimento(FormaRecebimento.RETIRADA); dto.setFormaPagamento("PIX");
        dto.setRevisaoVersao(1L); dto.setTotalRevisado(new BigDecimal("30.00"));
        Carrinho carrinho = new Carrinho(); carrinho.setVersao(1L); carrinho.setUsuario(cliente);
        CarrinhoItem carrinhoItem = new CarrinhoItem(); carrinhoItem.setProduto(produto); carrinhoItem.setQuantidade(2);
        carrinhoItem.setPrecoUnitario(new BigDecimal("15.00")); carrinho.addItem(carrinhoItem);
        when(usuarios.findByEmail("cliente@teste.com")).thenReturn(Optional.of(cliente));
        when(carrinhos.reconciliarParaPedido(2L, "cliente@teste.com"))
                .thenReturn(new CarrinhoService.ResultadoReconciliacao(carrinho, List.of()));
        when(produtos.findByIdAndAtivoTrue(10L)).thenReturn(Optional.of(produto));
        when(pedidos.save(any())).thenAnswer(invocation -> { Pedido p = invocation.getArgument(0); p.setId(1L); return p; });
        when(pagamentos.iniciar(1L, new BigDecimal("30.00"), "PIX"))
                .thenReturn(new PagamentoGateway.PagamentoPendente("ref-1"));

        service.criar(dto, "cliente@teste.com");

        verify(produtos, never()).debitarEstoque(anyLong(), anyInt());
        verify(produtos, never()).alterarTotalVendido(anyLong(), anyInt());

        ArgumentCaptor<PedidoStatusAlteradoEvent> evento = ArgumentCaptor.forClass(PedidoStatusAlteradoEvent.class);
        verify(eventos).publishEvent(evento.capture());
        assertAll(
                () -> assertEquals(1L, evento.getValue().pedidoId()),
                () -> assertEquals("cliente@teste.com", evento.getValue().email()),
                () -> assertEquals("Cliente Teste", evento.getValue().nome()),
                () -> assertEquals(StatusCompra.PENDENTE, evento.getValue().status()),
                () -> assertEquals(FormaRecebimento.RETIRADA, evento.getValue().recebimento())
        );
    }

    @Test void pagamentoConfirmadoBaixaEstoqueUmaUnicaVez() {
        Pedido pedido = pedidoPendente();
        when(pedidos.bloquearParaAtualizacao(1L)).thenReturn(Optional.of(pedido));
        when(pedidos.buscarComCupomEColaborador(1L)).thenReturn(Optional.of(pedido));
        when(pedidos.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(produtos.debitarEstoque(10L, 2)).thenReturn(1);

        service.confirmarPagamento(1L, true, null);
        assertThrows(IllegalArgumentException.class, () -> service.confirmarPagamento(1L, true, null));

        verify(produtos, times(1)).debitarEstoque(10L, 2);
        verify(produtos, times(1)).alterarTotalVendido(10L, 2);
        verify(cashback, times(1)).creditarPedido(pedido);
    }

    @Test void conciliaPixPagoUmaUnicaVez() throws Exception {
        Pedido pedido = pedidoPendente();
        pedido.setReferenciaPagamento("CHAR_teste");
        when(usuarios.findByEmail("cliente@teste.com")).thenReturn(Optional.of(pedido.getUsuario()));
        when(pedidos.bloquearParaAtualizacao(1L)).thenReturn(Optional.of(pedido));
        when(pedidos.buscarComCupomEColaborador(1L)).thenReturn(Optional.of(pedido));
        when(pedidos.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(produtos.debitarEstoque(10L, 2)).thenReturn(1);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "pagBankSandbox", true);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "pagBankToken", "token-ficticio");
        var resposta = new com.fasterxml.jackson.databind.ObjectMapper().readTree(
                "{\"id\":\"CHAR_teste\",\"status\":\"PAID\",\"amount\":{\"value\":1000,\"currency\":\"BRL\"}}");
        try (var clientes = mockConstruction(PagBankSandboxClient.class,
                (cliente, contexto) -> when(cliente.consultarCobranca("CHAR_teste")).thenReturn(resposta))) {
            assertEquals("APROVADO", service.conciliarSandbox(1L, "cliente@teste.com").getStatusPagamento());
            assertEquals("APROVADO", service.conciliarSandbox(1L, "cliente@teste.com").getStatusPagamento());
            assertEquals(2, clientes.constructed().size()); // aprovado também consulta eventual estorno
        }
        verify(produtos, times(1)).debitarEstoque(10L, 2);
        verify(cashback, times(1)).creditarPedido(pedido);
    }

    @Test void pixDoProvedorPersisteParaReaberturaSemAprovarOuEstornar() throws Exception {
        Pedido pedido = pedidoPendente();
        pedido.getUsuario().setEmail("cliente@teste.com");
        pedido.setReferenciaPagamento("CHAR_teste");
        when(usuarios.findByEmail("cliente@teste.com")).thenReturn(Optional.of(pedido.getUsuario()));
        when(pedidos.bloquearParaAtualizacao(1L)).thenReturn(Optional.of(pedido));
        when(pedidos.buscarComCupomEColaborador(1L)).thenReturn(Optional.of(pedido));
        when(pedidos.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "pagBankSandbox", true);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "pagBankToken", "token-ficticio");
        var resposta = new com.fasterxml.jackson.databind.ObjectMapper().readTree("""
          {"id":"CHAR_teste","status":"WAITING","amount":{"value":1000,"currency":"BRL"},
           "qr_code":{"text":"payload-pix-simulado-do-provedor","links":[
             {"media":"image/png","href":"https://sandbox.api.pagseguro.com/qrcode/QRCO_00000000-0000-0000-0000-000000000000/png"}]}}
          """);
        try (var clientes = mockConstruction(PagBankSandboxClient.class,
                (cliente, contexto) -> when(cliente.consultarCobranca("CHAR_teste")).thenReturn(resposta))) {
            service.conciliarSandbox(1L, "cliente@teste.com");
        }
        assertEquals("payload-pix-simulado-do-provedor", pedido.getPixCopiaECola());
        var reaberto = service.toDto(pedido);
        assertEquals(pedido.getPixCopiaECola(), reaberto.getPixCopiaECola());
        assertEquals(pedido.getPixQrCodeUrl(), reaberto.getPixQrCodeUrl());
        assertEquals(StatusPagamento.PENDENTE, pedido.getStatusPagamento());
        verifyNoInteractions(produtos, cashback);
        pedido.setStatusPagamento(StatusPagamento.APROVADO);
        assertNull(service.toDto(pedido).getPixCopiaECola());
    }

    @Test void posVendaPercorreRetiradaEEntregaSemRepetirBaixa() {
        Pedido pedido = pedidoPendente();
        when(pedidos.bloquearParaAtualizacao(1L)).thenReturn(Optional.of(pedido));
        when(pedidos.buscarComCupomEColaborador(1L)).thenReturn(Optional.of(pedido));
        when(pedidos.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(produtos.debitarEstoque(10L, 2)).thenReturn(1);
        service.confirmarPagamento(1L, true, null);
        service.alterarStatus(1L, StatusCompra.EM_SEPARACAO, "Fixture em separação");
        service.alterarStatus(1L, StatusCompra.DISPONIVEL_RETIRADA, "Fixture disponível");
        service.alterarStatus(1L, StatusCompra.ENTREGUE, "Fixture entregue");
        assertEquals(StatusCompra.ENTREGUE, pedido.getStatus());
        assertEquals(StatusPagamento.APROVADO, pedido.getStatusPagamento());
        verify(produtos, times(1)).debitarEstoque(10L, 2);
        assertThrows(IllegalArgumentException.class, () -> service.alterarStatus(1L, StatusCompra.CANCELADO, "Não permitido"));
    }

    @Test void modoPagamentoNaoExibeCredenciaisNemConfundeLocalComSandbox() {
        assertEquals("LOCAL_SIMULADO", service.modoPagamento());
        assertNull(service.chavePublicaCartaoSandbox());
        org.springframework.test.util.ReflectionTestUtils.setField(service, "pagBankSandbox", true);
        assertEquals("INDISPONIVEL", service.modoPagamento());
        org.springframework.test.util.ReflectionTestUtils.setField(service, "pagBankToken", "token-ficticio");
        assertEquals("PAGBANK_SANDBOX", service.modoPagamento());
    }

    private Pedido pedidoPendente() {
        Produto produto = new Produto(); produto.setId(10L); produto.setNome("Produto");
        ItemCompra item = new ItemCompra(); item.setProduto(produto); item.setQuantidade(2);
        Usuario cliente = new Usuario(); cliente.setId(2L);
        Pedido pedido = new Pedido(); pedido.setId(1L); pedido.setUsuario(cliente);
        pedido.setStatus(StatusCompra.PENDENTE); pedido.setStatusPagamento(StatusPagamento.PENDENTE);
        pedido.setFormaRecebimento(FormaRecebimento.RETIRADA); pedido.setFormaPagamento("PIX");
        pedido.setSubtotal(BigDecimal.TEN); pedido.setDesconto(BigDecimal.ZERO); pedido.setFrete(BigDecimal.ZERO); pedido.setTotal(BigDecimal.TEN);
        pedido.setItems(List.of(item)); pedido.setHistoricoStatus(new LinkedHashSet<>());
        return pedido;
    }
}
