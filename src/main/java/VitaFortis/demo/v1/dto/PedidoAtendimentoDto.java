package VitaFortis.demo.v1.dto;

import VitaFortis.demo.v1.enums.StatusCompra;
import VitaFortis.demo.v1.enums.StatusPagamento;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PedidoAtendimentoDto(Long id, String nomeCliente, LocalDateTime dataPedido, BigDecimal total,
                                  String formaPagamento, StatusCompra status, StatusPagamento statusPagamento) {
}
