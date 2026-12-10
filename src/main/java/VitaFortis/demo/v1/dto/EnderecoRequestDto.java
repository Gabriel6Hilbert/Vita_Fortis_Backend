package VitaFortis.demo.v1.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EnderecoRequestDto(
        @Size(max = 60) String apelido,
        @NotBlank @Pattern(regexp = VitaFortis.demo.v1.service.ValidacaoContato.CEP, message = "Informe um CEP válido com oito dígitos") String cep,
        @NotBlank @Size(max = 160) String logradouro,
        @NotBlank @Size(max = 20) @Pattern(regexp = VitaFortis.demo.v1.service.ValidacaoContato.NUMERO, message = "Informe um número não negativo ou s/n") String numero,
        @Size(max = 100) String complemento,
        @NotBlank @Size(max = 100) String bairro,
        @NotBlank @Size(max = 100) String cidade,
        @NotBlank @Pattern(regexp = VitaFortis.demo.v1.service.ValidacaoContato.UF, message = "Selecione uma UF brasileira válida") String uf,
        boolean principal
) {
}
