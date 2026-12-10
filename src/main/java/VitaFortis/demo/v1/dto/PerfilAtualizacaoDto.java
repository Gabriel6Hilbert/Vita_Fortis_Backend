package VitaFortis.demo.v1.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PerfilAtualizacaoDto(
        @NotBlank @Size(max = 120) String nome,
        @Size(max = 20) @jakarta.validation.constraints.Pattern(regexp = VitaFortis.demo.v1.service.ValidacaoContato.TELEFONE, message = "Informe um telefone válido com DDD ou deixe em branco") String telefone,
        boolean aceitaComunicacoes
) {
}
