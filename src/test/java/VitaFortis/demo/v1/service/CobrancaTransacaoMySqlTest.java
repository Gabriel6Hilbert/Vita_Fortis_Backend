package VitaFortis.demo.v1.service;

import VitaFortis.demo.v1.entity.*;
import VitaFortis.demo.v1.enums.*;
import VitaFortis.demo.v1.dto.*;
import VitaFortis.demo.v1.dto.Carrinho.CarrinhoItemRequestDto;
import VitaFortis.demo.v1.repository.*;
import VitaFortis.demo.v1.integration.PagBankSandboxClient;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Opt-in: MySQL descartável local + provedor controlado; nenhum envio externo. */
@SpringBootTest(properties={"spring.datasource.url=jdbc:mysql://127.0.0.1:33427/audit_charge?useSSL=false&allowPublicKeyRetrieval=true",
 "spring.datasource.username=root","spring.datasource.password=","spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
 "spring.jpa.hibernate.ddl-auto=create-drop","spring.flyway.enabled=false","spring.jpa.open-in-view=true",
 "PAGBANK_SANDBOX_ENABLED=true","PAGBANK_SANDBOX_TOKEN=diagnostic-fake","EMAIL_ENABLED=false",
 "vita-fortis.email.enabled=false","vita-fortis.catalogo-ftw.importar=false"})
