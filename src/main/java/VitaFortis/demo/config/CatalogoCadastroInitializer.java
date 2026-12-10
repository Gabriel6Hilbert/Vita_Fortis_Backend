package VitaFortis.demo.config;

import VitaFortis.demo.v1.entity.CatalogoCadastro;
import VitaFortis.demo.v1.repository.CatalogoCadastroRepository;
import VitaFortis.demo.v1.repository.ProdutoRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component @Order(100)
public class CatalogoCadastroInitializer implements CommandLineRunner {
    private final ProdutoRepository produtos;
    private final CatalogoCadastroRepository cadastros;
    public CatalogoCadastroInitializer(ProdutoRepository produtos, CatalogoCadastroRepository cadastros) {
        this.produtos = produtos; this.cadastros = cadastros;
    }
    @Override @Transactional
    public void run(String... args) {
        // Migra os valores existentes sem substituir nomes ou reativar cadastros administrativos.
        var existentes = cadastros.findAllByOrderByTipoAscNomeAsc().stream()
                .filter(c -> "CATEGORIA".equals(c.getTipo())).map(CatalogoCadastro::getCodigo)
                .collect(java.util.stream.Collectors.toSet());
        produtos.listarCategoriasCadastradas().forEach(codigo -> {
            if (!existentes.add(codigo)) return;
            var cadastro = new CatalogoCadastro();
            cadastro.setTipo("CATEGORIA"); cadastro.setCodigo(codigo); cadastro.setNome(codigo.replace('_', ' '));
            cadastros.save(cadastro);
        });
    }
}
