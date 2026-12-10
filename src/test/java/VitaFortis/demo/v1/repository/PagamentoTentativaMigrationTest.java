package VitaFortis.demo.v1.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import java.sql.DriverManager;
import static org.junit.jupiter.api.Assertions.*;

class PagamentoTentativaMigrationTest {
    @Test void adicionaCamposPreservaPedidoEImpedeChaveDuplicada() throws Exception {
        String url="jdbc:h2:mem:pix_migration;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement()) {
            s.execute("create table pedido(pedido_id bigint primary key, total decimal(12,2))");
            s.execute("insert into pedido values(41,449.82),(42,449.82)");
        }
        var f=Flyway.configure().dataSource(url,"sa","").baselineOnMigrate(true).baselineVersion("11").load();
        assertEquals(1,f.migrate().migrationsExecuted); assertEquals(0,f.migrate().migrationsExecuted);
        try(var c=DriverManager.getConnection(url,"sa","");var s=c.createStatement()) {
            try(var r=s.executeQuery("select count(*),sum(total) from pedido")) {
                r.next();assertEquals(2,r.getInt(1));assertEquals("899.64",r.getBigDecimal(2).toPlainString());
            }
            s.execute("update pedido set chave_idempotencia='fixture-unique' where pedido_id=41");
            assertThrows(java.sql.SQLException.class,()->s.execute("update pedido set chave_idempotencia='fixture-unique' where pedido_id=42"));
        }
    }
}
