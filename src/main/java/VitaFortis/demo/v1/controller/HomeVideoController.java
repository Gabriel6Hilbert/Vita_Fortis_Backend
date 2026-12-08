package VitaFortis.demo.v1.controller;
import VitaFortis.demo.v1.service.HomeVideoService;
import org.springframework.web.bind.annotation.*;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import java.time.Duration;
@RestController @RequestMapping("/uploads/home/videos")
public class HomeVideoController {
 private final HomeVideoService service;
 public HomeVideoController(HomeVideoService service){this.service=service;}
 // ResourceHttpMessageConverter atende Range/206 para reprodução e busca no navegador.
 @GetMapping("/{nome}") public ResponseEntity<Resource> buscar(@PathVariable String nome){
  var found=service.buscar(nome);if(found.isEmpty())return ResponseEntity.notFound().build();
  var video=found.get();return ResponseEntity.ok().contentType(MediaType.parseMediaType(video.getContentType()))
   .contentLength(video.getConteudo().length).header("X-Content-Type-Options","nosniff")
   .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable()).eTag(nome)
   .body(new ByteArrayResource(video.getConteudo()));
 }
}
