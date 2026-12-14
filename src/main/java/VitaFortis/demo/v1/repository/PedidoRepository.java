package VitaFortis.demo.v1.repository;

import VitaFortis.demo.v1.entity.Pedido;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.time.LocalDateTime;
import java.util.Optional;

public interface PedidoRepository extends JpaRepository<Pedido, Long>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<Pedido> {
    @Query("""
            select new VitaFortis.demo.v1.dto.PedidoAtendimentoDto(
                p.id, u.nome, p.dataPedido, p.total, p.formaPagamento, p.status, p.statusPagamento)
            from Pedido p join p.usuario u where u.email = :email and u.ativo = true
            order by p.dataPedido desc, p.id desc
            """)
    List<VitaFortis.demo.v1.dto.PedidoAtendimentoDto> listarParaAtendimento(@Param("email") String email);

    Optional<Pedido> findByChaveIdempotencia(String chaveIdempotencia);
    @Query("select local datetime")
    java.time.LocalDateTime horarioBanco();
    Optional<Pedido> findFirstByUsuarioIdAndStatusPagamentoAndPagamentoStatusProvedor(Long usuarioId,
            VitaFortis.demo.v1.enums.StatusPagamento status, String statusProvedor);
    Optional<Pedido> findFirstByUsuarioIdAndChaveIdempotenciaIsNotNullAndReferenciaPagamentoIsNullAndStatusPagamento(Long usuarioId, VitaFortis.demo.v1.enums.StatusPagamento status);
    long countByCupomUtilizadoId(Long cupomId);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"usuario", "cupomUtilizado", "cupomUtilizado.colaborador"})
    List<Pedido> findAllByUsuarioIdOrderByDataPedidoDesc(Long usuarioId);
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"usuario", "cupomUtilizado", "cupomUtilizado.colaborador"})
    List<Pedido> findAll();
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"usuario", "cupomUtilizado", "cupomUtilizado.colaborador"})
    List<Pedido> findAll(org.springframework.data.jpa.domain.Specification<Pedido> spec);

    @Query("""
            select new VitaFortis.demo.v1.dto.MetricaPedidoDto(
                p.id, p.dataPedido, p.total, p.status, p.formaRecebimento, u.id, u.nome)
            from Pedido p join p.usuario u
            where p.dataPedido between :inicio and :fim and p.statusPagamento = :situacao
            """)
    List<VitaFortis.demo.v1.dto.MetricaPedidoDto> consultarMetricas(
            @Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
            @Param("situacao") VitaFortis.demo.v1.enums.StatusPagamento situacao);

    @Query("select sum(p.total) from Pedido p where p.dataPedido between :inicio and :fim and p.statusPagamento = :situacao")
    java.math.BigDecimal somarFaturamento(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
            @Param("situacao") VitaFortis.demo.v1.enums.StatusPagamento situacao);

    @Query("""
            select new VitaFortis.demo.v1.dto.MetricaItemDto(pr.id, pr.nome, pr.categoria, i.quantidade, i.subtotal)
            from ItemCompra i join i.pedido p join i.produto pr
            where p.dataPedido between :inicio and :fim and p.statusPagamento = :situacao
            """)
    List<VitaFortis.demo.v1.dto.MetricaItemDto> consultarItensMetricas(
            @Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim,
            @Param("situacao") VitaFortis.demo.v1.enums.StatusPagamento situacao);
    List<Pedido> findByDataPedidoBetween(LocalDateTime inicio, LocalDateTime fim);
    List<Pedido> findAllByCupomUtilizadoColaboradorIdOrderByDataPedidoDesc(Long colaboradorId);
    List<Pedido> findAllByCupomUtilizadoIdOrderByDataPedidoDesc(Long cupomId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pedido p where p.id = :id")
    Optional<Pedido> bloquearParaAtualizacao(@Param("id") Long id);

    @Query("select distinct p from Pedido p " +
            "left join fetch p.cupomUtilizado c left join fetch c.colaborador " +
            "left join fetch p.items i left join fetch i.produto " +
            "where p.id = :id")
    Optional<Pedido> buscarComCupomEColaborador(@Param("id") Long id);
}
