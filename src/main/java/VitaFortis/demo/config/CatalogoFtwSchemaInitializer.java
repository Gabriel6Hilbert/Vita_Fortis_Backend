package VitaFortis.demo.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
@Order(0)
@ConditionalOnProperty(name = "vita-fortis.catalogo-ftw.importar", havingValue = "true")
public class CatalogoFtwSchemaInitializer implements CommandLineRunner {
    private final JdbcTemplate jdbc;
    private final DataSource dataSource;

    public CatalogoFtwSchemaInitializer(JdbcTemplate jdbc, DataSource dataSource) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
    }

    @Override
    public void run(String... args) throws Exception {
        try (var connection = dataSource.getConnection()) {
            String banco = connection.getMetaData().getDatabaseProductName();
            if (banco != null && banco.toLowerCase().contains("mysql")) {
                try (var coluna = connection.getMetaData().getColumns(connection.getCatalog(), null, "produto", "preco")) {
                    if (coluna.next() && coluna.getInt("NULLABLE") == java.sql.DatabaseMetaData.columnNullable
                            && (coluna.getInt("DATA_TYPE") == java.sql.Types.DECIMAL || coluna.getInt("DATA_TYPE") == java.sql.Types.NUMERIC)
                            && coluna.getInt("COLUMN_SIZE") == 12 && coluna.getInt("DECIMAL_DIGITS") == 2) return;
                }
                // O MySQL no Linux diferencia maiusculas de minusculas nos nomes
                // das tabelas. O Hibernate cria estes identificadores em lowercase.
                jdbc.execute("ALTER TABLE produto MODIFY COLUMN preco DECIMAL(12,2) NULL");
            }
        }
    }
}