@EnabledIfSystemProperty(named="charge.phase",matches="before|after")
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CobrancaTransacaoMySqlTest {
 @Autowired PedidoService service; @Autowired CarrinhoService carts; @Autowired PedidoRepository orders;
 @Autowired UsuarioRepository users; @Autowired ProdutoRepository products; @Autowired ObjectMapper json;
 @Autowired CarrinhoRepository cartRepository;
 @Autowired JdbcTemplate jdbc; @Autowired PlatformTransactionManager transactions; @Autowired EmailTransacionalService emails;
 @Autowired javax.sql.DataSource dataSource;
 @Autowired org.springframework.context.ApplicationContext context;
 @Autowired org.springframework.test.web.servlet.MockMvc mvc;
 static final AtomicLong cpfs=new AtomicLong(12345670000L);
 final Path out=Path.of("output/auditoria-consultas-2026-12-11/cobranca-sem-transacao");
 record Fixture(Usuario user,Produto product,PedidoRequestDto request){}
 Fixture fixture() {
  assertFalse(emails.habilitado());String suffix=UUID.randomUUID().toString();
  var u=new Usuario();u.setNome("Fixture isolada");u.setEmail(suffix+"@example.test");u.setCpf(String.valueOf(cpfs.incrementAndGet()));u.setSenha("fixture-hash");u.setTipo(TipoUsuario.CLIENTE);u.setAtivo(true);u=users.saveAndFlush(u);
  var p=new Produto();p.setCodigo("CHARGE-"+suffix);p.setNome("Fixture cobrança");p.setCategoria("PROTEINAS");p.setPreco(BigDecimal.TEN);p.setQuantidadeEstoque(10);p.setAtivo(true);p=products.saveAndFlush(p);
  var add=new CarrinhoItemRequestDto();add.setProdutoId(p.getId());add.setQuantidade(1);carts.adcionarItem(u.getId(),add,u.getEmail());
  var item=new ItemCompraRequestDto();item.setProdutoId(p.getId());item.setQuantidade(1);
  var dto=new PedidoRequestDto();dto.setUsuarioId(u.getId());dto.setFormaPagamento("PIX");dto.setFormaRecebimento(FormaRecebimento.RETIRADA);dto.setItens(List.of(item));
  var review=service.revisar(dto,u.getEmail());dto.setRevisaoVersao(review.getRevisaoVersao());dto.setTotalRevisado(BigDecimal.TEN);return new Fixture(u,p,dto);
 }
 JsonNode response(String key,String status) throws Exception {
  return json.readTree("""
   {"id":"ORDE_fixture","reference_id":"%s","charges":[{"id":"CHAR_fixture","status":"%s",
   "amount":{"value":1000,"currency":"BRL"},"qr_code":{"text":"PIX-SYNTHETIC-NOT-PAYABLE"},
   "payment_method":{"type":"PIX","pix":{"expiration_date":"2026-12-11T23:00:00Z"}}}]}
   """.formatted(key,status));
 }
 long timeoutIntent(Fixture f) {
  try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.criarPix(anyString(),any(),any(),anyString())).thenThrow(new org.springframework.web.client.ResourceAccessException("controlled timeout")))){
   assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.criar(f.request(),f.user().getEmail()));
  }
  var list=orders.findAllByUsuarioIdOrderByDataPedidoDesc(f.user().getId());assertEquals(1,list.size());assertNull(list.get(0).getReferenciaPagamento());return list.get(0).getId();
 }
 @Test @Order(1) void measure() throws Exception {
  var rows=new ArrayList<Map<String,Object>>();
  try{
   for(String action:List.of("create","recover-pix"))for(int sample=0;sample<6;sample++){
    var f=fixture();long id=action.equals("recover-pix")?timeoutIntent(f):0;
    var durations=new ArrayList<Double>();var starts=new IdentityHashMap<TransactionExecution,Long>();
    var listener=new TransactionExecutionListener(){public void beforeBegin(TransactionExecution t){starts.put(t,System.nanoTime());}public void afterCommit(TransactionExecution t,Throwable e){finish(t);}public void afterRollback(TransactionExecution t,Throwable e){finish(t);}void finish(TransactionExecution t){var s=starts.remove(t);if(s!=null)durations.add((System.nanoTime()-s)/1e6);}};
    var manager=(ConfigurableTransactionManager)transactions;manager.addListener(listener);
    var remote=new LinkedHashMap<String,Object>();long start=System.nanoTime();
    try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.criarPix(anyString(),any(),any(),anyString())).thenAnswer(inv->{
      remote.put("transactionActive",TransactionSynchronizationManager.isActualTransactionActive());
      remote.put("poolActive",((com.zaxxer.hikari.HikariDataSource)dataSource).getHikariPoolMXBean().getActiveConnections());
      remote.put("recordLocks",jdbc.queryForObject("select count(*) from performance_schema.data_locks where OBJECT_SCHEMA='audit_charge' and LOCK_TYPE='RECORD'",Long.class));
      long r=System.nanoTime();Thread.sleep(200);remote.put("ms",(System.nanoTime()-r)/1e6);return response(inv.getArgument(0),"WAITING");
    }))){
      var result=action.equals("create")?service.criar(f.request(),f.user().getEmail()):service.conciliarSandbox(id,f.user().getEmail());
      double elapsed=(System.nanoTime()-start)/1e6;
      var saved=orders.findById(result.getId()).orElseThrow();assertEquals("PIX-SYNTHETIC-NOT-PAYABLE",saved.getPixCopiaECola());assertEquals(StatusPagamento.PENDENTE,saved.getStatusPagamento());
      rows.add(Map.of("action",action,"sample",sample,"ms",elapsed,"transactionMs",List.copyOf(durations),"provider",remote));
    }finally{manager.getTransactionExecutionListeners().remove(listener);}
   }
  }finally{Files.createDirectories(out);Files.writeString(out.resolve(System.getProperty("charge.phase")+".json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(Map.of("time",java.time.OffsetDateTime.now().toString(),"mysql",jdbc.queryForObject("select version()",String.class),"environment","isolated audit_charge; real MySQL, controlled provider, emails disabled","samples",rows)));}
 }

 @Test @Order(2) @EnabledIfSystemProperty(named="charge.phase",matches="after")
 void concorrenciaEntreInstanciasNaoReenviaENaoApagaSacolaAlterada() throws Exception {
  var f=fixture();var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();var calls=new AtomicInteger();
  try(var noNetwork=mockConstruction(PagBankSandboxClient.class)){
   var pending=pool.submit(()->{try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.criarPix(anyString(),any(),any(),anyString())).thenAnswer(inv->{
    calls.incrementAndGet();assertFalse(TransactionSynchronizationManager.isActualTransactionActive());entered.countDown();assertTrue(release.await(15,TimeUnit.SECONDS));return response(inv.getArgument(0),"WAITING");
   }))){return httpCreate(f);}});
   assertTrue(entered.await(15,TimeUnit.SECONDS));
   var other=context.getAutowireCapableBeanFactory().createBean(PedidoService.class);
   long id=orders.findAllByUsuarioIdOrderByDataPedidoDesc(f.user().getId()).get(0).getId();
   for(int i=0;i<3;i++){assertEquals(id,other.criar(f.request(),f.user().getEmail()).getId());assertEquals(id,other.conciliarSandbox(id,f.user().getEmail()).getId());}
   assertEquals(0,noNetwork.constructed().size());
   var add=new CarrinhoItemRequestDto();add.setProdutoId(f.product().getId());add.setQuantidade(1);carts.adcionarItem(f.user().getId(),add,f.user().getEmail());
   release.countDown();assertEquals(id,pending.get(15,TimeUnit.SECONDS).getId());assertEquals(1,calls.get());
   int quantity=new org.springframework.transaction.support.TransactionTemplate(transactions).execute(s->cartRepository.findByUsuarioIdAndAtivoTrue(f.user().getId()).orElseThrow().getItens().stream().mapToInt(CarrinhoItem::getQuantidade).sum());
   assertEquals(2,quantity);assertEquals("PIX-SYNTHETIC-NOT-PAYABLE",orders.findById(id).orElseThrow().getPixCopiaECola());
  }finally{release.countDown();pool.shutdownNow();}
 }

 @Test @Order(3) @EnabledIfSystemProperty(named="charge.phase",matches="after")
 void expiracaoDaReservaFazFencingDeRespostaERecusaAntigas() throws Exception {
  for(boolean oldError:List.of(false,true)){
   var f=fixture();var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();var keys=new CopyOnWriteArrayList<String>();
   try{
    var old=pool.submit(()->{try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.criarPix(anyString(),any(),any(),anyString())).thenAnswer(inv->{
     keys.add(inv.getArgument(0));entered.countDown();assertTrue(release.await(15,TimeUnit.SECONDS));
     if(oldError)throw org.springframework.web.client.HttpClientErrorException.create(org.springframework.http.HttpStatus.BAD_REQUEST,"controlled",org.springframework.http.HttpHeaders.EMPTY,"{\"error_messages\":[{\"code\":\"40002\"}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8),java.nio.charset.StandardCharsets.UTF_8);
     return response(inv.getArgument(0),"WAITING");
    }))){return service.criar(f.request(),f.user().getEmail());}});
    assertTrue(entered.await(15,TimeUnit.SECONDS));long id=orders.findAllByUsuarioIdOrderByDataPedidoDesc(f.user().getId()).get(0).getId();
    jdbc.update("update pedido set pagamento_execucao_ate=date_sub(current_timestamp(6),interval 1 second) where pedido_id=?",id);
    try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.criarPix(anyString(),any(),any(),anyString())).thenAnswer(inv->{keys.add(inv.getArgument(0));return response(inv.getArgument(0),"PAID");}))){
     var other=context.getAutowireCapableBeanFactory().createBean(PedidoService.class);assertEquals("APROVADO",other.conciliarSandbox(id,f.user().getEmail()).getStatusPagamento());
    }
    release.countDown();assertEquals("APROVADO",old.get(15,TimeUnit.SECONDS).getStatusPagamento());
    assertEquals(2,keys.size());assertEquals(keys.get(0),keys.get(1));assertEquals(9,products.findById(f.product().getId()).orElseThrow().getQuantidadeEstoque());
    assertEquals(1,orders.findAllByUsuarioIdOrderByDataPedidoDesc(f.user().getId()).size());
   }finally{release.countDown();pool.shutdownNow();}
  }
 }

 @Test @Order(4) @EnabledIfSystemProperty(named="charge.phase",matches="after")
 void timeoutEReservaOrfaRetomamPayloadOriginalSemNovaIntencao() throws Exception {
  var f=fixture();long id=timeoutIntent(f);var intent=orders.findById(id).orElseThrow();String key=intent.getChaveIdempotencia(),buyer=intent.getPagamentoComprador(),expiry=intent.getPixExpiraEm();
  assertNull(intent.getPagamentoExecucaoId());
  f.user().setNome("Fixture alterada");f.user().setCpf(String.valueOf(cpfs.incrementAndGet()));users.saveAndFlush(f.user());
  jdbc.update("update pedido set pagamento_execucao_id=?,pagamento_execucao_ate=date_sub(current_timestamp(6),interval 1 second) where pedido_id=?",UUID.randomUUID().toString(),id);
  try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.criarPix(anyString(),any(),any(),anyString())).thenAnswer(inv->{
   assertEquals(key,inv.getArgument(0));assertEquals(BigDecimal.TEN.setScale(2),inv.getArgument(1));
   assertEquals(json.readValue(buyer,PagBankSandboxClient.Cliente.class),inv.getArgument(2));assertEquals(expiry,inv.getArgument(3));return response(key,"WAITING");
  }))){var other=context.getAutowireCapableBeanFactory().createBean(PedidoService.class);assertEquals(id,other.conciliarSandbox(id,f.user().getEmail()).getId());}
  var saved=orders.findById(id).orElseThrow();assertEquals("CHAR_fixture",saved.getReferenciaPagamento());assertNull(saved.getPagamentoExecucaoId());assertNull(saved.getPagamentoExecucaoAte());assertEquals("PIX-SYNTHETIC-NOT-PAYABLE",saved.getPixCopiaECola());
  var wrong=fixture();try(var noNetwork=mockConstruction(PagBankSandboxClient.class)){assertThrows(org.springframework.security.access.AccessDeniedException.class,()->service.conciliarSandbox(id,wrong.user().getEmail()));assertEquals(0,noNetwork.constructed().size());}
 }

 @Test @Order(5) @EnabledIfSystemProperty(named="charge.phase",matches="after")
 void falhaDeEstoqueNaoPerdeCobrancaNemReenviaPost() throws Exception {
  var f=fixture();var calls=new AtomicInteger();
  try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.criarPix(anyString(),any(),any(),anyString())).thenAnswer(inv->{
   calls.incrementAndGet();jdbc.update("update produto set qtd_estoque=0 where produto_id=?",f.product().getId());return response(inv.getArgument(0),"PAID");
  }))){assertThrows(IllegalArgumentException.class,()->service.criar(f.request(),f.user().getEmail()));}
  var saved=orders.findAllByUsuarioIdOrderByDataPedidoDesc(f.user().getId()).get(0);assertEquals("CHAR_fixture",saved.getReferenciaPagamento());assertEquals("PAID",saved.getPagamentoStatusProvedor());assertEquals(StatusPagamento.PENDENTE,saved.getStatusPagamento());
  try(var noNetwork=mockConstruction(PagBankSandboxClient.class)){assertEquals(saved.getId(),service.criar(f.request(),f.user().getEmail()).getId());assertEquals(0,noNetwork.constructed().size());}
  assertEquals(1,calls.get());assertEquals(0,products.findById(f.product().getId()).orElseThrow().getQuantidadeEstoque());
  jdbc.update("update produto set qtd_estoque=10 where produto_id=?",f.product().getId());
  var add=new CarrinhoItemRequestDto();add.setProdutoId(f.product().getId());add.setQuantidade(1);carts.adcionarItem(f.user().getId(),add,f.user().getEmail());
  f.request().getItens().get(0).setQuantidade(2);var revised=service.revisar(f.request(),f.user().getEmail());f.request().setRevisaoVersao(revised.getRevisaoVersao());f.request().setTotalRevisado(new BigDecimal("20.00"));
  try(var noNetwork=mockConstruction(PagBankSandboxClient.class)){assertThrows(VitaFortis.demo.exception.RevisaoDivergenteException.class,()->service.criar(f.request(),f.user().getEmail()));assertEquals(0,noNetwork.constructed().size());}
  try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.consultarCobranca("CHAR_fixture")).thenAnswer(inv->response("unused","PAID").path("charges").path(0)))){
   assertEquals("APROVADO",service.conciliarSandbox(saved.getId(),f.user().getEmail()).getStatusPagamento());assertEquals("APROVADO",service.conciliarSandbox(saved.getId(),f.user().getEmail()).getStatusPagamento());
  }
  assertEquals(9,products.findById(f.product().getId()).orElseThrow().getQuantidadeEstoque());
 }

 @Test @Order(6) @EnabledIfSystemProperty(named="charge.phase",matches="after")
 void httpComOpenInViewNaoMantemConexaoOuTransacaoNoProvedor() throws Exception {
  for(boolean recovery:List.of(false,true)){
  var f=fixture();long id=recovery?timeoutIntent(f):0;
  try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.criarPix(anyString(),any(),any(),anyString())).thenAnswer(inv->{
   assertFalse(TransactionSynchronizationManager.isActualTransactionActive());assertEquals(0,((com.zaxxer.hikari.HikariDataSource)dataSource).getHikariPoolMXBean().getActiveConnections());return response(inv.getArgument(0),"WAITING");
  }))){
   var r=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(recovery?"/api/v1/pedidos/"+id+"/conciliar":"/api/v1/pedidos")
    .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(f.user().getEmail()).roles("CLIENTE"))
    .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).contentType("application/json").content(json.writeValueAsString(f.request()))).andReturn();
   assertEquals(recovery?200:201,r.getResponse().getStatus());
  }
  }
 }

 @Test @Order(7) @EnabledIfSystemProperty(named="charge.phase",matches="after")
 void migrationV13PreservaDadosEReexecutaSemMudancas() throws Exception {
  String url="jdbc:mysql://127.0.0.1:33427/audit_charge_migration?useSSL=false&allowPublicKeyRetrieval=true";
  try(var c=java.sql.DriverManager.getConnection(url,"root","");var s=c.createStatement()){
   s.execute("drop table if exists flyway_schema_history");s.execute("drop table if exists pedido");
   s.execute("create table pedido(pedido_id bigint primary key,total decimal(12,2))");s.execute("insert into pedido values(901,10),(902,20)");
  }
  var flyway=org.flywaydb.core.Flyway.configure().dataSource(url,"root","").baselineOnMigrate(true).baselineVersion("12").load();
  assertEquals(1,flyway.migrate().migrationsExecuted);assertEquals(0,flyway.migrate().migrationsExecuted);flyway.validate();
  try(var c=java.sql.DriverManager.getConnection(url,"root","");var s=c.createStatement();var r=s.executeQuery("select count(*),sum(total),count(pagamento_execucao_id),count(pagamento_execucao_ate),count(pagamento_status_provedor) from pedido")){
   assertTrue(r.next());assertEquals(2,r.getInt(1));assertEquals(new BigDecimal("30.00"),r.getBigDecimal(2));assertEquals(0,r.getInt(3));assertEquals(0,r.getInt(4));assertEquals(0,r.getInt(5));
  }
 }

 @Test @Order(8) @EnabledIfSystemProperty(named="charge.phase",matches="after")
 void falhaDepoisDaCapturaRetomaSacolaSemOutroPost() throws Exception {
  var f=fixture();var calls=new AtomicInteger();
  jdbc.execute("create trigger audit_fail_cart before delete on carrinho_item for each row signal sqlstate '45000' set message_text='controlled application failure'");
  try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.criarPix(anyString(),any(),any(),anyString())).thenAnswer(inv->{calls.incrementAndGet();return response(inv.getArgument(0),"WAITING");}))){
   assertThrows(RuntimeException.class,()->service.criar(f.request(),f.user().getEmail()));
  }finally{jdbc.execute("drop trigger if exists audit_fail_cart");}
  var saved=orders.findAllByUsuarioIdOrderByDataPedidoDesc(f.user().getId()).get(0);
  assertEquals("CHAR_fixture",saved.getReferenciaPagamento());assertEquals("PIX-SYNTHETIC-NOT-PAYABLE",saved.getPixCopiaECola());
  try(var noNetwork=mockConstruction(PagBankSandboxClient.class)){assertEquals(saved.getId(),httpCreate(f).getId());assertEquals(0,noNetwork.constructed().size());}
  int quantity=new org.springframework.transaction.support.TransactionTemplate(transactions).execute(s->cartRepository.findByUsuarioIdAndAtivoTrue(f.user().getId()).orElseThrow().getItens().size());
  assertEquals(0,quantity);assertEquals(1,calls.get());
 }

 @Test @Order(9) @EnabledIfSystemProperty(named="charge.phase",matches="after")
 void respostaObsoletaNaoLimpaReservaNovaAindaSemReferencia() throws Exception {
  var f=fixture();var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var pool=Executors.newSingleThreadExecutor();
  try{
   var old=pool.submit(()->{try(var clients=mockConstruction(PagBankSandboxClient.class,(c,x)->when(c.criarPix(anyString(),any(),any(),anyString())).thenAnswer(inv->{entered.countDown();assertTrue(release.await(15,TimeUnit.SECONDS));return response(inv.getArgument(0),"WAITING");}))){return service.criar(f.request(),f.user().getEmail());}});
   assertTrue(entered.await(15,TimeUnit.SECONDS));long id=orders.findAllByUsuarioIdOrderByDataPedidoDesc(f.user().getId()).get(0).getId();String newOwner=UUID.randomUUID().toString();
   jdbc.update("update pedido set pagamento_execucao_id=?,pagamento_execucao_ate=date_add(current_timestamp(6),interval 60 second) where pedido_id=?",newOwner,id);
   release.countDown();var thrown=assertThrows(ExecutionException.class,()->old.get(15,TimeUnit.SECONDS));
   assertInstanceOf(org.springframework.web.server.ResponseStatusException.class,thrown.getCause());assertEquals(409,((org.springframework.web.server.ResponseStatusException)thrown.getCause()).getStatusCode().value());
   var saved=orders.findById(id).orElseThrow();assertEquals(newOwner,saved.getPagamentoExecucaoId());assertNull(saved.getReferenciaPagamento());assertEquals(StatusPagamento.PENDENTE,saved.getStatusPagamento());
  }finally{release.countDown();pool.shutdownNow();}
 }

 PedidoResponseDto httpCreate(Fixture f) throws Exception {
  var response=mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/pedidos")
   .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(f.user().getEmail()).roles("CLIENTE"))
   .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).contentType("application/json").content(json.writeValueAsString(f.request()))).andReturn().getResponse();
  assertEquals(201,response.getStatus());return json.readValue(response.getContentAsString(),PedidoResponseDto.class);
 }
}
