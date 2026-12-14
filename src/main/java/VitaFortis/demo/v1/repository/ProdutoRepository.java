package VitaFortis.demo.v1.repository;

import VitaFortis.demo.v1.entity.Produto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;
import java.util.List;

public interface ProdutoRepository extends JpaRepository<Produto,Long>, JpaSpecificationExecutor<Produto> {

    interface EstoqueBaixoResumo {
        Long getId(); String getCodigo(); String getNome(); Integer getQuantidade(); boolean getAtivo();
    }
    @Query("""
            select p.id as id, p.codigo as codigo, p.nome as nome, p.quantidadeEstoque as quantidade, p.ativo as ativo
            from Produto p where p.quantidadeEstoque <= :limite order by p.quantidadeEstoque, p.id
            """)
    List<EstoqueBaixoResumo> consultarEstoqueBaixo(@org.springframework.data.repository.query.Param("limite") int limite);

    boolean existsByCodigoIgnoreCase(String codigo);
    boolean existsByCodigoIgnoreCaseAndIdNot(String codigo, Long id);
    Optional<Produto> findByCodigoIgnoreCase(String codigo);

    @Query("select upper(p.codigo) from Produto p where p.codigo is not null")
    List<String> listarCodigosNormalizados();

    @Query("select distinct p.categoria from Produto p where p.categoria is not null")
    List<String> listarCategoriasCadastradas();

    @Modifying(flushAutomatically = true)
    @Query("""
        update Produto p
           set p.quantidadeEstoque = p.quantidadeEstoque - :qtd,
               p.ativo = case when (p.quantidadeEstoque - :qtd) = 0 then false else p.ativo end,
               p.versao = p.versao + 1
         where p.id = :id
           and p.quantidadeEstoque >= :qtd
    """)
    int debitarEstoque(Long id, int qtd);


    @Modifying(flushAutomatically = true)
    @Query("""
            update Produto p
            set p.quantidadeEstoque = p.quantidadeEstoque + :qtd,
            p.ativo = true,
            p.versao = p.versao + 1
            where p.id = :id
        """)
    int creditarEstoque(Long id, int qtd);

    @Modifying(flushAutomatically = true)
    @Query("update Produto p set p.totalVendido = greatest(0, p.totalVendido + :quantidade) where p.id = :id")
    int alterarTotalVendido(Long id, long quantidade);

//    @Modifying(flushAutomatically = true, clearAutomatically = true)
//    @Query("""
//    update Produto p
//        set p.ativo = false,
//        p.versao = p.versao + 1
//    where p.id = :produtoId
//    """)
//    int inativar(Long produtoId);
//
//    @Modifying(flushAutomatically = true, clearAutomatically = true)
//    @Query("""
//    update Produto p
//        set p.ativo = true,
//            p.versao = p.versao + 1
//    where p.id = :produtoId
//        """)
//    int reativar(Long produtoId);

    Optional<Produto> findByIdAndAtivoTrue(Long id);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Produto p where p.id = :id")
    Optional<Produto> findParaAtualizacao(Long id);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Produto p where p.id = :id and p.ativo = true")
    Optional<Produto> findAtivoParaAtualizacao(Long id);

    @Query("select p.categoria, count(p) from Produto p where p.ativo = true group by p.categoria")
    List<Object[]> contarAtivosPorCategoria();

    @Query("select trim(p.marca), count(p) from Produto p where p.ativo = true and p.marca is not null and trim(p.marca) <> '' group by trim(p.marca) order by trim(p.marca)")
    List<Object[]> contarAtivosPorMarca();

    @Query("select objetivo, count(p) from Produto p join p.objetivos objetivo where p.ativo = true group by objetivo")
    List<Object[]> contarAtivosPorObjetivo();
}
