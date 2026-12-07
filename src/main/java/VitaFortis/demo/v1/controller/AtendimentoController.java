package VitaFortis.demo.v1.controller;

import VitaFortis.demo.v1.dto.AtendimentoDto;
import VitaFortis.demo.v1.dto.PedidoAtendimentoDto;
import VitaFortis.demo.v1.repository.PedidoRepository;
import VitaFortis.demo.v1.service.AtendimentoService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class AtendimentoController {
    private final AtendimentoService atendimento;
    private final PedidoRepository pedidos;

    public AtendimentoController(AtendimentoService atendimento, PedidoRepository pedidos) {
        this.atendimento = atendimento;
        this.pedidos = pedidos;
    }

    @GetMapping("/atendimento")
    public AtendimentoDto canais() { return atendimento.canaisPublicos(); }

    @GetMapping("/atendimento/pedidos")
    public List<PedidoAtendimentoDto> pedidos(Authentication auth) {
        return pedidos.listarParaAtendimento(auth.getName());
    }

    @GetMapping("/admin/atendimento")
    public AtendimentoDto configuracao() { return atendimento.configuracao(); }

    @PutMapping("/admin/atendimento")
    public AtendimentoDto atualizar(@Valid @RequestBody AtendimentoDto dados) {
        return atendimento.salvar(dados);
    }
}
