package VitaFortis.demo.v1.controller;

import VitaFortis.demo.v1.entity.*;
import VitaFortis.demo.v1.enums.TipoUsuario;
import VitaFortis.demo.v1.integration.PagBankSandboxClient;
import VitaFortis.demo.v1.repository.*;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Banco/transações reais; respostas do provedor são fixtures, nunca aceite do sandbox. */
@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:pix_recovery;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "PAGBANK_SANDBOX_ENABLED=true", "PAGBANK_SANDBOX_TOKEN=token-ficticio", "EMAIL_ENABLED=false"})
@AutoConfigureMockMvc
class PixRecoveryIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UsuarioRepository usuarios;
    @Autowired ProdutoRepository produtos;
    @Autowired PedidoRepository pedidos;

    @Test void timeoutPreservaIntencaoRepeticaoRecuperaMesmaCobrancaEConciliaUmaVez() throws Exception {
        Usuario u = new Usuario(); u.setNome("Pix QA"); u.setEmail("pix-recovery@example.test");
        u.setCpf("12345678909"); u.setSenha("hash-fixture"); u.setTipo(TipoUsuario.CLIENTE); u.setAtivo(true);
        u = usuarios.saveAndFlush(u);
        Produto p = new Produto(); p.setNome("Fixture Pix"); p.setCodigo("PIX-RECOVERY");
        p.setCategoria("PROTEINAS"); p.setPreco(new BigDecimal("10.00")); p.setQuantidadeEstoque(5); p.setAtivo(true);
        p = produtos.saveAndFlush(p);
        final String email = u.getEmail(); final long uid = u.getId(), pid = p.getId();
        JsonNode cart = call("POST", "/carrinhos/"+uid+"/itens", email, Map.of("produtoId",pid,"quantidade",1),200);
        Map<String,Object> body = new HashMap<>(Map.of("usuarioId",uid,"formaRecebimento","RETIRADA",
                "formaPagamento","PIX","itens",List.of(Map.of("produtoId",pid,"quantidade",1))));
        JsonNode review = call("POST", "/pedidos/revisao",email,body,200);
        body.put("revisaoVersao",review.path("revisaoVersao").asLong()); body.put("totalRevisado",10);
        long count = pedidos.count();
        List<String> keys = new ArrayList<>();
        try (var clients = mockConstruction(PagBankSandboxClient.class, (client, ctx) -> {
            when(client.criarPix(anyString(),any(),any(),anyString())).thenAnswer(inv -> {
                keys.add(inv.getArgument(0));
                if(keys.size()==1) throw new ResourceAccessException("timeout fixture");
                return json.readTree("""
                    {"id":"ORDE_fixture","reference_id":"%s","charges":[{"id":"CHAR_fixture","status":"WAITING",
                     "amount":{"value":1000,"currency":"BRL"},"qr_code":{"text":"PIX-FIXTURE-NAO-PAGAR"},
                     "payment_method":{"type":"PIX","pix":{"expiration_date":"2026-12-10T23:00:00Z"}},
                     "links":[{"media":"image/png","rel":"QRCODE.PNG","href":"https://sandbox.api.pagseguro.com/qrcode/QRCO_00000000-0000-0000-0000-000000000000/png"}]}]}
                    """.formatted((String) inv.getArgument(0)));
            });
            when(client.consultarCobranca("CHAR_fixture")).thenReturn(json.readTree(
                    "{\"id\":\"CHAR_fixture\",\"status\":\"PAID\",\"amount\":{\"value\":1000,\"currency\":\"BRL\"}}"));
        })) {
            call("POST","/pedidos",email,body,502);
            assertEquals(count+1,pedidos.count(),"intenção deve sobreviver ao rollback HTTP");
            Pedido intent = pedidos.findAllByUsuarioIdOrderByDataPedidoDesc(uid).get(0);
            assertNotNull(intent.getChaveIdempotencia()); assertNull(intent.getReferenciaPagamento());
            long id = intent.getId();
            var divergente = new HashMap<>(body); divergente.put("formaPagamento", "CARTAO");
            call("POST","/pedidos",email,divergente,409);
            JsonNode recovered = call("POST","/pedidos",email,body,201);
            assertEquals(id,recovered.path("id").asLong()); assertEquals("PENDENTE",recovered.path("statusPagamento").asText());
            assertEquals("PIX-FIXTURE-NAO-PAGAR",recovered.path("pixCopiaECola").asText());
            assertTrue(recovered.path("pixQrCodeUrl").asText().endsWith("/png"));
            assertEquals(keys.get(0),keys.get(1));
            assertEquals(5,produtos.findById(pid).orElseThrow().getQuantidadeEstoque());
            assertEquals(id,call("POST","/pedidos",email,body,201).path("id").asLong());
            assertEquals(2,keys.size(),"clique repetido não chama provedor após confirmação");
            JsonNode reloaded = call("GET","/pedidos/"+id,email,null,200);
            assertEquals("2026-12-10T23:00:00Z",reloaded.path("pixExpiraEm").asText());
            call("POST","/pedidos/"+id+"/conciliar",email,null,200);
            call("POST","/pedidos/"+id+"/conciliar",email,null,200);
            assertEquals(4,produtos.findById(pid).orElseThrow().getQuantidadeEstoque());
            assertEquals(count+1,pedidos.count());
            var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
            try {
                var a = executor.submit(() -> call("POST","/pedidos",email,body,201));
                var b = executor.submit(() -> call("POST","/pedidos",email,body,201));
                assertEquals(id,a.get().path("id").asLong()); assertEquals(id,b.get().path("id").asLong());
            } finally { executor.shutdownNow(); }
            assertEquals(count+1,pedidos.count());
            assertEquals("APROVADO",call("GET","/pedidos/"+id,email,null,200).path("statusPagamento").asText());
        }
    }

    private JsonNode call(String method,String path,String email,Object body,int expected) throws Exception {
        var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .request(org.springframework.http.HttpMethod.valueOf(method),"/api/v1"+path)
                .with(user(email).roles("CLIENTE")).with(csrf());
        if(body!=null)request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        var response=mvc.perform(request).andReturn().getResponse();
        assertEquals(expected,response.getStatus(),response.getContentAsString());
        return json.readTree(response.getContentAsString());
    }
}
