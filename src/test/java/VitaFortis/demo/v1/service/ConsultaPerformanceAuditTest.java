package VitaFortis.demo.v1.service;

import VitaFortis.demo.v1.entity.*;
import VitaFortis.demo.v1.enums.*;
import VitaFortis.demo.v1.dto.*;
import VitaFortis.demo.v1.repository.*;
import VitaFortis.demo.v1.integration.PagBankSandboxClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.nio.file.*;
import java.util.*;
import java.math.BigDecimal;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in diagnostic: ONLY the disposable loopback database, no outbound services. */
@SpringBootTest(properties={"spring.datasource.url=jdbc:mysql://127.0.0.1:33427/audit_vf?useSSL=false&allowPublicKeyRetrieval=true", "spring.datasource.username=root", "spring.datasource.password=", "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver", "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false", "EMAIL_ENABLED=false", "PAGBANK_SANDBOX_ENABLED=false", "spring.jpa.properties.hibernate.generate_statistics=true", "logging.level.org.hibernate.stat=OFF", "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF"})
@ActiveProfiles("homologacao") @AutoConfigureMockMvc
@EnabledIfSystemProperty(named="audit.phase", matches="before|after")
@org.junit.jupiter.api.TestMethodOrder(org.junit.jupiter.api.MethodOrderer.OrderAnnotation.class)
class ConsultaPerformanceAuditTest {
    @Autowired MockMvc mvc; @Autowired ObjectMapper json;
    @Autowired EntityManagerFactory emf; @Autowired PedidoService pedidos;
    @Autowired PedidoRepository pedidoRepo; @Autowired UsuarioRepository usuarios;
    @Autowired ProdutoRepository produtos; @Autowired ProdutoService produtoService;
    @Autowired FavoritoRepository favoritoRepo; @Autowired FavoritoService favoritoService;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Autowired javax.sql.DataSource dataSource;
    @Autowired EmailTransacionalService emails;
    final List<Map<String,Object>> rows=new ArrayList<>();
    String dataHash;
    interface Action { Object run() throws Exception; }
    Map<String,Object> sqlTotals(){return jdbc.queryForMap("SELECT coalesce(sum(COUNT_STAR),0) calls, coalesce(sum(SUM_TIMER_WAIT),0)/1000000000 ms, coalesce(sum(SUM_LOCK_TIME),0)/1000000000 lockMs, coalesce(sum(SUM_ROWS_SENT),0) rowsSent, coalesce(sum(SUM_ROWS_EXAMINED),0) rowsExamined FROM performance_schema.events_statements_summary_by_digest WHERE SCHEMA_NAME='audit_vf' AND DIGEST_TEXT NOT LIKE '%performance_schema%'");}
    Object measure(String name, String profile, int sample, Action action) throws Exception {
        var sqlBefore=sqlTotals();
        var durations=new ArrayList<Double>();
        var starts=new IdentityHashMap<org.springframework.transaction.TransactionExecution,Long>();
        var listener=new org.springframework.transaction.TransactionExecutionListener(){
            public void beforeBegin(org.springframework.transaction.TransactionExecution tx){starts.put(tx,System.nanoTime());}
            private void finish(org.springframework.transaction.TransactionExecution tx){var start=starts.remove(tx);if(start!=null)durations.add((System.nanoTime()-start)/1e6);}
            public void afterCommit(org.springframework.transaction.TransactionExecution tx,Throwable failure){finish(tx);}
            public void afterRollback(org.springframework.transaction.TransactionExecution tx,Throwable failure){finish(tx);}
        };
        var manager=(org.springframework.transaction.ConfigurableTransactionManager)transactionManager;manager.addListener(listener);
        var stats=emf.unwrap(SessionFactory.class).getStatistics(); stats.clear();
        long start=System.nanoTime(); Object result;
        try { result=action.run(); } finally {manager.getTransactionExecutionListeners().remove(listener);}
        var row=new LinkedHashMap<String,Object>(); row.put("action",name);row.put("profile",profile);row.put("sample",sample);
        row.put("ms",(System.nanoTime()-start)/1e6);row.put("statements",stats.getPrepareStatementCount());
        row.put("entitiesLoaded",stats.getEntityLoadCount());row.put("collectionFetches",stats.getCollectionFetchCount());row.put("transactions",stats.getTransactionCount());
        row.put("transactionDurationsMs",durations);
        var sqlAfter=sqlTotals();for(String key:sqlBefore.keySet())row.put("mysql_"+key,((Number)sqlAfter.get(key)).doubleValue()-((Number)sqlBefore.get(key)).doubleValue());
        if(result instanceof org.springframework.test.web.servlet.MvcResult r){row.put("status",r.getResponse().getStatus());row.put("bytes",r.getResponse().getContentAsByteArray().length);}
        rows.add(row);return result;
    }
    @Test @org.junit.jupiter.api.Order(1) void audit() throws Exception {
      try {
        assertFalse(emails.habilitado());
        dataHash=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(jdbc.queryForList("select codigo,preco,qtd_estoque,ativo from produto order by produto_id"))));
        // 1. Existing reference, WAITING Pix: controlled 150 ms provider latency, real MySQL transactions.
        var user=usuarios.findByEmail("cliente@vitafortis.test").orElseThrow();
        var p=new Pedido();p.setUsuario(user);p.setStatus(StatusCompra.PENDENTE);p.setFormaRecebimento(FormaRecebimento.RETIRADA);p.setFormaPagamento("PIX");p.setReferenciaPagamento("CHAR_audit");p.setTotal(BigDecimal.TEN);p.setItems(new ArrayList<>());p=pedidoRepo.saveAndFlush(p);long id=p.getId();
        ReflectionTestUtils.setField(pedidos,"pagBankSandbox",true);ReflectionTestUtils.setField(pedidos,"pagBankToken","diagnostic-fake");
        try(var mock=mockConstruction(PagBankSandboxClient.class,(client,ctx)->when(client.consultarCobranca("CHAR_audit")).thenAnswer(call->{
          boolean tx=TransactionSynchronizationManager.isActualTransactionActive();long start=System.nanoTime();Thread.sleep(150);
          var pool=((com.zaxxer.hikari.HikariDataSource)dataSource).getHikariPoolMXBean();
          rows.add(Map.of("action","provider-controlled","transactionActive",tx,"ms",(System.nanoTime()-start)/1e6,"mysqlRecordLocks",jdbc.queryForObject("select count(*) from performance_schema.data_locks where OBJECT_SCHEMA='audit_vf' and LOCK_TYPE='RECORD'",Long.class),"poolAwaiting",pool.getThreadsAwaitingConnection(),"poolActive",pool.getActiveConnections()));
          return json.readTree("{\"id\":\"CHAR_audit\",\"status\":\"WAITING\",\"amount\":{\"value\":1000,\"currency\":\"BRL\"},\"qr_code\":{\"text\":\"synthetic-pix\"}}");
        }))){for(int i=0;i<6;i++)measure("reconcile-controlled","CLIENTE",i,()->pedidos.conciliarSandbox(id,user.getEmail()));}
        ReflectionTestUtils.setField(pedidos,"pagBankSandbox",false);
        // 2. Roles independently, login/session and positive/negative authorization.
        for(String role:List.of("cliente","colaborador","admin")){
          for(int i=0;i<6;i++){
            var csrf=mvc.perform(get("/api/v1/auth/csrf")).andReturn();var token=json.readTree(csrf.getResponse().getContentAsString());var session=(MockHttpSession)csrf.getRequest().getSession();
            var login=(org.springframework.test.web.servlet.MvcResult)measure("login",role,i,()->mvc.perform(post("/api/v1/auth/login").session(session).header(token.get("headerName").asText(),token.get("token").asText()).contentType("application/json").content("{\"email\":\""+role+"@vitafortis.test\",\"senha\":\"Teste@123\"}")).andReturn());assertEquals(200,login.getResponse().getStatus());
            var me=(org.springframework.test.web.servlet.MvcResult)measure("authenticated-read",role,i,()->mvc.perform(get("/api/v1/me").session(session)).andReturn());assertEquals(200,me.getResponse().getStatus());
            var admin=(org.springframework.test.web.servlet.MvcResult)measure("admin-products",role,i,()->mvc.perform(get("/api/v1/admin/produtos").session(session)).andReturn());assertEquals(role.equals("admin")?200:403,admin.getResponse().getStatus());
            assertEquals(204,mvc.perform(post("/api/v1/auth/logout").session(session).header(token.get("headerName").asText(),token.get("token").asText())).andReturn().getResponse().getStatus());
          }
        }
        // 3. Same data, pages and filters, no caches; sample zero is the first call.
        for(String path:List.of("/api/v1/produtos?tamanho=12","/api/v1/produtos?tamanho=100","/api/v1/produtos?busca=HML&pagina=1"))for(int i=0;i<6;i++)measure(path,"ANONIMO",i,()->mvc.perform(get(path)).andReturn());
        var favorites=produtos.findAll().stream().filter(Produto::isAtivo).limit(12).toList();
        for(String role:List.of("cliente","colaborador","admin")){
            var owner=usuarios.findByEmail(role+"@vitafortis.test").orElseThrow();
            for(var product:favorites){var favorite=new Favorito();favorite.setUsuario(owner);favorite.setProduto(product);favoritoRepo.saveAndFlush(favorite);}
            for(int i=0;i<6;i++)measure("favorites-12",role,i,()->favoritoService.listar(owner.getId(),owner.getEmail()));
        }
        // 4. Idempotent edit of a synthetic seeded product; full DTO preserves its fields.
        long productId=produtos.findByCodigoIgnoreCase("HML-WHEY").orElseThrow().getId();
        var response=produtoService.getByIdAdmin(productId);var mapper=json.copy().configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,false);var dto=mapper.convertValue(response,ProdutoRequestDto.class);
        for(int i=0;i<6;i++)measure("product-update","ADMIN",i,()->produtoService.update(productId,dto));
        rows.add(Map.of("action","explain-duplicate", "plan",jdbc.queryForList("EXPLAIN SELECT produto_id FROM produto WHERE upper(codigo)=upper('HML-WHEY') AND produto_id<>0 LIMIT 1")));
      } finally {
        var out=Path.of("output/auditoria-consultas-2026-12-11");Files.createDirectories(out);
        Files.writeString(out.resolve(System.getProperty("audit.phase")+"-backend.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(Map.of("time",java.time.OffsetDateTime.now().toString(),"mysql",jdbc.queryForObject("select version()",String.class),"dataHash",dataHash,"environment","isolated 127.0.0.1:33427, create-drop synthetic seed; no external email/provider", "samples",rows)));
      }
    }

    @Test @org.junit.jupiter.api.Order(2) @EnabledIfSystemProperty(named="audit.phase",matches="after")
    void respostasForaDeOrdemNaoDuplicamEstoqueNemRegridemPagamento() throws Exception {
        var user=usuarios.findByEmail("cliente@vitafortis.test").orElseThrow();
        var product=produtos.findByCodigoIgnoreCase("HML-WHEY").orElseThrow();int stock=product.getQuantidadeEstoque();
        var p=new Pedido();p.setUsuario(user);p.setStatus(StatusCompra.PENDENTE);p.setFormaRecebimento(FormaRecebimento.RETIRADA);p.setFormaPagamento("PIX");p.setReferenciaPagamento("CHAR_concurrency");p.setSubtotal(BigDecimal.TEN);p.setTotal(BigDecimal.TEN);
        var item=new ItemCompra();item.setProduto(product);item.setQuantidade(1);item.setPrecoUnitario(BigDecimal.TEN);item.setPedido(p);p.setItems(new ArrayList<>(List.of(item)));long id=pedidoRepo.saveAndFlush(p).getId();
        ReflectionTestUtils.setField(pedidos,"pagBankSandbox",true);ReflectionTestUtils.setField(pedidos,"pagBankToken","diagnostic-fake");
        var reached=new java.util.concurrent.CountDownLatch(2);var approved=new java.util.concurrent.CountDownLatch(1);var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var results=new ArrayList<java.util.concurrent.Future<String>>();
            for(String state:List.of("PAID","WAITING"))results.add(pool.submit(()->{
                try(var mock=mockConstruction(PagBankSandboxClient.class,(client,ctx)->when(client.consultarCobranca("CHAR_concurrency")).thenAnswer(call->{
                    assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
                    reached.countDown();assertTrue(reached.await(10,java.util.concurrent.TimeUnit.SECONDS));
                    if(state.equals("WAITING"))assertTrue(approved.await(10,java.util.concurrent.TimeUnit.SECONDS));
                    return json.readTree("{\"id\":\"CHAR_concurrency\",\"status\":\""+state+"\",\"amount\":{\"value\":1000,\"currency\":\"BRL\"}}");
                }))){String status=pedidos.conciliarSandbox(id,user.getEmail()).getStatusPagamento();if(state.equals("PAID"))approved.countDown();return status;}
            }));
            for(var result:results)assertEquals("APROVADO",result.get(20,java.util.concurrent.TimeUnit.SECONDS));
            assertEquals(stock-1,produtos.findById(product.getId()).orElseThrow().getQuantidadeEstoque());
            assertEquals(StatusPagamento.APROVADO,pedidoRepo.findById(id).orElseThrow().getStatusPagamento());
            assertThrows(org.springframework.security.access.AccessDeniedException.class,()->pedidos.conciliarSandbox(id,"colaborador@vitafortis.test"));
            Files.writeString(Path.of("output/auditoria-consultas-2026-12-11/concurrency-mysql.json"),"{\"status\":\"Passou\",\"database\":\"MySQL 8.0.44 isolated\",\"provider\":\"controlled mock\",\"parallelCalls\":2,\"order\":\"PAID then stale WAITING\",\"stockDebits\":1,\"otherOwnerDenied\":true}");
        } finally {pool.shutdownNow();ReflectionTestUtils.setField(pedidos,"pagBankSandbox",false);}
    }

    @Test @org.junit.jupiter.api.Order(3) @EnabledIfSystemProperty(named="audit.phase",matches="after")
    void codigoUnicoMantemCadastroEdicaoEComparacaoSemDiferenciarCaixa() throws Exception {
        long existing=produtos.findByCodigoIgnoreCase("HML-WHEY").orElseThrow().getId();
        var mapper=json.copy().configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,false);
        var dto=mapper.convertValue(produtoService.getByIdAdmin(existing),ProdutoRequestDto.class);
        dto.setCodigo("AUDIT-UNIQUE");var created=produtoService.create(dto);assertNotNull(created.getId());
        dto.setCodigo("audit-unique");assertThrows(IllegalArgumentException.class,()->produtoService.create(dto));
        assertEquals("AUDIT-UNIQUE",produtoService.update(created.getId(),dto).getCodigo());
        dto.setCodigo("hml-whey");assertThrows(IllegalArgumentException.class,()->produtoService.update(created.getId(),dto));
        assertEquals("AUDIT-UNIQUE",produtoService.getByIdAdmin(created.getId()).getCodigo());
        Files.writeString(Path.of("output/auditoria-consultas-2026-12-11/product-mysql.json"),"{\"status\":\"Passou\",\"environment\":\"MySQL isolated\",\"createPersisted\":true,\"ownCodeAllowed\":true,\"caseInsensitiveDuplicateCreateRejected\":true,\"caseInsensitiveDuplicateEditRejected\":true,\"failedEditRolledBack\":true}");
    }
}
