package VitaFortis.demo.v1.dto;

import jakarta.validation.constraints.NotBlank;

public record AlteracaoSenhaDto(
        @NotBlank String senhaAtual,
        @NotBlank String novaSenha
) {
}
