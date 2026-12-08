package VitaFortis.demo.v1.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import java.sql.DriverManager;
import static org.junit.jupiter.api.Assertions.assertEquals;

class FlywaySafetyTest {
    @Test
    void segundaExecucaoNaoRepeteMigracoes() throws Exception {
        String url = "jdbc:h2:mem:flyway_seguro;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (var connection = DriverManager.getConnection(url, "sa", ""); var statement = connection.createStatement()) {
            statement.execute("create table usuario (usuario_id bigint primary key, senha varchar(60) not null)");
            statement.execute("insert into usuario values (1, repeat('a', 60))");
            statement.execute("create table pedido (pedido_id bigint primary key)");
            statement.execute("create table produto (produto_id bigint primary key, preco decimal(12,2), desc_percent decimal(5,2), desc_valor decimal(12,2))");
        }
        Flyway flyway = Flyway.configure().dataSource(url, "sa", "").baselineOnMigrate(true).baselineVersion("0").load();
        int esperadas = flyway.info().pending().length;
        assertEquals(esperadas, flyway.migrate().migrationsExecuted);
        flyway.validate();
        assertEquals(0, flyway.migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement();
             var registros = statement.executeQuery("select senha from usuario where usuario_id=1")) {
            org.junit.jupiter.api.Assertions.assertTrue(registros.next());
            assertEquals("a".repeat(60), registros.getString("senha"));
            assertEquals(255, registros.getMetaData().getPrecision(1));
        }
    }

    @Test
    void esquemaLegadoIntegralPodeSerBaselinedNaVersaoDois() throws Exception {
        String url = "jdbc:h2:mem:flyway_baseline2;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (var connection = DriverManager.getConnection(url, "sa", ""); var statement = connection.createStatement()) {
            statement.execute("create table usuario (usuario_id bigint primary key, senha varchar(60) not null, destino_cashback varchar(20))");
            statement.execute("create table solicitacao_privacidade (solicitacao_id bigint primary key)");
            statement.execute("create table auditoria_solicitacao_privacidade (auditoria_id bigint primary key)");
            statement.execute("create table pedido (pedido_id bigint primary key)");
            statement.execute("create table produto (produto_id bigint primary key, preco decimal(12,2), desc_percent decimal(5,2), desc_valor decimal(12,2))");
        }
        Flyway flyway = Flyway.configure().dataSource(url, "sa", "").baselineOnMigrate(true).baselineVersion("2").load();
        flyway.baseline();
        int esperadas = flyway.info().pending().length;
        assertEquals(esperadas, flyway.migrate().migrationsExecuted);
        flyway.validate();
        assertEquals(0, flyway.info().pending().length);
    }
}
