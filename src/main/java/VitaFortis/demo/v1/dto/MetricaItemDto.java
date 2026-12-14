package VitaFortis.demo.v1.dto;
import java.math.BigDecimal;
public record MetricaItemDto(Long produtoId, String nome, String categoria, int quantidade, BigDecimal subtotal) {}
