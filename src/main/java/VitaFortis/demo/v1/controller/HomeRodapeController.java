package VitaFortis.demo.v1.controller;
import VitaFortis.demo.v1.dto.HomeRodapeDto;
import VitaFortis.demo.v1.service.HomeRodapeService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
@RestController public class HomeRodapeController {
 private final HomeRodapeService service;
 public HomeRodapeController(HomeRodapeService service){this.service=service;}
 @GetMapping("/api/v1/home/rodape") public HomeRodapeDto publico(){return service.buscar();}
 @GetMapping("/api/v1/admin/home/rodape") public HomeRodapeDto admin(){return service.buscar();}
 @PutMapping("/api/v1/admin/home/rodape") public HomeRodapeDto salvar(@Valid @RequestBody HomeRodapeDto dto){return service.salvar(dto);}
}
