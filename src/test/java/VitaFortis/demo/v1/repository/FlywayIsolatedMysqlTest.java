package VitaFortis.demo.v1.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.DriverManager;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(named = "VF_FLYWAY_ISOLATED_MYSQL", matches = "true")
class FlywayIsolatedMysqlTest {
    @Test
    void migraBancoDescartavelPreservandoPrecoEValidaReexecucao() throws Exception {
        String base = "jdbc:mysql://127.0.0.1:33406/";
        String schema = "vitafortis_qa_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = DriverManager.getConnection(base, "root", ""); var sql = connection.createStatement()) {
            sql.execute("create database " + schema);
        }
        String url = base + schema;
        try (var connection = DriverManager.getConnection(url, "root", ""); var sql = connection.createStatement()) {
            sql.execute("create table usuario (usuario_id bigint primary key)");
            sql.execute("create table produto (produto_id bigint primary key, preco decimal(12,2), desc_percent decimal(5,2), desc_valor decimal(12,2))");
            sql.execute("insert into produto values (1, 149.90, 5.00, 7.50)");
        }
        var flyway = Flyway.configure().dataSource(url, "root", "")
                .baselineOnMigrate(true).baselineVersion("0").load();
        assertEquals(8, flyway.migrate().migrationsExecuted);
        flyway.validate();
        assertEquals("8", flyway.info().current().getVersion().toString());
        assertEquals(0, flyway.migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(url, "root", "");
             var sql = connection.createStatement();
             var rows = sql.executeQuery("select preco, desc_percent, desc_valor from produto where produto_id=1")) {
            org.junit.jupiter.api.Assertions.assertTrue(rows.next());
            assertEquals("149.90", rows.getBigDecimal(1).toPlainString());
            assertEquals("5.00", rows.getBigDecimal(2).toPlainString());
            assertEquals("7.50", rows.getBigDecimal(3).toPlainString());
        }
    }
}
