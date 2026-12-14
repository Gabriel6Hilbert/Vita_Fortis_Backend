package VitaFortis.demo.v1.dto;

import VitaFortis.demo.v1.enums.FormaRecebimento;
import VitaFortis.demo.v1.enums.StatusCompra;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Campos do pedido usados no painel, sem carregar entidades e coleções. */
public record MetricaPedidoDto(Long id, LocalDateTime data, BigDecimal total, StatusCompra status,
                               FormaRecebimento recebimento, Long usuarioId, String cliente) {}
