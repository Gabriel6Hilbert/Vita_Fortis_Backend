package VitaFortis.demo.v1.dto;

import VitaFortis.demo.v1.enums.FormaRecebimento;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class PedidoRequestDto {

    @NotNull
    private Long usuarioId;

    @NotEmpty
    @Valid
    private List<ItemCompraRequestDto> itens;

    private Long cupomId;

    @NotNull
    private FormaRecebimento formaRecebimento;

    private Long enderecoId;

    @NotBlank
    private String formaPagamento;
    @jakarta.validation.constraints.Size(max = 8192)
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private String cartaoCriptografado;

    @jakarta.validation.constraints.DecimalMin("0.00")
    private java.math.BigDecimal totalRevisado;

    private Long revisaoVersao;
}
