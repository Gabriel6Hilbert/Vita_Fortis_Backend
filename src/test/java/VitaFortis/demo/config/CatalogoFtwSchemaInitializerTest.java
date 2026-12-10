package VitaFortis.demo.config;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.sql.*;
import static org.mockito.Mockito.*;

class CatalogoFtwSchemaInitializerTest {
    @Test void schemaMysqlJaCompativelNaoExecutaAlterTable() throws Exception { verificar(true, false); }
    @Test void schemaMysqlAntigoMantemAConversaoExistente() throws Exception { verificar(false, true); }

    private void verificar(boolean nullable, boolean altera) throws Exception {
        DataSource dataSource = mock(DataSource.class); Connection connection = mock(Connection.class);
        DatabaseMetaData metadata = mock(DatabaseMetaData.class); ResultSet coluna = mock(ResultSet.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(dataSource.getConnection()).thenReturn(connection); when(connection.getMetaData()).thenReturn(metadata);
        when(metadata.getDatabaseProductName()).thenReturn("MySQL");
        when(metadata.getColumns(null, null, "produto", "preco")).thenReturn(coluna);
        when(coluna.next()).thenReturn(true); when(coluna.getInt("NULLABLE")).thenReturn(nullable ? DatabaseMetaData.columnNullable : DatabaseMetaData.columnNoNulls);
        if (nullable) {
            when(coluna.getInt("DATA_TYPE")).thenReturn(Types.DECIMAL); when(coluna.getInt("COLUMN_SIZE")).thenReturn(12);
            when(coluna.getInt("DECIMAL_DIGITS")).thenReturn(2);
        }
        new CatalogoFtwSchemaInitializer(jdbc, dataSource).run();
        if (altera) verify(jdbc).execute("ALTER TABLE produto MODIFY COLUMN preco DECIMAL(12,2) NULL");
        else verifyNoInteractions(jdbc);
    }
}
