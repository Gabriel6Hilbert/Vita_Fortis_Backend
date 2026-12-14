package VitaFortis.demo.v1.service;

import VitaFortis.demo.v1.dto.*;
import VitaFortis.demo.v1.dto.Carrinho.CarrinhoItemRequestDto;
import VitaFortis.demo.v1.entity.*;
import VitaFortis.demo.v1.enums.*;
import VitaFortis.demo.v1.repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.nio.file.*;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Mesma fixture em H2 na suíte e MySQL descartável por -Dqueries.mysql=true. */
@SpringBootTest(properties={"spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "spring.jpa.open-in-view=false", "spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.stat=OFF", "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF",
        "EMAIL_ENABLED=false", "vita-fortis.email.enabled=false", "PAGBANK_SANDBOX_ENABLED=false",
        "vita-fortis.catalogos-im-darkness.importar=false"})
@ActiveProfiles("homologacao")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ConsultasLojaPerformanceTest {
    @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
        boolean mysql=Boolean.getBoolean("queries.mysql");
        r.add("spring.datasource.url",()->mysql?"jdbc:mysql://127.0.0.1:33427/audit_queries?useSSL=false&allowPublicKeyRetrieval=true":"jdbc:h2:mem:query_round2;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        r.add("spring.datasource.driver-class-name",()->mysql?"com.mysql.cj.jdbc.Driver":"org.h2.Driver");
        r.add("spring.datasource.username",()->mysql?"root":"sa");r.add("spring.datasource.password",()->"");
    }
    @Autowired MetricasService metrics; @Autowired CarrinhoService carts; @Autowired PedidoService orders;
    @Autowired ProdutoService catalog; @Autowired UsuarioRepository users; @Autowired ProdutoRepository products;
    @Autowired PedidoRepository orderRepo; @Autowired JdbcTemplate jdbc; @Autowired EntityManagerFactory emf;
    @Autowired ObjectMapper json; @Autowired EmailTransacionalService emails;
    final List<Produto> fixtureProducts=new ArrayList<>(); final List<Map<String,Object>> measurements=new ArrayList<>();
    Long owner; String ownerEmail="cliente@vitafortis.test";
    interface Action { Object run(); }
    final LocalDate from=LocalDate.of(2032,2,1),to=LocalDate.of(2032,2,28);

    @BeforeAll void seed() {
        assertFalse(emails.habilitado());var user=users.findByEmail(ownerEmail).orElseThrow();owner=user.getId();
        var other=users.findByEmail("cliente2@vitafortis.test").orElseThrow();
        for(int i=0;i<40;i++){
            var p=new Produto();p.setCodigo("Q2-"+i);p.setNome(String.format("Consulta fixture %02d",i));
            p.setDescricao("Busca combinada da rodada dois");p.setMarca("Q2-MARCA");p.setCategoria(i%2==0?"PROTEINAS":"VITAMINAS");
            p.setPreco(new BigDecimal("10.00"));p.setQuantidadeEstoque(i==39?0:100);p.setAtivo(true);
            p.setObjetivos(Set.of("PERFORMANCE","ENERGIA"));p.setEsportes(Set.of("MUSCULACAO","CORRIDA"));
            if(i%4==0)p.setDescontoPercentual(new BigDecimal("10.00"));
            fixtureProducts.add(products.saveAndFlush(p));
        }
        for(int i=0;i<130;i++){
            var p=new Pedido();p.setUsuario(i<120&&i%2!=0?other:user);p.setTotal(new BigDecimal("50.00"));p.setSubtotal(new BigDecimal("50.00"));
            p.setStatus(i%3==0&&i<120?StatusCompra.PENDENTE:StatusCompra.PAGAMENTO_APROVADO);
            p.setStatusPagamento(i%3==0&&i<120?StatusPagamento.PENDENTE:StatusPagamento.APROVADO);
            p.setFormaRecebimento(i%2==0?FormaRecebimento.RETIRADA:FormaRecebimento.ENTREGA);p.setFormaPagamento("PIX");
            p.setItems(new ArrayList<>());
            for(int j=0;j<2;j++){var item=new ItemCompra();item.setPedido(p);item.setProduto(fixtureProducts.get((i+j)%40));item.setQuantidade(j+1);item.setPrecoUnitario(new BigDecimal(j==0?"10.00":"20.00"));p.getItems().add(item);}
            var history=new HistoricoStatusPedido();history.setPedido(p);history.setStatus(p.getStatus());history.setObservacao("Fixture isolada");p.getHistoricoStatus().add(history);
            p=orderRepo.saveAndFlush(p);
            jdbc.update("update pedido set data_pedido=? where pedido_id=?",Timestamp.valueOf(i<120?from.plusDays(i%28).atTime(12,0):LocalDate.of(2032,1,20).atTime(12,0)),p.getId());
        }
        for(int i=0;i<12;i++){var item=new CarrinhoItemRequestDto();item.setProdutoId(fixtureProducts.get(i).getId());item.setQuantidade(1);carts.adcionarItem(owner,item,ownerEmail);}
    }
    Object measure(String name,int sample,Action action){
        var stats=emf.unwrap(SessionFactory.class).getStatistics();stats.clear();long start=System.nanoTime();Object result=action.run();
        measurements.add(Map.of("action",name,"sample",sample,"ms",(System.nanoTime()-start)/1e6,
                "sql",stats.getPrepareStatementCount(),"entities",stats.getEntityLoadCount(),"collectionFetches",stats.getCollectionFetchCount()));
        return result;
    }
    ProdutoFiltroDto filter(){var f=new ProdutoFiltroDto();f.setBusca("Consulta fixture");f.setMarca("Q2-MARCA");f.setCategoria("PROTEINAS");f.setObjetivos(Set.of("PERFORMANCE","ENERGIA"));f.setEsportes(Set.of("MUSCULACAO","CORRIDA"));f.setTamanho(7);f.setOrdenacao(ProdutoOrdenacao.PRECO_ASC);return f;}

    @Test @Order(1) void medeLeiturasComDatasetPersistido() throws Exception {
        for(int i=0;i<3;i++){
            measure("cart-12",i,()->carts.obterCarrinho(owner,ownerEmail));
            measure("customer-orders-70",i,()->orders.listarUsuario(owner,ownerEmail));
            measure("admin-orders-130",i,orders::listarTodos);
            measure("dashboard-120",i,()->metrics.obter(from,to,"admin@vitafortis.test"));
            measure("catalog-combined-filter",i,()->catalog.listarPublicos(filter()));
        }
        String phase=System.getProperty("queries.phase","suite");
        if(!phase.equals("suite")){
            var out=Path.of("output/otimizacao-consultas-2026-12-14");Files.createDirectories(out);
            Files.writeString(out.resolve(phase+".json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(Map.of("at",OffsetDateTime.now().toString(),"mysql",Boolean.getBoolean("queries.mysql"),"orders",130,"catalogFixture",40,"cartItems",12,"samples",measurements)));
        }
        if(phase.equals("after")){
            for(var row:measurements)if((int)row.get("sample")>0){
                if(row.get("action").equals("dashboard-120")){assertTrue((long)row.get("entities")<=1,row.toString());assertTrue((long)row.get("sql")<=6,row.toString());}
                if(row.get("action").equals("admin-orders-130"))assertTrue((long)row.get("sql")<20,row.toString());
                if(row.get("action").equals("customer-orders-70"))assertTrue((long)row.get("sql")<12,row.toString());
                if(row.get("action").equals("cart-12"))assertTrue((long)row.get("sql")<24,row.toString());
            }
        }
    }
    @Test @Order(2) void metricasMantemValoresAutorizacaoEIntervalos(){
        var result=metrics.obter(from,to,"admin@vitafortis.test");
        assertEquals(0,new BigDecimal("4000.00").compareTo(result.faturamento()));assertEquals(80,result.pedidos());
        assertEquals(240,result.produtosVendidos());assertEquals(2,result.clientes());assertEquals(40,result.aguardandoRetirada());assertEquals(40,result.pedidosEntrega());
        assertEquals(0,new BigDecimal("50.00").compareTo(result.ticketMedio()));assertEquals(0,new BigDecimal("700.00").compareTo(result.comparacaoFaturamentoPercentual()));
        assertEquals(20,result.vendasRecentes().size());assertEquals(10,result.maisVendidos().size());
        assertEquals(240,result.categorias().values().stream().mapToLong(Long::longValue).sum());assertEquals(80,result.status().values().stream().mapToLong(Long::longValue).sum());
        assertTrue(result.estoqueBaixo().stream().anyMatch(p->p.produtoId().equals(fixtureProducts.get(39).getId())));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->metrics.obter(from,to,ownerEmail));
        var collaborator=users.findByEmail("colaborador@vitafortis.test").orElseThrow();boolean previousPermission=collaborator.isPermissaoRelatorios();
        try {
            collaborator.setPermissaoRelatorios(false);users.saveAndFlush(collaborator);
            assertThrows(org.springframework.security.access.AccessDeniedException.class,()->metrics.obter(from,to,collaborator.getEmail()));
            collaborator.setPermissaoRelatorios(true);users.saveAndFlush(collaborator);
            assertEquals(80,metrics.obter(from,to,collaborator.getEmail()).pedidos());
        } finally {collaborator.setPermissaoRelatorios(previousPermission);users.saveAndFlush(collaborator);}
        assertThrows(IllegalArgumentException.class,()->metrics.obter(to,from,"admin@vitafortis.test"));
        var empty=metrics.obter(LocalDate.of(2040,1,1),LocalDate.of(2040,1,2),"admin@vitafortis.test");assertEquals(0,empty.pedidos());assertEquals(0,empty.faturamento().signum());
    }
    @Test @Order(3) void pedidosPreservamItensHistoricoEIsolamento(){
        var mine=orders.listarUsuario(owner,ownerEmail);assertEquals(70,mine.size());
        assertTrue(mine.stream().allMatch(p->p.getUsuarioId().equals(owner)&&p.getItens().size()==2&&p.getHistoricoStatus().size()==1));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->orders.listarUsuario(owner,"cliente2@vitafortis.test"));
        var f=new PedidoFiltroDto(null,from,to,null,null,null,null,StatusPagamento.APROVADO);assertEquals(80,orders.listarTodos(f).size());
    }
    @Test @Order(4) void filtrosCombinadosMantemTotalPaginasEPrecoFinal(){
        var f=filter();Set<Long> ids=new HashSet<>();BigDecimal previous=BigDecimal.ZERO;
        for(int page=0;page<3;page++){f.setPagina(page);var result=catalog.listarPublicos(f);assertEquals(20,result.getTotalElements());
            for(var p:result){assertTrue(ids.add(p.getId()));assertTrue(p.getPrecoFinal().compareTo(previous)>=0);previous=p.getPrecoFinal();}}
        assertEquals(20,ids.size());
    }
    @Test @Order(5) void carrinhoReconciliaPrecosERemoveItemSemTotalFantasma(){
        var changed=fixtureProducts.get(1);jdbc.update("update produto set preco=12 where produto_id=?",changed.getId());
        var cart=carts.obterCarrinho(owner,ownerEmail);assertTrue(cart.isPrecoAlterado());assertEquals(1,cart.getAlteracoesPreco().size());
        var expected=cart.getCarrinhoItens().stream().map(i->i.getSubtotal()).reduce(BigDecimal.ZERO,BigDecimal::add);assertEquals(0,expected.compareTo(cart.getSubtotal()));
        var item=cart.getCarrinhoItens().get(0);var update=new CarrinhoItemRequestDto();update.setItemId(item.getItemId());update.setQuantidade(0);
        var removed=carts.atualizarQuantidade(owner,update,ownerEmail);assertEquals(11,removed.getCarrinhoItens().size());assertEquals(0,expected.subtract(item.getSubtotal()).compareTo(removed.getTotal()));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->carts.obterCarrinho(owner,"cliente2@vitafortis.test"));
    }
    @Test @Order(6) void paginacaoDeNomesEVendasEmpatadosUsaIdComoDesempate(){
        jdbc.update("update produto set nome='Consulta fixture empate',total_vendido=0 where marca='Q2-MARCA'");
        var expected=fixtureProducts.stream().filter(p->p.getCategoria().equals("PROTEINAS")).map(Produto::getId).sorted().toList();
        for(var sort:List.of(ProdutoOrdenacao.NOME_ASC,ProdutoOrdenacao.NOME_DESC)){
            var f=filter();f.setOrdenacao(sort);
            for(boolean bestSellers:List.of(false,true)){
                f.setMaisVendidos(bestSellers);List<Long> actual=new ArrayList<>();
                for(int page=0;page<3;page++){f.setPagina(page);var result=catalog.listarPublicos(f);assertEquals(20,result.getTotalElements());result.forEach(p->actual.add(p.getId()));}
                assertEquals(expected,actual);
            }
        }
    }
}
