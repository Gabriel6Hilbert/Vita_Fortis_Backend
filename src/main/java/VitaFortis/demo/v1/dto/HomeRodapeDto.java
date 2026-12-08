package VitaFortis.demo.v1.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
public record HomeRodapeDto(
 @NotBlank @Size(max=100) String titulo,
 @NotBlank @Size(max=100) String centralAtendimento,
 @NotBlank @Size(max=100) String perguntasFrequentes,
 @NotBlank @Size(max=100) String todasPoliticas,
 @NotBlank @Size(max=100) String privacidade,
 @NotBlank @Size(max=100) String cookies,
 @NotBlank @Size(max=100) String termosCompra,
 @NotBlank @Size(max=100) String entregaRetirada,
 @NotBlank @Size(max=100) String trocasDevolucoes
) {}
