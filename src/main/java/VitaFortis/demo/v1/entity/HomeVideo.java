package VitaFortis.demo.v1.entity;
import jakarta.persistence.*;
@Entity @Table(name="home_video")
public class HomeVideo {
 @Id @Column(length=41,nullable=false,updatable=false) private String nome;
 @Column(name="content_type",length=20,nullable=false,updatable=false) private String contentType;
 @Lob @Column(nullable=false,updatable=false,columnDefinition="LONGBLOB") private byte[] conteudo;
 protected HomeVideo(){}
 public HomeVideo(String nome,String contentType,byte[] conteudo){this.nome=nome;this.contentType=contentType;this.conteudo=conteudo;}
 public String getContentType(){return contentType;}
 public byte[] getConteudo(){return conteudo;}
}
