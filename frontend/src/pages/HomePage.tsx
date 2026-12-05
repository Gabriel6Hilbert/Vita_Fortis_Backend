import { ArrowRight, ChevronLeft, ChevronRight, Leaf, Play, ShieldCheck, Sparkles } from 'lucide-react'
import { Fragment, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { ProductCard } from '../components/ProductCard'
import { ErrorState, Loading } from '../components/States'
import { campaigns, goals } from '../data/demo'
import { defaultHomeSections, homeContent } from '../data/homeContent'
import { api } from '../services/api'
import type { HomeGoal, HomeSection, Product } from '../types/api'

const goalImages = ['/assets/imagens/objetivos-vita/emagrecer.png','/assets/imagens/objetivos-vita/ganhar-massa.png','/assets/imagens/objetivos-vita/performance.png','/assets/imagens/objetivos-vita/bem-estar.png']
const defaultGoals:HomeGoal[]=goals.map(([chave,titulo],index)=>({chave:chave as HomeGoal['chave'],titulo,imagemUrl:goalImages[index],textoAlternativo:`Imagem do objetivo ${titulo}`,ordem:(index+1)*10,ativo:true}))
const functionLines = [
  ['Esporte & Fitness','/catalogo?objetivos=GANHO_DE_MASSA','/assets/imagens/musculacao.webp','Treino de musculação'],
  ['Snacks Proteicos','/catalogo?busca=snack','/assets/imagens/corrida.jpg','Prática de corrida'],
  ['Alta Performance','/catalogo?objetivos=PERFORMANCE','/assets/imagens/hero-performance-mobile.webp','Treino de alta performance'],
  ['Corpo & Mente','/catalogo?objetivos=SAUDE_E_BEM_ESTAR','/assets/imagens/pilates.jpg','Exercício de Pilates'],
  ['Pele & Beleza','/catalogo?busca=colageno','/assets/imagens/banner-foto-1.jpg','Foto de produto da campanha Vita Fortis'],
]
const sectionBackground: Record<HomeSection['chave'], string | undefined> = {
  HERO: undefined,
  OBJETIVOS: 'yellow',
  OFERTAS: 'black',
  MAIS_VENDIDOS: 'black',
  DESTAQUES: 'black',
  VIDEO: 'black',
  LINHAS: 'black',
  ATALHOS: 'yellow',
  INSTITUCIONAL: undefined,
}

const byKey=(sections:HomeSection[],key:HomeSection['chave'])=>sections.find(section=>section.chave===key)
async function sectionProducts(section: HomeSection | undefined, dynamicFilters: Record<string, string | number | boolean>) {
  if (!section?.ativa) return []
  const limit = Math.max(1, Math.min(20, section.limite))
  if (section.modo === 'MANUAL') {
    const selected = await Promise.all(section.produtoIds.slice(0, limit).map(id => api.product(String(id)).catch(() => null)))
    return selected.filter((product): product is Product => Boolean(product?.ativo))
  }
  return (await api.products({ ...dynamicFilters, tamanho: limit })).content
}

export function HomePage(){
  const[sections,setSections]=useState<HomeSection[]>(defaultHomeSections);const[homeGoals,setHomeGoals]=useState<HomeGoal[]>(defaultGoals);const[offerProducts,setOfferProducts]=useState<Product[]>([]);const[featuredProducts,setFeaturedProducts]=useState<Product[]>([]);const[bestSellers,setBestSellers]=useState<Product[]>([]);const[error,setError]=useState('');const[loading,setLoading]=useState(true);const[slide,setSlide]=useState(0);const[paused,setPaused]=useState(false);const[sellerPaused,setSellerPaused]=useState(false)
  const touchStart=useRef<number|null>(null);const bestSellerTrack=useRef<HTMLDivElement|null>(null)
  const moveBestSellers=(direction:number)=>{const track=bestSellerTrack.current;const first=track?.firstElementChild as HTMLElement|null;if(!track||!first)return;const gap=Number.parseFloat(getComputedStyle(track).columnGap)||18;const step=first.offsetWidth+gap;const max=track.scrollWidth-track.clientWidth;const next=direction>0?(track.scrollLeft+step>=max-2?0:track.scrollLeft+step):(track.scrollLeft<=2?max:track.scrollLeft-step);track.scrollTo({left:next,behavior:'smooth'})}
  const load=async()=>{setLoading(true);setError('');const[configured,configuredGoals]=await Promise.all([api.homeSections().catch(()=>defaultHomeSections),api.homeGoals().catch(()=>defaultGoals)]);const nextSections=configured.length?configured:defaultHomeSections;setSections(nextSections);setHomeGoals(configuredGoals.length?configuredGoals:defaultGoals);try{const[offers,featured,sellers]=await Promise.all([sectionProducts(byKey(nextSections,'OFERTAS'),{oferta:true,ordenacao:'PRECO_ASC'}),sectionProducts(byKey(nextSections,'DESTAQUES'),{destaque:true}),sectionProducts(byKey(nextSections,'MAIS_VENDIDOS'),{maisVendidos:true})]);setOfferProducts(offers);setFeaturedProducts(featured);setBestSellers(sellers)}catch(cause){setError(cause instanceof Error?cause.message:'Não foi possível carregar as vitrines da Home.')}finally{setLoading(false)}}
  useEffect(()=>{void load()},[]);useEffect(()=>{if(paused)return;const timer=setInterval(()=>setSlide(value=>(value+1)%campaigns.length),6500);return()=>clearInterval(timer)},[paused]);useEffect(()=>{if(sellerPaused||bestSellers.length<2||window.matchMedia('(prefers-reduced-motion: reduce)').matches)return;const timer=setInterval(()=>moveBestSellers(1),3800);return()=>clearInterval(timer)},[sellerPaused,bestSellers.length])
  const moveSlide=(direction:number)=>setSlide(current=>(current+direction+campaigns.length)%campaigns.length)
  const finishSwipe=(clientX:number)=>{if(touchStart.current===null)return;const distance=clientX-touchStart.current;if(Math.abs(distance)>45)moveSlide(distance<0?1:-1);touchStart.current=null}
  const campaign=campaigns[slide]
  const renderSection=(section:HomeSection)=>{switch(section.chave){
    case'HERO':{const custom=Boolean(section.titulo||section.subtitulo||section.mediaUrl);return <section key={section.chave} className="hero hero-carousel" onPointerEnter={()=>setPaused(true)} onPointerLeave={()=>setPaused(false)} onFocus={()=>setPaused(true)} onBlur={()=>setPaused(false)} onTouchStart={event=>{touchStart.current=event.touches[0].clientX}} onTouchEnd={event=>finishSwipe(event.changedTouches[0].clientX)} aria-roledescription={custom?undefined:'carrossel'} aria-label="Campanhas Vita Fortis"><div className="hero-backdrop" style={{backgroundImage:`linear-gradient(105deg,rgba(17,17,15,.97) 18%,rgba(17,17,15,.88) 49%,rgba(17,17,15,.33) 100%),url('${section.mediaUrl||campaign.image}')`}}/><div className="container hero-content"><span className="hero-kicker"><Sparkles size={16}/>{campaign.eyebrow}</span><h1>{section.titulo||campaign.title}</h1><p>{section.subtitulo||campaign.text}</p><Link className="button primary" to={campaign.to}>Conhecer seleção <ArrowRight size={18}/></Link></div>{!custom&&<><button className="hero-arrow left" onClick={()=>moveSlide(-1)} aria-label="Banner anterior"><ChevronLeft/></button><button className="hero-arrow right" onClick={()=>moveSlide(1)} aria-label="Próximo banner"><ChevronRight/></button><div className="hero-dots">{campaigns.map((item,index)=><button key={item.title} className={index===slide?'active':''} onClick={()=>setSlide(index)} aria-label={`Exibir banner ${index+1}`} aria-current={index===slide?'true':undefined}/>)}</div></>}</section>}
    case'OBJETIVOS':return <section key={section.chave} className="section container intent-section"><div className="section-heading"><div><span className="eyebrow">Comece por você</span><h2>{section.titulo||'EU QUERO...'}</h2><p>{section.subtitulo||'Escolha seu objetivo e encontre produtos relacionados.'}</p></div></div><div className="goal-grid">{homeGoals.filter(goal=>goal.ativo).sort((a,b)=>a.ordem-b.ordem).slice(0,section.limite).map((goal,index)=><Link className="goal-card" key={goal.chave} to={`/catalogo?objetivos=${goal.chave}`}><img src={goal.imagemUrl||defaultGoals.find(item=>item.chave===goal.chave)?.imagemUrl} onError={event=>{event.currentTarget.src=defaultGoals.find(item=>item.chave===goal.chave)?.imagemUrl||'/assets/imagens/banner-foto-1.jpg'}} alt={goal.textoAlternativo} width="900" height="675" loading="lazy" decoding="async"/><span className="goal-card-shade" aria-hidden="true"/><span className="goal-card-content"><small>0{index+1}</small><strong>{goal.titulo}</strong><span>Ver produtos <ArrowRight/></span></span></Link>)}</div></section>
    case'OFERTAS':return <section key={section.chave} className="section container home-product-section home-offers"><div className="section-heading"><div><span className="eyebrow">Condições especiais</span><h2>{section.titulo||'Ofertas para aproveitar agora'}</h2>{section.subtitulo&&<p>{section.subtitulo}</p>}</div><Link className="text-link" to="/catalogo?oferta=true&ordenacao=PRECO_ASC">Ver todas as ofertas <ArrowRight size={16}/></Link></div>{loading?<Loading label="Buscando produtos…"/>:error?<ErrorState message={error} retry={load}/>:!offerProducts.length?<p className="empty-inline">Nenhuma oferta disponível no momento.</p>:<div className="product-grid">{offerProducts.map(product=><ProductCard key={product.id} product={product}/>)}</div>}</section>
    case'MAIS_VENDIDOS':return <section key={section.chave} className="section best-sellers-section"><div className="container"><div className="section-heading"><div><span className="eyebrow">Favoritos dos clientes</span><h2>{section.titulo||'Mais vendidos'}</h2><p>{section.subtitulo||'Os produtos mais escolhidos na Vita Fortis.'}</p></div><Link className="text-link" to="/catalogo?maisVendidos=true">Ver todos <ArrowRight size={16}/></Link></div>{loading?<Loading label="Buscando os mais vendidos…"/>:error?<ErrorState message={error} retry={load}/>:<div className="best-sellers-carousel" onPointerEnter={()=>setSellerPaused(true)} onPointerLeave={()=>setSellerPaused(false)} onFocus={()=>setSellerPaused(true)} onBlur={()=>setSellerPaused(false)}><button className="best-sellers-arrow previous" onClick={()=>moveBestSellers(-1)} aria-label="Ver produtos anteriores"><ChevronLeft/></button><div className="best-sellers-track" ref={bestSellerTrack}>{bestSellers.map((product,index)=><div className="best-seller-item" key={product.id}><span className="best-seller-rank">{String(index+1).padStart(2,'0')}</span><ProductCard product={product}/></div>)}</div><button className="best-sellers-arrow next" onClick={()=>moveBestSellers(1)} aria-label="Ver próximos produtos"><ChevronRight/></button></div>}</div></section>
    case'DESTAQUES':return <section key={section.chave} className="section container home-product-section"><div className="section-heading"><div><span className="eyebrow">Seleção Vita Fortis</span><h2>{section.titulo||'Produtos em destaque'}</h2>{section.subtitulo&&<p>{section.subtitulo}</p>}</div></div>{loading?<Loading label="Buscando destaques…"/>:featuredProducts.length?<div className="product-grid">{featuredProducts.map(product=><ProductCard key={product.id} product={product}/>)}</div>:!error&&<p className="empty-inline">Nenhum produto em destaque no momento.</p>}</section>
    case'VIDEO':{const source=section.texto?.startsWith('/')?section.texto:homeContent.video.source;const placeholder=source?'Vídeo Vita Fortis':section.texto||homeContent.video.placeholderLabel;return <section key={section.chave} className="home-video-section" aria-labelledby="home-video-title"><div className="container home-video-layout"><div className="home-video-copy"><span className="eyebrow light">{homeContent.video.eyebrow}</span><h2 id="home-video-title">{section.titulo||homeContent.video.title}</h2><p>{section.subtitulo||homeContent.video.description}</p></div><div className="home-video-frame"><video muted playsInline preload="metadata" poster={section.mediaUrl||homeContent.video.poster} controls={Boolean(source)} aria-label={placeholder}>{source&&<source src={source} type="video/mp4"/>}Seu navegador não oferece suporte a vídeo.</video>{!source&&<div className="home-video-placeholder" role="status"><span className="home-video-play" aria-hidden="true"><Play fill="currentColor"/></span><strong>{placeholder}</strong></div>}</div></div></section>}
    case'LINHAS':return <section key={section.chave} className="function-section"><div className="container"><div className="function-heading"><span className="eyebrow light">A suplementação ideal para o seu dia a dia:</span><h2>{section.titulo||'Uma Linha, Uma Função'}</h2></div><div className="function-grid">{functionLines.slice(0,section.limite).map(([label,to,image,alt])=><Link key={label} to={to} className="function-card"><img src={image} onError={event=>{event.currentTarget.src='/assets/imagens/banner-foto-1.jpg'}} alt={alt} width="520" height="720" loading="lazy" decoding="async"/><span><strong>{label}</strong><i aria-hidden="true"><ArrowRight/></i></span></Link>)}</div></div></section>
    case'ATALHOS':return <section key={section.chave} className="section container home-shortcuts-section"><div className="shortcut-grid"><Link to="/novidades"><Sparkles/><strong>Novidades</strong><span>Conheça os lançamentos</span></Link><Link to="/kits"><Leaf/><strong>Kits</strong><span>Combinações para sua rotina</span></Link><Link to="/ofertas"><ArrowRight/><strong>Ofertas</strong><span>Condições especiais</span></Link><Link to="/marcas"><ShieldCheck/><strong>Marcas</strong><span>Encontre suas preferidas</span></Link></div></section>
    case'INSTITUCIONAL':return <section key={section.chave} className="home-institutional" aria-labelledby="home-institutional-title"><img src={section.mediaUrl||homeContent.institutional.image} onError={event=>{event.currentTarget.src=homeContent.institutional.image}} alt="" width="1920" height="800" loading="lazy" decoding="async"/><span className="home-institutional-shade" aria-hidden="true"/><div className="container home-institutional-content"><span className="eyebrow light">{homeContent.institutional.eyebrow}</span><h2 id="home-institutional-title">{section.titulo||homeContent.institutional.statement}</h2>{section.subtitulo&&<p>{section.subtitulo}</p>}<Link className="button institutional-action" to={homeContent.institutional.linkTo}>Conheça a Vita Fortis</Link></div></section>
  }}
  const visibleSections = sections.filter(section => section.ativa).sort((a, b) => a.ordem - b.ordem)
  return <>{visibleSections.map((section, index) => {
    const previous = visibleSections[index - 1]
    const from = previous && sectionBackground[previous.chave]
    const to = sectionBackground[section.chave]
    return <Fragment key={section.chave}>
      {from && to && from !== to && <div className="home-background-transition" data-from={from} data-to={to} aria-hidden="true" />}
      {['OFERTAS', 'MAIS_VENDIDOS', 'DESTAQUES', 'VIDEO'].includes(section.chave)
        ? <div className="home-gold-stage" data-section={section.chave}>{renderSection(section)}</div>
        : renderSection(section)}
    </Fragment>
  })}</>
}
