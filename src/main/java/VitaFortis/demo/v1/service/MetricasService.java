package VitaFortis.demo.v1.service;

import VitaFortis.demo.v1.dto.*;
import VitaFortis.demo.v1.enums.*;
import VitaFortis.demo.v1.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MetricasService {
    private final PedidoRepository pedidos;
    private final UsuarioRepository usuarios;
    private final ProdutoRepository produtos;
    @Value("${vita-fortis.estoque.limite-baixo:5}") private int limiteEstoqueBaixo=5;

    public MetricasService(PedidoRepository pedidos, UsuarioRepository usuarios, ProdutoRepository produtos) {
        this.pedidos=pedidos;this.usuarios=usuarios;this.produtos=produtos;
    }

    @Transactional(readOnly=true)
    public MetricasAdminDto obter(LocalDate inicio, LocalDate fim, String email) {
        var atual=usuarios.findByEmail(email).orElseThrow(()->new AccessDeniedException("Usuario nao autenticado"));
        if(atual.getTipo()==TipoUsuario.CLIENTE || (atual.getTipo()==TipoUsuario.COLABORADOR && !atual.isPermissaoRelatorios()))
            throw new AccessDeniedException("Sem permissao de relatorio");
        if(fim.isBefore(inicio))throw new IllegalArgumentException("fim deve ser igual ou posterior a inicio");

        var lista=pedidos.consultarMetricas(inicio.atStartOfDay(),fim.atTime(LocalTime.MAX),StatusPagamento.APROVADO);
        long dias=java.time.temporal.ChronoUnit.DAYS.between(inicio,fim)+1;
        var anterior=pedidos.somarFaturamento(inicio.minusDays(dias).atStartOfDay(),inicio.minusDays(1).atTime(LocalTime.MAX),StatusPagamento.APROVADO);
        if(anterior==null)anterior=BigDecimal.ZERO;
        var itens=pedidos.consultarItensMetricas(inicio.atStartOfDay(),fim.atTime(LocalTime.MAX),StatusPagamento.APROVADO);
        BigDecimal fat=soma(lista),comparacao=anterior.signum()==0?BigDecimal.ZERO:
                fat.subtract(anterior).multiply(BigDecimal.valueOf(100)).divide(anterior,2,RoundingMode.HALF_UP);
        long qtd=lista.size();
        return new MetricasAdminDto(fat,qtd,qtd==0?BigDecimal.ZERO:fat.divide(BigDecimal.valueOf(qtd),2,RoundingMode.HALF_UP),
                itens.stream().mapToLong(MetricaItemDto::quantidade).sum(),lista.stream().map(MetricaPedidoDto::usuarioId).distinct().count(),
                lista.stream().filter(p->p.recebimento()==FormaRecebimento.RETIRADA && p.status()!=StatusCompra.ENTREGUE).count(),
                lista.stream().filter(p->p.recebimento()==FormaRecebimento.ENTREGA).count(),comparacao,
                serie(lista,"yyyy-MM-dd"),serie(lista,"yyyy-MM"),
                itens.stream().collect(Collectors.groupingBy(MetricaItemDto::categoria,Collectors.summingLong(MetricaItemDto::quantidade))),
                lista.stream().collect(Collectors.groupingBy(p->p.status().name(),Collectors.counting())),maisVendidos(itens),
                lista.stream().sorted(Comparator.comparing(MetricaPedidoDto::data).reversed()).limit(20)
                        .map(p->new MetricasAdminDto.VendaRecenteDto(p.id(),p.data(),p.cliente(),p.total(),p.status().name())).toList(),
                limiteEstoqueBaixo,produtos.consultarEstoqueBaixo(limiteEstoqueBaixo).stream()
                        .map(p->new MetricasAdminDto.EstoqueBaixoDto(p.getId(),p.getCodigo(),p.getNome(),p.getQuantidade(),p.getAtivo())).toList());
    }

    private BigDecimal soma(List<MetricaPedidoDto> lista) {
        return lista.stream().map(MetricaPedidoDto::total).reduce(BigDecimal.ZERO,BigDecimal::add);
    }
    private List<MetricasAdminDto.PontoSerieDto> serie(List<MetricaPedidoDto> lista,String formato) {
        return lista.stream().collect(Collectors.groupingBy(p->p.data().format(DateTimeFormatter.ofPattern(formato)),TreeMap::new,Collectors.toList()))
                .entrySet().stream().map(e->new MetricasAdminDto.PontoSerieDto(e.getKey(),soma(e.getValue()),e.getValue().size())).toList();
    }
    private List<MetricasAdminDto.ProdutoVendidoDto> maisVendidos(List<MetricaItemDto> itens) {
        return itens.stream().collect(Collectors.groupingBy(MetricaItemDto::produtoId)).entrySet().stream().map(e->{
            var grupo=e.getValue();return new MetricasAdminDto.ProdutoVendidoDto(e.getKey(),grupo.get(0).nome(),
                    grupo.stream().mapToLong(MetricaItemDto::quantidade).sum(),grupo.stream().map(MetricaItemDto::subtotal).reduce(BigDecimal.ZERO,BigDecimal::add));
        }).sorted(Comparator.comparingLong(MetricasAdminDto.ProdutoVendidoDto::quantidade).reversed()).limit(10).toList();
    }
}
