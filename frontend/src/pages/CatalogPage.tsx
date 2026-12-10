import { Search, SlidersHorizontal, X } from 'lucide-react'
import { useEffect, useLayoutEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { ProductCard } from '../components/ProductCard'
import { Empty, ErrorState, Loading } from '../components/States'
import { api } from '../services/api'
import type { BrandSummary, CategorySummary, GoalSummary, Page, Product } from '../types/api'
import { titleCase } from '../utils/format'
const supported = new Set(['busca','marca','categoria','precoMin','precoMax','ordenacao','pagina','tamanho','objetivos','esportes','vegano','vegetariano','linhaClinica','lancamento','subcategoria','oferta','emEstoque','descontoMin','maisVendidos','kit','destaque'])

export function CatalogPage() {
  const [params,setParams] = useSearchParams(); const [page,setPage] = useState<Page<Product>|null>(null); const [categories,setCategories] = useState<CategorySummary[]>([]); const [brands,setBrands] = useState<BrandSummary[]>([]); const [goals,setGoals] = useState<GoalSummary[]>([]); const [loading,setLoading] = useState(true); const [error,setError] = useState(''); const [filtersOpen,setFiltersOpen] = useState(false)
  const key = params.toString()
  const [attempt, setAttempt] = useState(0)
  const load = () => setAttempt(value => value + 1)
  useLayoutEffect(() => {
    let current = true
    const query = new URLSearchParams(key)
    const filters = Object.fromEntries([...query].filter(([name]) => supported.has(name)))
    setLoading(true)
    setError('')
    setPage(null)
    const fetchProducts = () => api.products({ ...filters, pagina: Number(query.get('pagina') || 0), tamanho: 12 })
      .then(result => {
        if (!current) return
        if (query.has('pagina') && result.totalPages > 0 && result.number >= result.totalPages) {
          query.delete('pagina')
          setParams(query, { replace: true })
          return
        }
        setPage(result)
        setLoading(false)
      })
      .catch((error: Error) => {
        if (!current) return
        setError(error.message)
        setLoading(false)
      })
    const editing = query.has('busca') || query.has('precoMin') || query.has('precoMax')
    const timer = editing ? window.setTimeout(fetchProducts, 250) : undefined
    if (!editing) void fetchProducts()
    return () => {
      current = false
      if (timer !== undefined) window.clearTimeout(timer)
    }
  }, [key, attempt, setParams])
  useEffect(()=>{Promise.all([api.categories(),api.brands(),api.goals()]).then(([c,b,g])=>{setCategories(c);setBrands(b);setGoals(g)}).catch(()=>undefined)},[])
  const set=(name:string,value:string)=>{const next=new URLSearchParams(params);if(value)next.set(name,value);else next.delete(name);if(name!=='pagina')next.delete('pagina');setParams(next)}; const active=[...params].filter(([name])=>name!=='pagina')
  const title=params.get('marca')?`Produtos ${params.get('marca')}`:params.get('oferta')?'Ofertas Vita Fortis':params.get('kit')?'Kits Vita Fortis':params.get('objetivos')?'Produtos para o seu objetivo':params.get('categoria')?titleCase(params.get('categoria')!):'Catálogo Vita Fortis'
  return <div className="page container"><header className="page-header catalog-header"><span className="eyebrow">Catálogo único</span><h1>{title}</h1><p>Combine filtros e encontre a melhor escolha para sua rotina.</p></header>
    <div className="catalog-toolbar"><label className="catalog-search"><Search size={18}/><input value={params.get('busca')||''} onChange={e=>set('busca',e.target.value)} placeholder="Buscar produto, descrição ou marca"/></label><button className="button secondary filter-toggle" onClick={()=>setFiltersOpen(!filtersOpen)}><SlidersHorizontal size={17}/> Filtrar</button><label>Ordenar<select value={params.get('ordenacao')||''} onChange={e=>set('ordenacao',e.target.value)}><option value="">Relevância</option><option value="NOME_ASC">Nome A–Z</option><option value="PRECO_ASC">Menor preço</option><option value="PRECO_DESC">Maior preço</option></select></label></div>
    {active.length>0&&<div className="filter-chips">{active.map(([name,value])=><button key={name} onClick={()=>set(name,'')}>{titleCase(name)}: {titleCase(value)} <X size={13}/></button>)}<button className="clear" onClick={()=>setParams({})}>Limpar todos</button></div>}
    <div className="catalog-layout"><aside className={`filters ${filtersOpen?'open':''}`}><div className="filters-title"><h2>Filtros</h2><button onClick={()=>setFiltersOpen(false)} aria-label="Fechar"><X/></button></div>
      <fieldset><legend>Categoria</legend><button className={!params.get('categoria')?'active':''} onClick={()=>set('categoria','')}>Todas</button>{categories.filter(item=>item.quantidadeProdutos>0||params.get('categoria')===item.categoria).map(item=><button key={item.categoria} className={params.get('categoria')===item.categoria?'active':''} onClick={()=>set('categoria',item.categoria)}>{titleCase(item.nome||item.categoria)} <small>{item.quantidadeProdutos}</small></button>)}</fieldset>
      <fieldset><legend>Marca</legend><select value={params.get('marca')||''} onChange={e=>set('marca',e.target.value)}><option value="">Todas</option>{brands.map(item=><option key={item.nome} value={item.nome}>{item.nome} ({item.quantidadeProdutos})</option>)}</select></fieldset>
      <fieldset><legend>Objetivo</legend><select value={params.get('objetivos')||''} onChange={e=>set('objetivos',e.target.value)}><option value="">Todos</option>{goals.map(item=><option key={item.codigo} value={item.codigo}>{item.nome} ({item.quantidadeProdutos})</option>)}</select></fieldset>
      <fieldset><legend>Seleções</legend>{[['emEstoque','Disponíveis'],['oferta','Ofertas'],['lancamento','Novidades'],['kit','Kits']].map(([name,label])=><label className="check-row" key={name}><input type="checkbox" checked={params.get(name)==='true'} onChange={e=>set(name,e.target.checked?'true':'')}/> {label}</label>)}</fieldset>
      <fieldset><legend>Faixa de preço</legend><div className="range-fields"><input type="number" min="0" placeholder="Mín." value={params.get('precoMin')||''} onChange={e=>set('precoMin',e.target.value)}/><input type="number" min="0" placeholder="Máx." value={params.get('precoMax')||''} onChange={e=>set('precoMax',e.target.value)}/></div></fieldset></aside>
      <section className="catalog-results">{page&&<p className="result-count">{page.totalElements} {page.totalElements===1?'produto encontrado':'produtos encontrados'}</p>}{loading?<Loading/>:error?<ErrorState message={error} retry={load}/>:!page?.content.length?<><Empty title="Nenhum produto encontrado" text={params.has('objetivos') ? "Ainda não há produtos associados a este objetivo. Explore o catálogo completo ou escolha outra categoria." : "Remova algum filtro ou faça uma nova busca."}/><button className="button secondary" onClick={()=>setParams({})}>Explorar catálogo completo</button></>:<><div className="product-grid">{page.content.map(p=><ProductCard key={p.id} product={p}/>)}</div><div className="pagination"><button disabled={page.first} onClick={()=>set('pagina',String(page.number-1))}>Anterior</button><span>Página {page.number+1} de {page.totalPages}</span><button disabled={page.last} onClick={()=>set('pagina',String(page.number+1))}>Próxima</button></div></>}</section></div></div>
}
