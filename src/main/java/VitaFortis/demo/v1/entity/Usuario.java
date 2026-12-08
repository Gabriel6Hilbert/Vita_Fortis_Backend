package VitaFortis.demo.v1.entity;

import VitaFortis.demo.v1.enums.TipoUsuario;
import VitaFortis.demo.v1.enums.DestinoCashback;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(
        name = "USUARIO",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = "EMAIL"),
                @UniqueConstraint(columnNames = "CPF")
        }
)
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "USUARIO_ID")
    private Long id;

    @NotBlank
    @Size(max = 120)
    @Column(name = "NOME", nullable = false, length = 120)
    private String nome;

    @NotBlank
    @Email
    @Size(max = 255)
    @Column(name = "EMAIL", nullable = false, length = 255)
    private String email;

    @NotBlank
    @Size(max = 255)
    @Column(name = "SENHA", nullable = false, length = 255)
    private String senha;

    @NotBlank
    @Column(name = "CPF", nullable = false, length = 11)
    private String cpf;

    @Size(max = 20)
    @Column(name = "TELEFONE", length = 20)
    private String telefone;

    @Enumerated(EnumType.STRING)
    @Column(name = "TIPO_USUARIO", nullable = false, length = 30)
    private TipoUsuario tipo;

    @Column(name = "ATIVO", nullable = false)
    @Builder.Default
    private boolean ativo = true;

    @Column(name = "PERMISSAO_RELATORIOS", nullable = false)
    private boolean permissaoRelatorios;

    @Column(name = "SALDO_CASHBACK", nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal saldoCashback = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "DESTINO_CASHBACK", length = 20)
    private DestinoCashback destinoCashback;

    @Column(name = "ACEITA_COMUNICACOES", nullable = false)
    private boolean aceitaComunicacoes;

    /** Compatibilidade temporaria com a coluna obrigatoria do banco legado. Nao representa funcionalidade ativa. */
    @Column(name = "PONTOS_FIDELIDADE", nullable = false)
    private int legadoPontosFidelidade;

    @CreationTimestamp
    @Column(name = "CREATED_AT", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "UPDATED_AT", nullable = false)
    private LocalDateTime updatedAt;

    public Usuario(Long usuarioId) {
        this.id = usuarioId;
    }

    @PrePersist
    void prePersist() {
        if (tipo == null)  tipo = TipoUsuario.CLIENTE;
        if (!ativo) ativo = true;
    }

}
