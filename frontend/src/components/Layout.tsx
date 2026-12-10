import { ArrowRight, ChevronDown, Menu, MessageCircle, Search, ShoppingBag, UserRound, X } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { getSupportSettings, type SupportSettings } from '../services/support'
import { titleCase } from '../utils/format'
import { api } from '../services/api'
import { isAdmin, isCollaborator, type CategorySummary, type GoalSummary, type Product, type HomeFooter, type HomeSection, type StoreInfo } from '../types/api'
import { useAuth } from '../app/AuthContext'
import { useCart } from '../app/CartContext'

export function Layout() {
  const [menu, setMenu] = useState(false); const [megaMenu,setMegaMenu]=useState(false); const [search, setSearch] = useState(''); const [store, setStore] = useState<StoreInfo | null>(null); const [megaCategories,setMegaCategories]=useState<CategorySummary[]>([]); const [megaGoals,setMegaGoals]=useState<GoalSummary[]>([]); const [megaBest,setMegaBest]=useState<Product[]>([])
  const [institutional, setInstitutional] = useState<HomeSection | null | undefined>()
  useEffect(() => { api.homeSections().then(sections => setInstitutional(sections.find(section => section.chave === 'INSTITUCIONAL') || null)).catch(() => undefined) }, [])
  const [footerLabels, setFooterLabels] = useState<HomeFooter | null>(null)
  useEffect(() => { api.homeFooter().then(setFooterLabels).catch(() => undefined) }, [])
  const [support, setSupport] = useState<SupportSettings | null>(null)
  useEffect(() => {
    let version = 0
    const refresh = () => {
      const request = ++version
      getSupportSettings().then(settings => {
        if (request === version) setSupport(settings)
      }).catch(() => { if (request === version) setSupport(null) })
    }
    refresh()
    window.addEventListener('vita-fortis:support-updated', refresh)
    return () => { version++; window.removeEventListener('vita-fortis:support-updated', refresh) }
  }, [])
  const { user, logout } = useAuth(); const { count } = useCart(); const navigate = useNavigate(); const location = useLocation()
  useEffect(() => { api.store().then(setStore).catch(() => undefined) }, [])
  useEffect(() => {
    if (!megaMenu) return
    let current = true
    void api.categories().then(value => { if (current) setMegaCategories(value) }).catch(() => undefined)
    void api.goals().then(value => { if (current) setMegaGoals(value) }).catch(() => undefined)
    void api.products({ maisVendidos: true, tamanho: 8 }).then(value => {
      if (current) setMegaBest(value.content.slice(0, 7))
    }).catch(() => undefined)
    return () => { current = false }
  }, [megaMenu])
  useEffect(() => { if (!location.pathname.startsWith('/catalogo')) setSearch(''); setMegaMenu(false); setMenu(false) }, [location.pathname,location.search])
  const closeNavigation=()=>{setMegaMenu(false);setMenu(false)}
  const goHome = () => { setSearch(''); closeNavigation() }
  const submit = (event: React.FormEvent) => { event.preventDefault(); const term=search.trim(); navigate(term ? `/catalogo?busca=${encodeURIComponent(term)}` : '/catalogo'); setMenu(false) }
  const publicStorefront = !['/admin', '/colaborador'].includes(location.pathname)
  const commerceSurface = /^\/(catalogo|produto|marcas|objetivos|ofertas|kits|novidades|favoritos)(\/|$)/.test(location.pathname)
  return <div className={`app-shell${publicStorefront ? ' public-storefront' : ''}${commerceSurface ? ' public-commerce' : ''}`}>
    <a className="skip-link" href="#main">Pular para o conteúdo</a>
    <div className="announcement" aria-label="Informações da loja"><div className="announcement-track">{[0,1].map(group=><div className="announcement-group" key={group} aria-hidden={group === 1 ? true : undefined}>{[0,1].map(item=><span key={item} aria-hidden={item === 1 ? true : undefined}>COMPRA SEGURA <b>•</b> ATENDIMENTO PERSONALIZADO <b>•</b> ENTREGA ACOMPANHADA <b>•</b></span>)}</div>)}</div></div>
    <header className="header">
      <div className="header-main container">
        <button className="menu-toggle" onClick={() => { if (menu) setMegaMenu(false); setMenu(!menu) }} aria-label={menu ? 'Fechar menu' : 'Abrir menu'} aria-expanded={menu} aria-controls="main-navigation">{menu ? <X /> : <Menu />}</button>
        <Link to="/" className="brand" onClick={goHome} aria-label="Vita Fortis Suplementos — início"><img className="brand-official" src="/assets/imagens/logo-vita-fortis-original.jpg" alt="Vita Fortis Suplementos" width="1080" height="719" /></Link>
        {location.pathname.replace(/\/+$/, '').toLowerCase() !== '/catalogo' && <form className="search" onSubmit={submit}><input value={search} onChange={(e) => setSearch(e.target.value)} placeholder="Busque suplemento, marca ou objetivo" aria-label="Buscar produtos" /><button type="submit" aria-label="Pesquisar"><Search size={18} /></button></form>}
        <div className="header-actions">
          <Link to={user ? '/conta' : '/entrar'} className="header-action" aria-label={user ? 'Minha conta' : 'Entrar'}><UserRound /><span>{user ? user.nome.split(' ')[0] : 'Entrar'}</span></Link>
          {(!user || user.tipoUsuario !== 'ADMIN') && <Link to="/sacola" className="header-action bag" aria-label={count ? 'Sacola, ' + count + ' itens' : 'Sacola'}><ShoppingBag /><span>Sacola</span>{count > 0 && <b>{count}</b>}</Link>}
        </div>
      </div>
      <nav id="main-navigation" className={`nav ${menu ? 'open' : ''}`} aria-label="Navegação principal" onMouseLeave={()=>{if(window.matchMedia('(min-width: 761px) and (hover: hover)').matches)setMegaMenu(false)}} onKeyDown={(event)=>{if(event.key==='Escape')setMegaMenu(false)}}><div className="container">
        <NavLink to="/" end onClick={goHome}>Home</NavLink><NavLink to="/catalogo" onClick={closeNavigation}>Catálogo</NavLink><button className={`nav-mega-trigger ${megaMenu?'active':''}`} onClick={()=>setMegaMenu(value=>!value)} onMouseEnter={()=>{if(window.matchMedia('(min-width: 761px) and (hover: hover)').matches)setMegaMenu(true)}} aria-expanded={megaMenu} aria-controls="catalog-mega-menu">Todos os produtos <ChevronDown /></button><NavLink to="/ofertas" onClick={closeNavigation}>Ofertas</NavLink><NavLink to="/marcas" onClick={closeNavigation}>Marcas</NavLink><NavLink to="/kits" onClick={closeNavigation}>Kits</NavLink><NavLink to="/objetivos" onClick={closeNavigation}>Objetivos</NavLink>{user?.tipoUsuario==='CLIENTE'&&<NavLink to="/favoritos" onClick={closeNavigation}>Meus favoritos</NavLink>}{user&&user.tipoUsuario!=='ADMIN'&&<NavLink to="/pedidos" onClick={closeNavigation}>Meus pedidos</NavLink>}{isAdmin(user) && <NavLink to="/admin" onClick={closeNavigation}>Painel admin</NavLink>}{isCollaborator(user)&&<NavLink to="/admin" onClick={closeNavigation}>Painel do colaborador</NavLink>}
        <NavLink to="/central-de-atendimento" onClick={closeNavigation}>Atendimento</NavLink>
        <NavLink to="/politicas" onClick={closeNavigation}>Políticas da loja</NavLink>
        {user && <button className="nav-logout" onClick={() => { logout(); navigate('/') }}>Sair</button>}
      </div>{megaMenu&&<div className="catalog-mega" id="catalog-mega-menu"><div className="container catalog-mega-grid"><section><h2>Produtos por categoria</h2>{megaCategories.filter(item=>item.quantidadeProdutos>0).slice(0,10).map(item=><Link key={item.categoria} to={`/catalogo?categoria=${encodeURIComponent(item.categoria)}`} onClick={closeNavigation}>{titleCase(item.nome||item.categoria)}<small>{item.quantidadeProdutos}</small></Link>)}<Link className="mega-see-all" to="/catalogo" onClick={closeNavigation}>Ver todos <ArrowRight /></Link></section><section><h2>Objetivos</h2>{megaGoals.slice(0,10).map(item=><Link key={item.codigo} to={`/catalogo?objetivos=${encodeURIComponent(item.codigo)}`} onClick={closeNavigation}>{item.nome}<small>{item.quantidadeProdutos}</small></Link>)}<Link className="mega-see-all" to="/objetivos" onClick={closeNavigation}>Ver todos <ArrowRight /></Link></section><section><h2>Mais vendidos</h2>{megaBest.map(product=><Link key={product.id} to={`/produto/${product.id}`} onClick={closeNavigation}>{product.nome}</Link>)}<Link className="mega-see-all" to="/catalogo?maisVendidos=true" onClick={closeNavigation}>Ver todos <ArrowRight /></Link></section><section><h2>Linhas e funções</h2><Link to="/catalogo?objetivos=GANHO_DE_MASSA" onClick={closeNavigation}>Esporte &amp; Fitness</Link><Link to="/catalogo?busca=snack" onClick={closeNavigation}>Snacks Proteicos</Link><Link to="/catalogo?objetivos=PERFORMANCE" onClick={closeNavigation}>Alta Performance</Link><Link to="/catalogo?objetivos=SAUDE_E_BEM_ESTAR" onClick={closeNavigation}>Corpo &amp; Mente</Link><Link to="/catalogo?busca=colageno" onClick={closeNavigation}>Pele &amp; Beleza</Link><Link className="mega-see-all" to="/catalogo" onClick={closeNavigation}>Explorar catálogo <ArrowRight /></Link></section></div></div>}</nav>
    </header>
    <main id="main"><Outlet context={support} /></main>
    {publicStorefront && support?.whatsappAtivo && support.whatsapp && !['/central-de-atendimento','/sacola'].includes(location.pathname) && <a className="whatsapp-float" href={`https://wa.me/${support.whatsapp.replace(/\D/g, '')}`} target="_blank" rel="noreferrer" aria-label="Falar com a Vita Fortis pelo WhatsApp"><MessageCircle aria-hidden="true" /><span>WhatsApp</span></a>}
    <footer className="footer">{institutional !== null && <div className="footer-impact" style={institutional?.mediaUrl ? { backgroundImage: `linear-gradient(#0d080780, #0d0807a8), url('${institutional.mediaUrl}')` } : undefined}>
      <span className="footer-impact-brand">
        <img src="/assets/imagens/logo-vita-fortis-original.jpg" alt="Vita Fortis Suplementos" width="1080" height="719" loading="lazy" />
      </span>
      <p className="footer-impact-motto">{institutional?.titulo && !/provisóri|aguardando aprovação/i.test(institutional.titulo) ? institutional.titulo : <>#SOMOS TODOS<br /> FORTIS</>}</p>{institutional?.subtitulo && <p>{institutional.subtitulo}</p>}
      <Link className="button institutional-action" to="/sobre">Conheça a Vita Fortis</Link>
    </div>}<div className="container footer-grid"><div><img className="footer-logo" src="/assets/imagens/logo-vita-fortis-original.jpg" alt="Vita Fortis Suplementos" width="1080" height="719" /><p>{store?.descricao || 'Suplementos para sua evolução, com escolhas mais simples e conscientes.'}</p></div><div><h3>A marca</h3><Link to="/catalogo">Catálogo</Link><Link to="/sobre">Sobre nós</Link><Link to="/favoritos">Favoritos</Link></div><div><h3>{footerLabels?.titulo || 'Ajuda e políticas'}</h3><Link to="/central-de-atendimento">{footerLabels?.centralAtendimento || 'Central de Atendimento'}</Link><Link to="/central-de-atendimento#faq">{footerLabels?.perguntasFrequentes || 'Perguntas frequentes'}</Link><Link to="/politicas">{footerLabels?.todasPoliticas || 'Todas as políticas'}</Link><Link to="/politica-de-privacidade">{footerLabels?.privacidade || 'Privacidade'}</Link><Link to="/politica-de-cookies">{footerLabels?.cookies || 'Cookies'}</Link><Link to="/termos-de-uso-e-compra">{footerLabels?.termosCompra || 'Termos de compra'}</Link><Link to="/entrega-e-retirada">{footerLabels?.entregaRetirada || 'Entrega e retirada'}</Link><Link to="/trocas-devolucoes-e-arrependimento">{footerLabels?.trocasDevolucoes || 'Trocas e devoluções'}</Link></div><div><h3>Atendimento</h3>{support?.telefoneAtivo && support.telefone && <a href={`tel:+${support.telefone.replace(/\D/g, '')}`}>{support.telefone}</a>}{support?.emailAtivo && support.email && <a href={`mailto:${support.email}`}>{support.email}</a>}{support?.emailAtivo && store?.email && store.email !== support.email && <a href={`mailto:${store.email}`}>{store.email}</a>}<Link to="/contato">Contato e localização</Link><p>Av. Waldyr Soeiro Emrich, N°5230 - Olaria, Belo Horizonte - MG, 30660-560</p></div></div><div className="container copyright">© {new Date().getFullYear()} Vita Fortis.</div></footer>

  </div>
}
