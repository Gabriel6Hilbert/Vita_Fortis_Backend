package VitaFortis.demo.v1.repository;

import VitaFortis.demo.v1.entity.ProdutoImagem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProdutoImagemRepository extends JpaRepository<ProdutoImagem, String> {
    @org.springframework.data.jpa.repository.Query("select i.nome from ProdutoImagem i")
    java.util.List<String> listarNomes();
}
