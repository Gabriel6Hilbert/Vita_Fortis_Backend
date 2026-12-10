package VitaFortis.demo.v1.controller;

import VitaFortis.demo.v1.dto.AvaliacaoRequestDto;
import VitaFortis.demo.v1.dto.Carrinho.CarrinhoItemRequestDto;
import VitaFortis.demo.v1.entity.Endereco;
import VitaFortis.demo.v1.entity.Produto;
import VitaFortis.demo.v1.entity.Usuario;
import VitaFortis.demo.v1.enums.TipoUsuario;
import VitaFortis.demo.v1.repository.*;
import VitaFortis.demo.v1.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:customer-corrections;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop", "logging.level.org.hibernate.SQL=WARN"})
@AutoConfigureMockMvc
@ActiveProfiles("homologacao")
class CustomerCorrectionsIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UsuarioRepository usuarios;
    @Autowired ProdutoRepository produtos;
    @Autowired EnderecoRepository enderecos;
    @Autowired CupomRepository cupons;
    @Autowired CarrinhoService carrinhos;
    @Autowired EnderecoService enderecoService;
    @Autowired AvaliacaoService avaliacoes;
    @Autowired PasswordEncoder encoder;
    Usuario cliente;
    Produto produto;

    @BeforeEach
    void novosDadosIsolados() {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        cliente = new Usuario();
        cliente.setNome("Cliente teste " + sufixo); cliente.setEmail(sufixo + "@example.test");
        cliente.setCpf(String.valueOf(Math.abs(UUID.randomUUID().getLeastSignificantBits()) % 100000000000L));
        cliente.setSenha(encoder.encode("Teste@123")); cliente.setTipo(TipoUsuario.CLIENTE);
        cliente = usuarios.saveAndFlush(cliente);
        produto = new Produto(); produto.setCodigo("QA-" + sufixo); produto.setNome("Produto teste isolado");
        produto.setPreco(new BigDecimal("20.00")); produto.setQuantidadeEstoque(20); produto.setAtivo(true);
        produto.setCategoria("PROTEINAS"); produto.setUnidade("UN");
        produto = produtos.saveAndFlush(produto);
    }

    @Test
    void enderecoInvalidoNaoPersisteMasSNValidoPersiste() throws Exception {
        for (Map<String, String> invalido : java.util.List.of(Map.of("cep", "00000000"), Map.of("uf", "XX"), Map.of("numero", "-1"))) {
            var corpo = new java.util.HashMap<String, Object>(Map.of("cep", "30140071", "logradouro", "Rua de teste", "numero", "10",
                    "bairro", "Centro", "cidade", "Belo Horizonte", "uf", "MG"));
            corpo.putAll(invalido);
            mvc.perform(post("/api/v1/usuarios/{id}/enderecos", cliente.getId()).with(user(cliente.getEmail())).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corpo)))
                    .andExpect(status().isUnprocessableEntity());
        }
        assertTrue(enderecos.findAllByUsuarioIdAndAtivoTrueOrderByPrincipalDescIdAsc(cliente.getId()).isEmpty());
        mvc.perform(post("/api/v1/usuarios/{id}/enderecos", cliente.getId()).with(user(cliente.getEmail())).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cep\":\"30140071\",\"logradouro\":\"Rua teste\",\"numero\":\"s/n\",\"bairro\":\"Centro\",\"cidade\":\"Belo Horizonte\",\"uf\":\"MG\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void checkoutRejeitaEnderecoLegadoInvalido() {
        Endereco e = new Endereco(); e.setUsuario(cliente); e.setCep("00000000"); e.setUf("XX"); e.setNumero("-1");
        e.setLogradouro("Rua teste"); e.setBairro("Centro"); e.setCidade("Teste");
        Endereco salvo = enderecos.saveAndFlush(e);
        assertThrows(IllegalArgumentException.class, () -> enderecoService.buscarParaCheckout(cliente.getId(), salvo.getId()));
    }

    @Test
    void telefoneOpcionalValidaDDDFormatoEDigitos() {
        assertNull(ValidacaoContato.telefone(""));
        assertNull(ValidacaoContato.telefone(null));
        assertEquals("+55 (31) 98888-7777", ValidacaoContato.telefone("+55 (31) 98888-7777"));
        assertEquals("(31) 3222-4444", ValidacaoContato.telefone("(31) 3222-4444"));
        for (String invalido : java.util.List.of("abc", "123", "20988887777", "319999999999", "3198888777")) {
            assertThrows(IllegalArgumentException.class, () -> ValidacaoContato.telefone(invalido), invalido);
        }
    }

    @Test
    void telefoneInvalidoRejeitadoNoCadastroEPerfil() throws Exception {
        mvc.perform(post("/api/v1/auth/cadastro").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("nome", "Cliente telefone", "email", "novo-telefone@example.test",
                                "cpf", "52998224725", "senha", "Teste@123", "telefone", "abc"))))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.detalhes.telefone").exists());
        mvc.perform(put("/api/v1/me").with(user(cliente.getEmail())).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Cliente telefone\",\"telefone\":\"abc\"}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.detalhes.telefone").exists());
        mvc.perform(put("/api/v1/me").with(user(cliente.getEmail())).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Cliente telefone\",\"telefone\":\"\"}"))
                .andExpect(status().isOk());
        assertNull(usuarios.findById(cliente.getId()).orElseThrow().getTelefone());
    }

    @Test
    void cuponsExpiradosIncompativeisERecuperacaoComValidoEmFixtureIsolada() throws Exception {
        CarrinhoItemRequestDto item = new CarrinhoItemRequestDto(); item.setProdutoId(produto.getId()); item.setQuantidade(1);
        carrinhos.adcionarItem(cliente.getId(), item, cliente.getEmail());
        for (boolean expirado : java.util.List.of(true, false)) {
            VitaFortis.demo.v1.entity.Cupom cupom = new VitaFortis.demo.v1.entity.Cupom();
            cupom.setCodigo("QA-" + UUID.randomUUID().toString().substring(0, 8));
            cupom.setTipo(VitaFortis.demo.v1.enums.CupomTipo.PERCENTUAL); cupom.setDesconto(BigDecimal.TEN);
            if (expirado) cupom.setDataVencimento(java.time.LocalDateTime.now(java.time.ZoneId.of("America/Sao_Paulo")).minusDays(1));
            else cupom.setMinSubtotal(new BigDecimal("1000.00"));
            cupons.saveAndFlush(cupom);
            mvc.perform(post("/api/v1/carrinhos/{id}/cupom/{codigo}", cliente.getId(), cupom.getCodigo())
                            .with(user(cliente.getEmail())).with(csrf()))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensagem").value(expirado
                            ? "Cupom expirado" : "Subtotal minimo do cupom nao atingido"));
            var sacola = carrinhos.obterCarrinho(cliente.getId(), cliente.getEmail());
            assertEquals(new BigDecimal("20.00"), sacola.getTotal());
            assertNull(sacola.getCupomCodigo());
        }
        mvc.perform(post("/api/v1/carrinhos/{id}/cupom/COLAB10", cliente.getId()).with(user(cliente.getEmail())).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(18));
        assertEquals(new BigDecimal("18.00"), carrinhos.obterCarrinho(cliente.getId(), cliente.getEmail()).getTotal());
    }

    @Test
    void loginInvalidoNaoRevelaExistenciaDoEmail() throws Exception {
        for (String email : java.util.List.of(cliente.getEmail(), "inexistente@example.test")) {
            mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("email", email, "senha", "senha incorreta"))))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.mensagem").value("E-mail ou senha inválidos."));
        }
    }

    @Test
    void transferenciaRepetidaECupomRemovidoPersistemSemDuplicar() throws Exception {
        var corpo = json.writeValueAsString(Map.of("produtoId", produto.getId(), "quantidade", 3));
        for (int i = 0; i < 3; i++) {
            mvc.perform(put("/api/v1/carrinhos/{id}/transferencia", cliente.getId()).with(user(cliente.getEmail())).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.carrinhoItens[0].quantidade").value(3));
        }
        carrinhos.aplicarCupom(cliente.getId(), "COLAB10", cliente.getEmail());
        mvc.perform(delete("/api/v1/carrinhos/{id}/cupom", cliente.getId()).with(user(cliente.getEmail())).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.descontos").value(0)).andExpect(jsonPath("$.total").value(60))
                .andExpect(jsonPath("$.cupomCodigo").doesNotExist()).andExpect(jsonPath("$.cashbackColaborador").doesNotExist());
        assertEquals(new BigDecimal("60.00"), carrinhos.obterCarrinho(cliente.getId(), cliente.getEmail()).getTotal());
        carrinhos.aplicarCupom(cliente.getId(), "COLAB10", cliente.getEmail());
        carrinhos.limparCarrinho(cliente.getId(), cliente.getEmail());
        assertNull(carrinhos.obterCarrinho(cliente.getId(), cliente.getEmail()).getCupomCodigo());
    }

    @Test
    void adicoesSimultaneasEAvaliacaoNaoPerdemAtualizacoes() throws Exception {
        int repeticoes = 8;
        ExecutorService executor = Executors.newFixedThreadPool(repeticoes + 1);
        CountDownLatch iniciar = new CountDownLatch(1);
        try {
            var tarefas = new java.util.ArrayList<Future<?>>();
            for (int i = 0; i < repeticoes; i++) tarefas.add(executor.submit(() -> {
                iniciar.await();
                CarrinhoItemRequestDto item = new CarrinhoItemRequestDto(); item.setProdutoId(produto.getId()); item.setQuantidade(1);
                return carrinhos.adcionarItem(cliente.getId(), item, cliente.getEmail());
            }));
            tarefas.add(executor.submit(() -> {
                iniciar.await();
                AvaliacaoRequestDto avaliacao = new AvaliacaoRequestDto(); avaliacao.setUsuarioId(cliente.getId()); avaliacao.setNota(4);
                return avaliacoes.criar(produto.getId(), avaliacao, cliente.getEmail());
            }));
            iniciar.countDown();
            for (Future<?> tarefa : tarefas) tarefa.get(25, TimeUnit.SECONDS);
            var sacola = carrinhos.obterCarrinho(cliente.getId(), cliente.getEmail());
            assertEquals(repeticoes, sacola.getCarrinhoItens().get(0).getQuantidade());
            assertEquals(new BigDecimal("160.00"), sacola.getTotal());
            Produto atual = produtos.findById(produto.getId()).orElseThrow();
            assertEquals(20, atual.getQuantidadeEstoque());
            assertEquals(new BigDecimal("4.00"), atual.getAvaliacaoMedia());
        } finally { executor.shutdownNow(); }
    }
}
