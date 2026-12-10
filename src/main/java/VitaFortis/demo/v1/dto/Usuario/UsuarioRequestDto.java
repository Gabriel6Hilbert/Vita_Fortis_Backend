package VitaFortis.demo.v1.dto.Usuario;

import VitaFortis.demo.v1.enums.TipoUsuario;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.validator.constraints.br.CPF;

@Getter @Setter
public class UsuarioRequestDto {

    @NotBlank @Size(max = 120)
    private String nome;

    @NotBlank @Email @Size(max = 255)
    private String email;

    @NotBlank
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String senha;

    @NotBlank
    @CPF(message = "CPF inválido")
    private String cpf;

    @Size(max = 20)
    @Pattern(regexp = VitaFortis.demo.v1.service.ValidacaoContato.TELEFONE, message = "Informe um telefone válido com DDD ou deixe em branco")
    private String telefone;

}
