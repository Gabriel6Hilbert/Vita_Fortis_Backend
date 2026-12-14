package VitaFortis.demo.v1.Filtro;

import VitaFortis.demo.v1.dto.ProdutoFiltroDto;
import VitaFortis.demo.v1.entity.Produto;
import VitaFortis.demo.v1.enums.ProdutoOrdenacao;
import jakarta.persistence.criteria.Path;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;

public final class FiltroProduto {

    private FiltroProduto() {}

    public static Specification<Produto> buildSpec(ProdutoFiltroDto f) {
        return Specification.allOf(
                publico(),
                buscaContem(f.getBusca() == null ? f.getNome() : f.getBusca()),
                marcaIgual(f.getMarca()),
                categoriaIgual(f.getCategoria()),
                precoEntre(f.getPrecoMin(), f.getPrecoMax()),
                conjuntoContem("objetivos", f.getObjetivos()), conjuntoContem("esportes", f.getEsportes()),
                booleano("vegano", f.getVegano()), booleano("vegetariano", f.getVegetariano()),
                booleano("linhaClinica", f.getLinhaClinica()), booleano("lancamento", f.getLancamento()),
                textoIgual("subcategoria", f.getSubcategoria()), oferta(f.getOferta()),
                booleano("kit", f.getKit()), booleano("destaque", f.getDestaque()),
                emEstoque(f.getEmEstoque()), descontoMin(f.getDescontoMin()), ordenarPrecoFinal(f)
                );
    }

    public static Sort buildSort(ProdutoOrdenacao ord) {
        if (ord == null) return Sort.by(Sort.Order.asc("nome").ignoreCase(), Sort.Order.asc("id"));
        switch (ord) {
            case NOME_ASC:   return Sort.by(Sort.Order.asc("nome").ignoreCase(), Sort.Order.asc("id"));
            case NOME_DESC:  return Sort.by(Sort.Order.desc("nome").ignoreCase(), Sort.Order.asc("id"));
            // A expressão de preço final é aplicada na Specification antes da paginação.
            case PRECO_ASC, PRECO_DESC: return Sort.unsorted();
            default:         return Sort.by(Sort.Order.asc("nome").ignoreCase(), Sort.Order.asc("id"));
        }
    }


    private static Specification<Produto> publico() {
        return (root, q, cb) -> cb.and(
                cb.isTrue(root.get("ativo"))
        );
    }

    public static Sort buildSort(ProdutoFiltroDto f) {
        if (Boolean.TRUE.equals(f.getMaisVendidos())) return Sort.by(Sort.Order.desc("totalVendido"), Sort.Order.asc("nome"), Sort.Order.asc("id"));
        return buildSort(f.getOrdenacao());
    }

    private static Specification<Produto> ordenarPrecoFinal(ProdutoFiltroDto filtro) {
        return (root, query, cb) -> {
            ProdutoOrdenacao ordem = filtro.getOrdenacao();
            if (Boolean.TRUE.equals(filtro.getMaisVendidos())
                    || (ordem != ProdutoOrdenacao.PRECO_ASC && ordem != ProdutoOrdenacao.PRECO_DESC)
                    || query.getResultType() == Long.class || query.getResultType() == long.class) {
                return cb.conjunction();
            }
            // Mesma precedência e arredondamento monetário de Produto.getPrecoFinal().
            var preco = root.<BigDecimal>get("preco");
            var percentual = cb.function("round", BigDecimal.class,
                    cb.quot(cb.prod(preco, root.<BigDecimal>get("descontoPercentual")), new BigDecimal("100")),
                    cb.literal(2));
            var fixo = cb.function("least", BigDecimal.class, preco,
                    cb.function("greatest", BigDecimal.class, cb.literal(BigDecimal.ZERO), root.get("descontoValor")));
            var desconto = cb.<BigDecimal>selectCase()
                    .when(cb.isNotNull(root.get("descontoPercentual")), percentual)
                    .when(cb.isNotNull(root.get("descontoValor")), fixo).otherwise(BigDecimal.ZERO);
            var finalCalculado = cb.function("greatest", BigDecimal.class, cb.literal(BigDecimal.ZERO), cb.diff(preco, desconto));
            var precoFinal = cb.<BigDecimal>selectCase().when(cb.isNull(preco), cb.nullLiteral(BigDecimal.class))
                    .otherwise(finalCalculado);
            query.orderBy(ordem == ProdutoOrdenacao.PRECO_ASC ? cb.asc(precoFinal) : cb.desc(precoFinal), cb.asc(root.get("id")));
            return cb.conjunction();
        };
    }

