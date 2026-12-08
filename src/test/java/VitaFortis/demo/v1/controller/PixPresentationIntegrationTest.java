package VitaFortis.demo.v1.controller;

import VitaFortis.demo.v1.entity.*;
import VitaFortis.demo.v1.enums.*;
import VitaFortis.demo.v1.repository.*;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:pix_ui;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "PAGBANK_SANDBOX_ENABLED=true", "PAGBANK_SANDBOX_TOKEN="})
@AutoConfigureMockMvc @Transactional
class PixPresentationIntegrationTest {
 @Autowired MockMvc mvc;
 @Autowired UsuarioRepository usuarios;
 @Autowired PedidoRepository pedidos;
 @Autowired EntityManager em;

 @Test void qrPersistidoVoltaNaListaSomenteDoProprietario() throws Exception {
  Usuario u=new Usuario();u.setNome("Cliente QA");u.setEmail("pix@example.test");u.setCpf("00100100101");u.setSenha("hash-fixture");u.setTipo(TipoUsuario.CLIENTE);u.setAtivo(true);usuarios.save(u);
  Pedido p=new Pedido();p.setUsuario(u);p.setStatus(StatusCompra.PENDENTE);p.setFormaRecebimento(FormaRecebimento.RETIRADA);p.setFormaPagamento("PIX");p.setReferenciaPagamento("CHAR_fixture");
  p.setPixCopiaECola("PIX-SIMULADO-NAO-PAGAR");p.setPixQrCodeUrl("https://sandbox.api.pagseguro.com/qrcode/QRCO_00000000-0000-0000-0000-000000000000/png");p.setItems(new java.util.ArrayList<>());
  pedidos.saveAndFlush(p);Long id=p.getId(),uid=u.getId();em.clear();
  var cliente=user("pix@example.test").roles("CLIENTE");
  mvc.perform(get("/api/v1/pedidos/usuario/"+uid).with(cliente)).andExpect(status().isOk()).andExpect(jsonPath("$[0].pixCopiaECola").value("PIX-SIMULADO-NAO-PAGAR")).andExpect(jsonPath("$[0].statusPagamento").value("PENDENTE"));
  mvc.perform(get("/api/v1/pedidos/"+id).with(user("outra@example.test").roles("CLIENTE"))).andExpect(status().isForbidden());
  mvc.perform(get("/api/v1/pedidos/configuracao-pagamento").with(cliente)).andExpect(status().isOk()).andExpect(jsonPath("$.modo").value("INDISPONIVEL")).andExpect(jsonPath("$.token").doesNotExist());
  mvc.perform(get("/api/v1/pedidos/configuracao-pagamento")).andExpect(status().isForbidden());
 }
}
