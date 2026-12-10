package VitaFortis.demo.v1.integration;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PagBankSandboxClientTest {
    @Test
    void consultaChavePublicaSemRetornarToken() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new PagBankSandboxClient(builder, "token-ficticio");
        server.expect(requestTo("https://sandbox.api.pagseguro.com/public-keys/card"))
                .andExpect(header("Authorization", "Bearer token-ficticio"))
                .andRespond(withSuccess("{\"public_key\":\"chave-publica-qa\"}", MediaType.APPLICATION_JSON));
        org.junit.jupiter.api.Assertions.assertEquals("chave-publica-qa", client.consultarChaveCartao());
        server.verify();
    }
    @Test
    void enviaPixECartaoComValoresEmCentavos() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new PagBankSandboxClient(builder, "token-ficticio");
        var buyer = new PagBankSandboxClient.Cliente("Comprador QA", "comprador@example.test", "12345678909");

        server.expect(requestTo("https://sandbox.api.pagseguro.com/orders"))
                .andExpect(header("Authorization", "Bearer token-ficticio"))
                .andExpect(header("Accept", "application/json"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(header("x-idempotency-key", "pix-1"))
                .andExpect(jsonPath("$.charges[0].amount.value").value(14990))
                .andExpect(jsonPath("$.charges[0].payment_method.type").value("PIX"))
                .andExpect(jsonPath("$.charges[0].payment_method.pix.expiration_date").value("2026-12-10T23:00:00Z"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://sandbox.api.pagseguro.com/orders"))
                .andExpect(header("x-idempotency-key", "cartao-2"))
                .andExpect(jsonPath("$.items[0].quantity").value(1))
                .andExpect(jsonPath("$.items[0].unit_amount").value(14990))
                .andExpect(jsonPath("$.charges[0].payment_method.type").value("CREDIT_CARD"))
                .andExpect(jsonPath("$.charges[0].payment_method.card.encrypted").value("criptograma-ficticio"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        client.criarPix("pix-1", new BigDecimal("149.90"), buyer, "2026-12-10T23:00:00Z");
        client.criarCartao("cartao-2", new BigDecimal("149.90"), buyer, "criptograma-ficticio");
        server.verify();
    }
}
