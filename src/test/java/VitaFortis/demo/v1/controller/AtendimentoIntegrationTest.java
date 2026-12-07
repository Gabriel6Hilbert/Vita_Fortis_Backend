package VitaFortis.demo.v1.controller;

import VitaFortis.demo.v1.entity.Pedido;
import VitaFortis.demo.v1.entity.Usuario;
import VitaFortis.demo.v1.enums.*;
import VitaFortis.demo.v1.repository.PedidoRepository;
import VitaFortis.demo.v1.repository.UsuarioRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:atendimento;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "vitafortis.atendimento.email=atendimento@vitafortis.com.br",
        "vitafortis.loja.email=lojavitafortis@gmail.com"
})
@AutoConfigureMockMvc
@Transactional
class AtendimentoIntegrationTest {
    private static final String ADMIN = "/api/v1/admin/atendimento";
    private static final String SAC = "/api/v1/atendimento";
    private static final String DADOS = """
            {"whatsapp":"+55 (11) 99999-1111","telefone":"5511999992222","email":"sac@example.org",
            "horario":"Segunda a sexta","mensagem":"Olá","whatsappAtivo":true,"telefoneAtivo":false,"emailAtivo":false}
            """;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UsuarioRepository usuarios;
    @Autowired PedidoRepository pedidos;

    @Test
    void suporteEContatoAdicionalUtilizamSeusEnderecos() throws Exception {
        mvc.perform(get(SAC)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("atendimento@vitafortis.com.br"))
                .andExpect(jsonPath("$.emailAtivo").value(true));
        mvc.perform(get("/api/v1/loja")).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("lojavitafortis@gmail.com"));
    }

    @Test
    void canaisPublicosRefletemConfiguracaoPersistida() throws Exception {
        var admin = user("admin").roles("ADMIN");
        mvc.perform(put(ADMIN).with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(DADOS))
                .andExpect(status().isOk()).andExpect(jsonPath("$.whatsapp").value("5511999991111"));
        mvc.perform(get(ADMIN).with(admin)).andExpect(jsonPath("$.telefone").value("5511999992222"));
        mvc.perform(get(SAC)).andExpect(status().isOk()).andExpect(jsonPath("$.horario").value("Segunda a sexta"))
                .andExpect(jsonPath("$.whatsappAtivo").value(true)).andExpect(jsonPath("$.telefone").value(""))
                .andExpect(jsonPath("$.email").value("")).andExpect(jsonPath("$.telefoneAtivo").value(false));
        mvc.perform(get("/central-de-atendimento")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
    }

    @Test
    void configuracaoExigeAdministradorCsrfECanaisValidos() throws Exception {
        mvc.perform(get(ADMIN)).andExpect(status().isForbidden());
        for (String role : new String[]{"CLIENTE", "COLABORADOR"}) {
            var usuario = user("pessoa").roles(role);
            mvc.perform(get(ADMIN).with(usuario)).andExpect(status().isForbidden());
            mvc.perform(put(ADMIN).with(usuario).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(DADOS))
                    .andExpect(status().isForbidden());
        }
        var admin = user("admin").roles("ADMIN");
        mvc.perform(put(ADMIN).with(admin).contentType(MediaType.APPLICATION_JSON).content(DADOS))
                .andExpect(status().isForbidden());
        mvc.perform(put(ADMIN).with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(DADOS.replace("+55 (11) 99999-1111", "")))
                .andExpect(status().isBadRequest());
        mvc.perform(put(ADMIN).with(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(DADOS.replace("sac@example.org", "inválido")))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void listaSomenteResumoDePedidosDoUsuarioDaSessao() throws Exception {
        var meu = pedido("comprador1@example.org", "00100100101");
        var outro = pedido("comprador2@example.org", "00200200202");
        mvc.perform(get(SAC + "/pedidos")).andExpect(status().isForbidden());
        var resposta = mvc.perform(get(SAC + "/pedidos").with(user(meu.getUsuario().getEmail()).roles("CLIENTE"))
                        .param("usuarioId", outro.getUsuario().getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(meu.getId())).andExpect(jsonPath("$[0].status").value("PENDENTE"))
                .andReturn().getResponse().getContentAsByteArray();
        var resumo = mapper.readTree(resposta).get(0);
        assertEquals(Set.of("id", "nomeCliente", "dataPedido", "total", "formaPagamento", "status", "statusPagamento"),
                resumo.properties().stream().map(java.util.Map.Entry::getKey).collect(java.util.stream.Collectors.toSet()));
        mvc.perform(get("/api/v1/pedidos/" + outro.getId()).with(user(meu.getUsuario().getEmail()).roles("CLIENTE")))
                .andExpect(status().isForbidden());
    }

    private Pedido pedido(String email, String cpf) {
        Usuario usuario = new Usuario();
        usuario.setNome("Cliente");
        usuario.setEmail(email);
        usuario.setCpf(cpf);
        usuario.setSenha("credencial-de-teste");
        usuario.setTipo(TipoUsuario.CLIENTE);
        usuario.setAtivo(true);
        Pedido pedido = new Pedido();
        pedido.setUsuario(usuarios.save(usuario));
        pedido.setStatus(StatusCompra.PENDENTE);
        pedido.setFormaRecebimento(FormaRecebimento.RETIRADA);
        pedido.setFormaPagamento("PIX");
        pedido.setReferenciaPagamento("dado-interno");
        return pedidos.saveAndFlush(pedido);
    }
}
