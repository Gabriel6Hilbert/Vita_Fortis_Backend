package VitaFortis.demo.v1.entity;

import VitaFortis.demo.v1.dto.AtendimentoDto;
import jakarta.persistence.*;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "configuracao_atendimento")
@NoArgsConstructor
public class ConfiguracaoAtendimento {
    public static final int ID = 1;
    @Id private Integer id = ID;
    @Column(nullable = false, length = 15) private String whatsapp;
    @Column(nullable = false, length = 15) private String telefone;
    @Column(nullable = false, length = 254) private String email;
    @Column(nullable = false, length = 240) private String horario;
    @Column(nullable = false, length = 500) private String mensagem;
    @Column(nullable = false) private boolean whatsappAtivo;
    @Column(nullable = false) private boolean telefoneAtivo;
    @Column(nullable = false) private boolean emailAtivo;

    public ConfiguracaoAtendimento(AtendimentoDto dados) {
        whatsapp = dados.whatsapp();
        telefone = dados.telefone();
        email = dados.email();
        horario = dados.horario();
        mensagem = dados.mensagem();
        whatsappAtivo = dados.whatsappAtivo();
        telefoneAtivo = dados.telefoneAtivo();
        emailAtivo = dados.emailAtivo();
    }

    public AtendimentoDto dados() {
        return new AtendimentoDto(whatsapp, telefone, email, horario, mensagem, whatsappAtivo, telefoneAtivo, emailAtivo);
    }
}
