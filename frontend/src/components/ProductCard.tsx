import { ArrowRight, Check, Heart, PackageCheck, ShoppingBag } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useEffect, useRef, useState } from 'react'
import type { Product } from '../types/api'
import { money, titleCase } from '../utils/format'
import { useAuth } from '../app/AuthContext'
import { useCart } from '../app/CartContext'
import { api } from '../services/api'
import { favoriteIds, notifyFavoritesChanged, toggleFavorite } from '../utils/commerce'

import { ProductImage } from './ProductImage'

export function ProductCard({ product, favoriteSelected, onFavoriteChange }: { product: Product; favoriteSelected?: boolean; onFavoriteChange?: (selected: boolean) => void }) {
  const { user } = useAuth(); const { add, loading:cartBusy } = useCart(); const [busy, setBusy] = useState(false); const [favorite, setFavorite] = useState(() => favoriteSelected ?? favoriteIds().includes(product.id)); const [added, setAdded] = useState(false)
  const favoriteMutation=useRef(false)
  const favoriteRevision=useRef(0)
  const [favoriteBusy,setFavoriteBusy]=useState(false)
  const [favoriteError,setFavoriteError]=useState('')
  useEffect(() => {
    let current=true
    const version=++favoriteRevision.current
    favoriteMutation.current=false;setFavoriteBusy(false)
    if(favoriteSelected!==undefined)setFavorite(favoriteSelected)
    else if(user)void api.favorites(user.id).then(items=>{if(current&&version===favoriteRevision.current)setFavorite(items.some(item=>item.id===product.id))}).catch(()=>undefined)
    else setFavorite(favoriteIds().includes(product.id))
    return()=>{current=false;favoriteRevision.current+=1}
  },[user?.id,product.id,favoriteSelected])
  const changeFavorite=async()=>{
    if(favoriteMutation.current)return
    setFavoriteError('')
    if(!user){const next=toggleFavorite(product.id);setFavorite(next);onFavoriteChange?.(next);return}
    const version=++favoriteRevision.current
    const owner=user.id
    favoriteMutation.current=true;setFavoriteBusy(true)
    const next=!favorite;setFavorite(next)
    try{
      await(next?api.addFavorite(owner,product.id):api.removeFavorite(owner,product.id))
      if(version===favoriteRevision.current)onFavoriteChange?.(next)
      notifyFavoritesChanged(owner)
    }
    catch(error){if(version===favoriteRevision.current){setFavorite(!next);setFavoriteError(error instanceof Error?error.message:'Não foi possível atualizar o favorito. Tente novamente.')}}
    finally{if(version===favoriteRevision.current){favoriteMutation.current=false;setFavoriteBusy(false)}}
  }
  const discounted = Number(product.precoFinal) < Number(product.preco)
  const discountPercent = discounted
    ? Math.max(1, Math.round(Number(product.descontoPercentual) || ((Number(product.preco) - Number(product.precoFinal)) / Number(product.preco)) * 100))
    : 0
  const kitItemCount = product.atributos?.quantidadeItens
  const kitContents = product.atributos?.conteudoKit
  const separateValue = Number(product.valorItensSeparados)
  const kitSavings = product.kit && separateValue > Number(product.precoFinal) ? separateValue - Number(product.precoFinal) : 0
  const handleAdd = async () => { setBusy(true); try { await add(product.id); setAdded(true); setTimeout(() => setAdded(false), 1800) } catch (error) { alert(error instanceof Error ? error.message : 'Não foi possível adicionar.') } finally { setBusy(false) } }
  return <article className="product-card">
    <Link to={`/produto/${product.id}`} className="product-image-wrap">
      <span className="product-badge-stack">
        {product.oferta && discounted && <span className="discount-badge">Oferta -{discountPercent}%</span>}
        {product.lancamento && <span className="new-badge">Novidade</span>}
        {product.kit && <span className="kit-badge"><PackageCheck size={13}/>{kitItemCount ? `Kit pronto · ${kitItemCount} itens` : 'Kit pronto'}</span>}
      </span>
      <button className={`favorite-button ${favorite ? 'active' : ''}`} disabled={favoriteBusy} aria-busy={favoriteBusy} onClick={e=>{e.preventDefault();void changeFavorite()}} aria-label={favorite ? `Remover ${product.nome} dos favoritos` : `Favoritar ${product.nome}`}><Heart fill={favorite ? 'currentColor' : 'none'} /></button>
      <ProductImage key={product.imagemUrl} src={product.imagemUrl} alt={product.nome} className="product-image" width="600" height="600" loading="lazy" decoding="async" />
    </Link>
    <div className="product-body">
      <span className="eyebrow">{product.marca || titleCase(product.categoria)}</span>
      <Link to={`/produto/${product.id}`}><h3>{product.nome}</h3></Link>
      {favoriteError&&<p className="favorite-feedback" role="status">{favoriteError}</p>}
      {product.kit && kitContents && <p className="kit-contents">Inclui: {kitContents}</p>}
      {kitSavings > 0 && <p className="kit-savings">Separado: <del>{money(separateValue)}</del> <strong>Economize {money(kitSavings)}</strong></p>}
      <div className="availability"><Check size={14} /> {!product.ativo ? 'Indisponível' : product.quantidadeEstoque > 0 ? 'Disponível' : 'Esgotado'}</div>
      <div className="price-row">
        <div>{discounted && <small>{money(product.preco)}</small>}<strong>{money(product.precoFinal)}</strong></div>
        <button className="icon-button filled" onClick={handleAdd} disabled={busy || cartBusy || !product.ativo || product.quantidadeEstoque <= 0} aria-label={`Adicionar ${product.nome} à sacola`}>{added ? <Check size={19} /> : <ShoppingBag size={19} />}</button>
      </div>
      <Link className="text-link" to={`/produto/${product.id}`}>Ver detalhes <ArrowRight size={15} /></Link>
    </div>
  </article>
}
