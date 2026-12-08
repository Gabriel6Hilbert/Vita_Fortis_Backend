package VitaFortis.demo.v1.controller;

import VitaFortis.demo.v1.repository.HomeVideoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.Arrays;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:home_media;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1","vita-fortis.home.video-max-bytes=2097152"})
@AutoConfigureMockMvc @Transactional
class HomeEditorIntegrationTest {
 @Autowired MockMvc mvc;
 @Autowired ObjectMapper mapper;
 @Autowired EntityManager persistence;
 @Autowired HomeVideoRepository videos;
 private final String upload="/api/v1/admin/home/secoes/videos";

 @Test void reordenarEEditarMesmaSecaoPreservaPosicaoConteudoEAtivacao()throws Exception{
  var original=mvc.perform(get("/api/v1/admin/home/secoes").with(user("admin").roles("ADMIN"))).andExpect(status().isOk()).andReturn();
  var sections=mapper.readTree(original.getResponse().getContentAsByteArray());
  var order=mapper.createObjectNode();var items=order.putArray("secoes");
  com.fasterxml.jackson.databind.node.ObjectNode video=null;
  for(var section:sections){String key=section.get("chave").asText();items.addObject().put("chave",key).put("posicao",key.equals("VIDEO")?1:section.get("ordem").asInt()+10);if(key.equals("VIDEO"))video=(com.fasterxml.jackson.databind.node.ObjectNode)section;}
  mvc.perform(put("/api/v1/admin/home/secoes/ordem").with(user("admin").roles("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(order))).andExpect(status().isOk());
  video.put("titulo","Vídeo revisado").put("videoUrl","https://media.example.org/treino.mp4").put("texto","Aviso separado").put("ativa",true);
  mvc.perform(put("/api/v1/admin/home/secoes/VIDEO").with(user("admin").roles("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(video))).andExpect(status().isOk()).andExpect(jsonPath("$.ordem").value(1));
  persistence.flush();persistence.clear();
  var publicas=mvc.perform(get("/api/v1/home/secoes")).andExpect(status().isOk()).andReturn();
  var first=mapper.readTree(publicas.getResponse().getContentAsByteArray()).get(0);
  assertThat(first.get("chave").asText()).isEqualTo("VIDEO");
  assertThat(first.get("titulo").asText()).isEqualTo("Vídeo revisado");
  assertThat(first.get("videoUrl").asText()).isEqualTo("https://media.example.org/treino.mp4");
  assertThat(first.get("texto").asText()).isEqualTo("Aviso separado");
 }

 @Test void videoPersistidoPermiteLeituraAnonimaEIntervalo()throws Exception{
  byte[] bytes=new byte[1024];bytes[3]=24;System.arraycopy("ftypisom".getBytes(java.nio.charset.StandardCharsets.US_ASCII),0,bytes,4,8);
  var response=mvc.perform(multipart(upload).file(new MockMultipartFile("video","clipe.mp4","video/mp4",bytes)).with(csrf()).with(user("admin").roles("ADMIN")))
   .andExpect(status().isOk()).andReturn();
  String url=mapper.readTree(response.getResponse().getContentAsString()).get("url").asText();
  persistence.flush();persistence.clear();
  assertThat(videos.findById(url.substring(url.lastIndexOf('/')+1)).orElseThrow().getConteudo()).containsExactly(bytes);
  persistence.clear();
  mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().contentType("video/mp4")).andExpect(content().bytes(bytes));
  mvc.perform(get(url).header("Range","bytes=0-15")).andExpect(status().isPartialContent()).andExpect(header().string("Content-Range","bytes 0-15/1024")).andExpect(content().bytes(Arrays.copyOf(bytes,16)));
 }
 @Test void limiteConfiguradoEVideosDisfarcadosSaoRejeitados()throws Exception{
  long before=videos.count();
  mvc.perform(get(upload+"/config").with(user("admin").roles("ADMIN"))).andExpect(jsonPath("$.maxBytes").value(2097152));
  for(var file:new MockMultipartFile[]{new MockMultipartFile("video","x.mp4","video/mp4",new byte[2097153]),new MockMultipartFile("video","x.mp4","video/mp4","<script/>".getBytes()),new MockMultipartFile("video","x.svg","image/svg+xml","<svg/>".getBytes()),new MockMultipartFile("video","x.mp4","video/webm",new byte[]{0x1a,0x45,(byte)0xdf,(byte)0xa3})}){
   mvc.perform(multipart(upload).file(file).with(csrf()).with(user("admin").roles("ADMIN"))).andExpect(status().isBadRequest());
  }
  assertThat(videos.count()).isEqualTo(before);
 }
 @Test void videoExigeAdministradorECsrf()throws Exception{
  var file=new MockMultipartFile("video","clipe.mp4","video/mp4",new byte[12]);
  mvc.perform(multipart(upload).file(file).with(csrf())).andExpect(status().isForbidden());
  mvc.perform(multipart(upload).file(file).with(csrf()).with(user("cliente").roles("CLIENTE"))).andExpect(status().isForbidden());
  mvc.perform(multipart(upload).file(file).with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
 }
 @Test void rotulosPersistemParaVisitanteSemAlterarLinksLegais()throws Exception{
  var original=mvc.perform(get("/api/v1/home/rodape")).andExpect(status().isOk()).andReturn();
  var labels=mapper.readTree(original.getResponse().getContentAsString());((com.fasterxml.jackson.databind.node.ObjectNode)labels).put("titulo","Precisa de ajuda?").put("privacidade","Nossa privacidade");
  mvc.perform(put("/api/v1/admin/home/rodape").with(user("admin").roles("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(labels))).andExpect(status().isOk());
  persistence.flush();persistence.clear();
  mvc.perform(get("/api/v1/home/rodape")).andExpect(status().isOk()).andExpect(jsonPath("$.titulo").value("Precisa de ajuda?")).andExpect(jsonPath("$.privacidade").value("Nossa privacidade"));
 }
 @Test void rotulosExigemAdministradorValidacaoECsrf()throws Exception{
  mvc.perform(get("/api/v1/admin/home/rodape")).andExpect(status().isForbidden());
  mvc.perform(put("/api/v1/admin/home/rodape").with(user("cliente").roles("CLIENTE")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
  mvc.perform(put("/api/v1/admin/home/rodape").with(user("admin").roles("ADMIN")).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
  mvc.perform(put("/api/v1/admin/home/rodape").with(user("admin").roles("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnprocessableEntity());
 }
}
