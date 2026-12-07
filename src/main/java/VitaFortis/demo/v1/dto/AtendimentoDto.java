package VitaFortis.demo.v1.dto;

import jakarta.validation.constraints.*;

public record AtendimentoDto(
        @NotNull @Pattern(regexp = "[+0-9() .-]{0,32}") String whatsapp,
        @NotNull @Pattern(regexp = "[+0-9() .-]{0,32}") String telefone,
        @NotNull @Size(max = 254) @Email String email,
        @NotNull @Size(max = 240) String horario,
        @NotNull @Size(max = 500) String mensagem,
        @NotNull Boolean whatsappAtivo,
        @NotNull Boolean telefoneAtivo,
        @NotNull Boolean emailAtivo) {
}
