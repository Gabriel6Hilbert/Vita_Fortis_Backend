package VitaFortis.demo.v1.service;
import VitaFortis.demo.v1.dto.HomeRodapeDto;
import VitaFortis.demo.v1.entity.HomeRodape;
import VitaFortis.demo.v1.repository.HomeRodapeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service public class HomeRodapeService {
 private final HomeRodapeRepository repository;
 public HomeRodapeService(HomeRodapeRepository repository) { this.repository=repository; }
 @Transactional(readOnly=true) public HomeRodapeDto buscar(){return dto(repository.findById(1L).orElseGet(HomeRodape::new));}
 @Transactional public HomeRodapeDto salvar(HomeRodapeDto entrada){
 HomeRodape e=repository.findById(1L).orElseGet(HomeRodape::new);
 e.setTitulo(entrada.titulo().trim());
 e.setCentralAtendimento(entrada.centralAtendimento().trim());
 e.setPerguntasFrequentes(entrada.perguntasFrequentes().trim());
 e.setTodasPoliticas(entrada.todasPoliticas().trim());
 e.setPrivacidade(entrada.privacidade().trim());
 e.setCookies(entrada.cookies().trim());
 e.setTermosCompra(entrada.termosCompra().trim());
 e.setEntregaRetirada(entrada.entregaRetirada().trim());
 e.setTrocasDevolucoes(entrada.trocasDevolucoes().trim());
 return dto(repository.save(e));
 }
 private HomeRodapeDto dto(HomeRodape e){return new HomeRodapeDto(e.getTitulo(),e.getCentralAtendimento(),e.getPerguntasFrequentes(),e.getTodasPoliticas(),e.getPrivacidade(),e.getCookies(),e.getTermosCompra(),e.getEntregaRetirada(),e.getTrocasDevolucoes());}
}
