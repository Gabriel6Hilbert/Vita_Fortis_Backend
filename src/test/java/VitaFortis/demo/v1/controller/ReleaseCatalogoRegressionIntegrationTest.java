package VitaFortis.demo.v1.controller;

import VitaFortis.demo.config.*;
import VitaFortis.demo.v1.entity.Produto;
import VitaFortis.demo.v1.repository.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Regressões RT01/RT05 em banco H2 próprio; nenhuma conexão externa. */
@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:release_catalog;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.stat=OFF", "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF"})
@AutoConfigureMockMvc
@ActiveProfiles("homologacao")
@Transactional
class ReleaseCatalogoRegressionIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ProdutoRepository produtos;
    @Autowired UsuarioRepository usuarios;
    @Autowired CupomRepository cupons;
    @Autowired HomologacaoDataInitializer hml;
    @Autowired CatalogoFtwDataInitializer ftw;
    @Autowired CatalogosImDarknessDataInitializer im;
    @Autowired CatalogoCadastroInitializer cadastro;
    @Autowired EntityManager em;
    @Autowired EntityManagerFactory emf;

    @Test
    void ordenaPorPrecoFinalAntesDePaginarNosDoisSentidosComDesempateEstavel() throws Exception {
        String marca = "RT01-" + UUID.randomUUID();
        List<Produto> fixture = List.of(
                produto(marca, "249.90", "10", null), produto(marca, "248", null, null),
                produto(marca, "300", null, "100"), produto(marca, "100.05", "10", null),
                produto(marca, "100", null, "150"), produto(marca, "200", "0", "150"),
                produto(marca, "200", null, "0"), produto(marca, "150", "100", null));
        assertEquals(new BigDecimal("90.04"), fixture.get(3).getPrecoFinal());
        for (String ordem : List.of("PRECO_ASC", "PRECO_DESC")) {
            Comparator<Produto> criterio = Comparator.comparing(Produto::getPrecoFinal);
            if (ordem.equals("PRECO_DESC")) criterio = criterio.reversed();
            List<Produto> esperado = fixture.stream().sorted(criterio.thenComparing(Produto::getId)).toList();
            List<Long> ids = new ArrayList<>();
            for (int pagina = 0; pagina < 3; pagina++) {
                JsonNode resultado = pagina(marca, ordem, pagina);
                assertEquals(8, resultado.path("totalElements").asInt());
                assertEquals(3, resultado.path("totalPages").asInt());
                for (JsonNode item : resultado.path("content")) {
                    Produto referencia = esperado.get(ids.size());
                    assertEquals(referencia.getId().longValue(), item.path("id").asLong());
                    assertEquals(0, referencia.getPrecoFinal().compareTo(item.path("precoFinal").decimalValue()));
                    ids.add(item.path("id").asLong());
                }
            }
            assertEquals(8, new HashSet<>(ids).size());
            assertEquals(esperado.stream().map(Produto::getId).toList(), ids);
        }
    }

    @Test
    void reinicializacaoPreservaEstoquePrecoConteudoEContasJaRevisados() {
        Produto kit = produtos.findByCodigoIgnoreCase("HML-KIT-ROTINA").orElseThrow();
        kit.setPreco(new BigDecimal("222.22")); kit.setQuantidadeEstoque(8); kit.setNome("Kit revisado");
        kit.setAtivo(false); kit.setDescontoPercentual(new BigDecimal("7.50")); kit.setTotalVendido(123);
        kit.getAtributos().put("quantidadeItens", "4"); kit.getAtributos().put("conteudoKit", "Conteúdo revisado");
        Produto simples = produtos.findByCodigoIgnoreCase("HML-WHEY").orElseThrow();
        simples.setPreco(new BigDecimal("111.11")); simples.setQuantidadeEstoque(3); simples.setMarca("Marca revisada");
        var colaborador = usuarios.findByEmail("colaborador@vitafortis.test").orElseThrow();
        colaborador.setNome("Colaborador revisado"); colaborador.setAtivo(false); colaborador.setPermissaoRelatorios(false);
        String senhaAnterior = colaborador.getSenha();
        var cupom = cupons.findByCodigoIgnoreCase("COLAB10").orElseThrow();
        cupom.setDesconto(new BigDecimal("25.00")); cupom.setAtivo(false);
        em.flush();
        Long versaoKit = kit.getVersao(), versaoSimples = simples.getVersao();
        hml.run(); hml.run(); em.flush(); em.clear();
        Produto persistido = produtos.findById(kit.getId()).orElseThrow();
        assertEquals(new BigDecimal("222.22"), persistido.getPreco());
        assertEquals(8, persistido.getQuantidadeEstoque()); assertFalse(persistido.isAtivo());
        assertEquals("Kit revisado", persistido.getNome()); assertEquals(123, persistido.getTotalVendido());
        assertEquals(new BigDecimal("7.50"), persistido.getDescontoPercentual());
        assertEquals("4", persistido.getAtributos().get("quantidadeItens"));
        assertEquals("Conteúdo revisado", persistido.getAtributos().get("conteudoKit"));
        assertEquals(versaoKit, persistido.getVersao());
        Produto simplesPersistido = produtos.findById(simples.getId()).orElseThrow();
        assertEquals(new BigDecimal("111.11"), simplesPersistido.getPreco()); assertEquals(3, simplesPersistido.getQuantidadeEstoque());
        assertEquals("Marca revisada", simplesPersistido.getMarca()); assertEquals(versaoSimples, simplesPersistido.getVersao());
        var usuario = usuarios.findById(colaborador.getId()).orElseThrow();
        assertEquals("Colaborador revisado", usuario.getNome()); assertFalse(usuario.isAtivo());
        assertFalse(usuario.isPermissaoRelatorios()); assertEquals(senhaAnterior, usuario.getSenha());
        var cupomPersistido = cupons.findById(cupom.getId()).orElseThrow();
        assertFalse(cupomPersistido.isAtivo()); assertEquals(new BigDecimal("25.00"), cupomPersistido.getDesconto());
    }

    @Test
    void criaSomenteFixtureAusenteSemRedefinirAsExistentes() {
        Produto existente = produtos.findByCodigoIgnoreCase("HML-KIT-ROTINA").orElseThrow();
        existente.setQuantidadeEstoque(6); em.flush();
        long quantidade = produtos.count();
        var ausente = produtos.findByCodigoIgnoreCase("HML-INATIVO").orElseThrow();
        produtos.delete(ausente); produtos.flush();
        hml.run(); em.flush();
        assertEquals(quantidade, produtos.count());
        assertFalse(produtos.findByCodigoIgnoreCase("HML-INATIVO").orElseThrow().isAtivo());
        assertEquals(6, produtos.findById(existente.getId()).orElseThrow().getQuantidadeEstoque());
    }

    @Test
    void repeticaoDosInitializersUsaProjecoesSemEscritasOuConsultasPorSKU() throws Exception {
        em.flush(); em.clear();
        var estatistica = emf.unwrap(SessionFactory.class).getStatistics();
        estatistica.clear();
        ftw.run(); im.run(); cadastro.run(); hml.run(); em.flush();
        long consultas = estatistica.getPrepareStatementCount();
        assertEquals(0, estatistica.getEntityInsertCount());
        assertEquals(0, estatistica.getEntityUpdateCount());
        assertEquals(0, estatistica.getEntityDeleteCount());
        assertTrue(consultas <= 22, "Reexecução deve ter custo limitado, observado: " + consultas);
        System.out.println("STARTUP_REPLAY preparedStatements=" + consultas + " inserts=0 updates=0 deletes=0");
    }

    private Produto produto(String marca, String preco, String percentual, String desconto) {
        Produto p = new Produto(); p.setCodigo("RT01-" + UUID.randomUUID()); p.setNome("Fixture ordenação");
        p.setCategoria("PROTEINAS"); p.setMarca(marca); p.setPreco(new BigDecimal(preco)); p.setQuantidadeEstoque(1);
        if (percentual != null) p.setDescontoPercentual(new BigDecimal(percentual));
        if (desconto != null) p.setDescontoValor(new BigDecimal(desconto));
        return produtos.saveAndFlush(p);
    }

    private JsonNode pagina(String marca, String ordem, int pagina) throws Exception {
        var resposta = mvc.perform(get("/api/v1/produtos").param("marca", marca).param("ordenacao", ordem)
                        .param("pagina", String.valueOf(pagina)).param("tamanho", "3"))
                .andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(resposta.getContentAsString());
    }
}
