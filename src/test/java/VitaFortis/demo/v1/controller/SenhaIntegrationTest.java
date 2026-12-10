package VitaFortis.demo.v1.controller;

import VitaFortis.demo.v1.entity.Usuario;
import VitaFortis.demo.v1.enums.TipoUsuario;
import VitaFortis.demo.v1.repository.UsuarioRepository;
import VitaFortis.demo.v1.service.EmailTransacionalService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:politica_senha;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@Transactional
class SenhaIntegrationTest {
    private static final String EMAIL = "senhas@example.org";
    private static final String CADASTRO = "/api/v1/auth/cadastro";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String RESET = "/api/v1/auth/redefinicao-senha";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UsuarioRepository usuarios;
    @MockitoBean EmailTransacionalService emails;

    @Test
    void cadastroRejeitaCurtaEComumEAceitaFraseLongaUnicodeCompleta() throws Exception {
        mvc.perform(cadastro("abc12345")).andExpect(status().isBadRequest());
        mvc.perform(cadastro("qwertyuiopasdfghjkl")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("comum")));
        mvc.perform(cadastro("🌊".repeat(14))).andExpect(status().isBadRequest());
        mvc.perform(cadastro("mar".repeat(86))).andExpect(status().isBadRequest());
        String frase = "café com pétalas no jardim ".repeat(4) + "🌊";
        mvc.perform(cadastro(frase)).andExpect(status().isCreated()).andExpect(jsonPath("$.senha").doesNotExist());
        assertTrue(usuarios.findByEmail(EMAIL).orElseThrow().getSenha().startsWith("{pbkdf2-sha256-v1}"));
        mvc.perform(login(Normalizer.normalize(frase, Normalizer.Form.NFD))).andExpect(status().isOk());
        mvc.perform(login(frase + "x")).andExpect(status().isUnauthorized());
    }

    @Test
    void loginLegadoETrocaNaConta() throws Exception {
        var legado = new Usuario();
        legado.setNome("Cliente");
        legado.setCpf("93541134780");
        legado.setEmail(EMAIL);
        legado.setTipo(TipoUsuario.CLIENTE);
        legado.setAtivo(true);
        String antiga = "legado42";
        legado.setSenha(new BCryptPasswordEncoder().encode(antiga));
        usuarios.saveAndFlush(legado);
        var sessao = (MockHttpSession) mvc.perform(login(antiga)).andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
        mvc.perform(body(put("/api/v1/me/senha").session(sessao), Map.of("senhaAtual", antiga, "novaSenha", "curta")))
                .andExpect(status().isBadRequest());
        String nova = "nuvens deslizam pelo morro";
        mvc.perform(body(put("/api/v1/me/senha").session(sessao), Map.of("senhaAtual", antiga, "novaSenha", nova)))
                .andExpect(status().isNoContent());
        mvc.perform(login(antiga)).andExpect(status().isUnauthorized());
        mvc.perform(login(nova)).andExpect(status().isOk());
    }

    @Test
    void recuperacaoRejeitaSenhaFracaSemConsumirTokenEPermiteLoginAposTroca() throws Exception {
        String inicial = "bambu junto da janela";
        String nova = "folhas sobre a ponte";
        mvc.perform(cadastro(inicial)).andExpect(status().isCreated());
        when(emails.configurado()).thenReturn(true);
        mvc.perform(body(post("/api/v1/auth/recuperacao-senha"), Map.of("email", EMAIL))).andExpect(status().isOk());
        var token = ArgumentCaptor.forClass(String.class);
        verify(emails).enviarRecuperacaoSenha(eq(EMAIL), eq("Cliente"), token.capture());
        mvc.perform(body(post(RESET), Map.of("token", token.getValue(), "novaSenha", "minhasenha123456")))
                .andExpect(status().isBadRequest());
        mvc.perform(login(inicial)).andExpect(status().isOk());
        mvc.perform(body(post(RESET), Map.of("token", token.getValue(), "novaSenha", nova))).andExpect(status().isOk());
        mvc.perform(login(inicial)).andExpect(status().isUnauthorized());
        mvc.perform(login(nova)).andExpect(status().isOk());
        mvc.perform(body(post(RESET), Map.of("token", token.getValue(), "novaSenha", inicial))).andExpect(status().isBadRequest());
    }

    @Test
    void cadastroAdministrativoDeColaboradorAplicaMesmaPolitica() throws Exception {
        mvc.perform(body(post("/api/v1/admin/usuarios/colaboradores").with(user("admin").roles("ADMIN")), dados("curta")))
                .andExpect(status().isBadRequest());
        mvc.perform(body(post("/api/v1/admin/usuarios/colaboradores").with(user("admin").roles("ADMIN")),
                dados("veredas antes do riacho"))).andExpect(status().isCreated());
    }

    private Map<String, String> dados(String senha) {
        return Map.of("email", EMAIL, "nome", "Cliente", "cpf", "935.411.347-80", "senha", senha);
    }

    private MockHttpServletRequestBuilder cadastro(String senha) throws Exception {
        return body(post(CADASTRO), dados(senha));
    }

    private MockHttpServletRequestBuilder login(String senha) throws Exception {
        return body(post(LOGIN), Map.of("email", EMAIL, "senha", senha));
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, Map<String, String> data) throws Exception {
        return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(data));
    }
}
