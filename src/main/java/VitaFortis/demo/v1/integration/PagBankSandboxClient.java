package VitaFortis.demo.v1.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Cliente da API Order para homologação. O total deve vir do pedido no servidor. */
public final class PagBankSandboxClient {
    private final RestClient http;

    public PagBankSandboxClient(RestClient.Builder builder, String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Token do sandbox PagBank ausente");
        }
        this.http = builder.baseUrl("https://sandbox.api.pagseguro.com")
                .defaultHeaders(headers -> headers.setBearerAuth(token))
                .build();
    }

    public JsonNode criarPix(String referencia, BigDecimal total, Cliente cliente) {
        return criar(referencia, cliente, Map.of(
                "amount", valor(total),
                "payment_method", Map.of("type", "PIX")));
    }

    public JsonNode criarPix(String referencia, BigDecimal total, Cliente cliente, String expiracao) {
        return criar(referencia, cliente, Map.of("amount", valor(total),
                "payment_method", Map.of("type", "PIX", "pix", Map.of("expiration_date", expiracao))));
    }

    public JsonNode consultarPedido(String id) {
        return http.get().uri("/orders/{id}", id).accept(MediaType.APPLICATION_JSON)
                .retrieve().body(JsonNode.class);
    }

    public String consultarChaveCartao() {
        JsonNode resposta = http.get().uri("/public-keys/card")
                .accept(MediaType.APPLICATION_JSON).retrieve().body(JsonNode.class);
        String chave = resposta == null ? "" : resposta.path("public_key").asText();
        if (chave.isBlank()) {
            throw new IllegalStateException("Chave pública de cartão indisponível");
        }
        return chave;
    }

    public JsonNode consultarCobranca(String id) {
        return http.get().uri("/charges/{id}", id)
                .accept(MediaType.APPLICATION_JSON).retrieve().body(JsonNode.class);
    }

    public JsonNode criarCartao(String referencia, BigDecimal total, Cliente cliente,
                                 String cartaoCriptografado) {
        if (cartaoCriptografado == null || cartaoCriptografado.isBlank()) {
            throw new IllegalArgumentException("Cartão criptografado ausente");
        }
        return criar(referencia, cliente, Map.of(
                "amount", valor(total),
                "payment_method", Map.of("type", "CREDIT_CARD", "installments", 1,
                        "capture", true, "card", Map.of("encrypted", cartaoCriptografado))));
    }

    private JsonNode criar(String referencia, Cliente cliente, Map<String, Object> cobranca) {
        // Linha consolidada com o total já reconciliado, incluindo frete e descontos.
        Map<String, Object> item = Map.of("reference_id", referencia,
                "name", "Pedido VitaFortis", "quantity", 1,
                "unit_amount", ((Map<?, ?>) cobranca.get("amount")).get("value"));
        return http.post().uri("/orders")
                .header("x-idempotency-key", referencia)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(Map.of("reference_id", referencia, "customer", cliente, "items", List.of(item),
                        "charges", List.of(cobranca)))
                .retrieve().body(JsonNode.class);
    }

    private static Map<String, Object> valor(BigDecimal total) {
        long centavos = total.movePointRight(2).longValueExact();
        if (centavos <= 0) {
            throw new IllegalArgumentException("Total do pedido deve ser positivo");
        }
        return Map.of("value", centavos, "currency", "BRL");
    }

    public record Cliente(String name, String email, String tax_id) {}
}
