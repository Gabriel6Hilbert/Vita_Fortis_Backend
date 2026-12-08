package VitaFortis.demo.v1.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.DriverManager;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(named = "VF_FLYWAY_ISOLATED_MYSQL", matches = "true")
class FlywayIsolatedMysqlTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void migraBancoDescartavelPreservandoPrecoEValidaReexecucao(boolean atendimentoExistente) throws Exception {
        String base = "jdbc:mysql://127.0.0.1:33406/";
        String schema = "vitafortis_qa_" + UUID.randomUUID().toString().replace("-", "");
        try (var connection = DriverManager.getConnection(base, "root", ""); var sql = connection.createStatement()) {
            sql.execute("create database " + schema);
        }
        String url = base + schema;
        try (var connection = DriverManager.getConnection(url, "root", ""); var sql = connection.createStatement()) {
            sql.execute("create table usuario (usuario_id bigint primary key, senha varchar(60) not null)");
            sql.execute("create table pedido (pedido_id bigint primary key)");
            sql.execute("create table produto (produto_id bigint primary key, preco decimal(12,2), desc_percent decimal(5,2), desc_valor decimal(12,2))");
            sql.execute("insert into produto values (1, 149.90, 5.00, 7.50)");
            if (atendimentoExistente) {
                sql.execute(java.nio.file.Files.readString(java.nio.file.Path.of(
                        "src/main/resources/db/migration/V8__cria_configuracao_atendimento.sql")));
                sql.execute("insert into configuracao_atendimento values (1, '', '', 'sac@example.org', 'Horário preservado', '', false, false, true)");
            }
        }
        var flyway = Flyway.configure().dataSource(url, "root", "")
                .baselineOnMigrate(true).baselineVersion("0").load();
        int esperadas = flyway.info().pending().length;
        assertEquals(esperadas, flyway.migrate().migrationsExecuted);
        flyway.validate();
        assertEquals(0, flyway.info().pending().length);
        assertEquals(0, flyway.migrate().migrationsExecuted);
        try (var connection = DriverManager.getConnection(url, "root", "");
             var sql = connection.createStatement();
             var rows = sql.executeQuery("select preco, desc_percent, desc_valor from produto where produto_id=1")) {
            org.junit.jupiter.api.Assertions.assertTrue(rows.next());
            assertEquals("149.90", rows.getBigDecimal(1).toPlainString());
            assertEquals("5.00", rows.getBigDecimal(2).toPlainString());
            assertEquals("7.50", rows.getBigDecimal(3).toPlainString());
        }
        if (atendimentoExistente) {
            try (var connection = DriverManager.getConnection(url, "root", "");
                 var sql = connection.createStatement();
                 var rows = sql.executeQuery("select email, horario from configuracao_atendimento where id=1")) {
                org.junit.jupiter.api.Assertions.assertTrue(rows.next());
                assertEquals("sac@example.org", rows.getString("email"));
                assertEquals("Horário preservado", rows.getString("horario"));
            }
        }
    }
}
