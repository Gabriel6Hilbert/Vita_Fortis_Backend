package VitaFortis.demo.v1.entity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
@Getter @Setter @Entity @Table(name="home_rodape")
public class HomeRodape {
 @Id private Long id = 1L;
 @Column(name="titulo", nullable=false, length=100) private String titulo = "Ajuda e políticas";
 @Column(name="central_atendimento", nullable=false, length=100) private String centralAtendimento = "Central de Atendimento";
 @Column(name="perguntas_frequentes", nullable=false, length=100) private String perguntasFrequentes = "Perguntas frequentes";
 @Column(name="todas_politicas", nullable=false, length=100) private String todasPoliticas = "Todas as políticas";
 @Column(name="privacidade", nullable=false, length=100) private String privacidade = "Privacidade";
 @Column(name="cookies", nullable=false, length=100) private String cookies = "Cookies";
 @Column(name="termos_compra", nullable=false, length=100) private String termosCompra = "Termos de compra";
 @Column(name="entrega_retirada", nullable=false, length=100) private String entregaRetirada = "Entrega e retirada";
 @Column(name="trocas_devolucoes", nullable=false, length=100) private String trocasDevolucoes = "Trocas e devoluções";
}