    private static Specification<Produto> buscaContem(String termo) {
        return (root, q, cb) -> {
            if (termo == null || termo.isBlank()) return cb.conjunction();
            String like = "%" + termo.trim().toLowerCase() + "%";
            return cb.or(
                    cb.like(cb.lower(root.get("nome")), like),
                    cb.like(cb.lower(root.get("descricao")), like),
                    cb.like(cb.lower(root.get("codigo")), like),
                    cb.like(cb.lower(root.get("marca")), like)
            );
        };
    }

    private static Specification<Produto> marcaIgual(String marca) {
        return (root, q, cb) -> (marca == null || marca.isBlank())
                ? cb.conjunction()
                : cb.equal(cb.lower(root.get("marca")), marca.trim().toLowerCase());
    }

    private static Specification<Produto> categoriaIgual(String cat) {
        return (root, q, cb) -> (cat == null || cat.isBlank())
                ? cb.conjunction()
                : cb.equal(cb.upper(root.get("categoria")), cat.trim().toUpperCase());
    }

    private static Specification<Produto> precoEntre(BigDecimal min, BigDecimal max) {
        return (root, q, cb) -> {
            if (min == null && max == null) return cb.conjunction();
            Path<BigDecimal> preco = root.get("preco");
            if (min != null && max != null) return cb.between(preco, min, max);
            return (min != null) ? cb.greaterThanOrEqualTo(preco, min)
                    : cb.lessThanOrEqualTo(preco, max);
        };
    }

    private static Specification<Produto> booleano(String campo, Boolean valor) {
        return (root, q, cb) -> valor == null ? cb.conjunction() : cb.equal(root.get(campo), valor);
    }
    private static Specification<Produto> textoIgual(String campo, String valor) {
        return (root, q, cb) -> valor == null || valor.isBlank() ? cb.conjunction()
                : cb.equal(cb.lower(root.get(campo)), valor.trim().toLowerCase());
    }
    private static Specification<Produto> conjuntoContem(String campo, java.util.Set<String> valores) {
        return (root, q, cb) -> {
            if (valores == null || valores.isEmpty()) return cb.conjunction();
            var normalizados = valores.stream().filter(java.util.Objects::nonNull).map(String::trim)
                    .filter(v -> !v.isBlank()).map(String::toUpperCase).collect(java.util.stream.Collectors.toSet());
            if (normalizados.isEmpty()) return cb.conjunction();
            var subquery = q.subquery(Integer.class);
            var produtoCorrelacionado = subquery.correlate(root);
            var associacao = produtoCorrelacionado.<Produto, String>joinSet(campo);
            subquery.select(cb.literal(1)).where(cb.upper(associacao).in(normalizados));
            return cb.exists(subquery);
        };
    }
    private static Specification<Produto> oferta(Boolean valor) {
        return (root, q, cb) -> valor == null ? cb.conjunction()
                : valor ? cb.and(cb.isTrue(root.get("oferta")), cb.or(cb.greaterThan(root.get("descontoPercentual"), BigDecimal.ZERO), cb.greaterThan(root.get("descontoValor"), BigDecimal.ZERO)))
                : cb.isFalse(root.get("oferta"));
    }
    private static Specification<Produto> emEstoque(Boolean valor) {
        return (root, q, cb) -> valor == null ? cb.conjunction()
                : (valor ? cb.greaterThan(root.get("quantidadeEstoque"), 0) : cb.equal(root.get("quantidadeEstoque"), 0));
    }
    private static Specification<Produto> descontoMin(BigDecimal valor) {
        return (root, q, cb) -> valor == null ? cb.conjunction()
                : cb.greaterThanOrEqualTo(root.get("descontoPercentual"), valor);
    }
}

