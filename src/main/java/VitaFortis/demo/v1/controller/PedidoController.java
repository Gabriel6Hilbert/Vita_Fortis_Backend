package VitaFortis.demo.v1.controller;

import VitaFortis.demo.v1.dto.*;
import VitaFortis.demo.v1.service.PedidoService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import org.springframework.security.core.Authentication;

@RestController
@RequestMapping("/api/v1/pedidos")
public class PedidoController {
    private final PedidoService pedidos;
    public PedidoController(PedidoService pedidos) { this.pedidos = pedidos; }
    @GetMapping("/configuracao-pagamento")
    public java.util.Map<String, String> configuracaoPagamento(Authentication auth) {
        if (auth == null) throw new org.springframework.security.access.AccessDeniedException("Autenticação necessária.");
        return java.util.Map.of("modo", pedidos.modoPagamento());
    }
    @GetMapping("/cartao-sandbox")
    public java.util.Map<String, String> cartaoSandbox(Authentication auth) {
        if (auth == null) throw new org.springframework.security.access.AccessDeniedException("Autenticação necessária.");
        String chave = pedidos.chavePublicaCartaoSandbox();
        return chave == null ? java.util.Map.of() : java.util.Map.of("chavePublica", chave);
    }
    @PostMapping("/revisao")
    public PedidoResponseDto revisar(@Valid @RequestBody PedidoRequestDto dto, Authentication auth) { return pedidos.revisar(dto, auth.getName()); }
    @PostMapping @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public PedidoResponseDto criar(@Valid @RequestBody PedidoRequestDto dto, Authentication auth) { return pedidos.criar(dto, auth.getName()); }
    @PostMapping("/{id}/conciliar")
    public PedidoResponseDto conciliar(@PathVariable Long id, Authentication auth) {
        return pedidos.conciliarSandbox(id, auth.getName());
    }
    @GetMapping("/usuario/{usuarioId}") public List<PedidoResponseDto> usuario(@PathVariable Long usuarioId, Authentication auth) { return pedidos.listarUsuario(usuarioId, auth.getName()); }
    @GetMapping("/{id}") public PedidoResponseDto acompanhar(@PathVariable Long id, Authentication auth) { return pedidos.acompanhar(id, auth.getName()); }
}
