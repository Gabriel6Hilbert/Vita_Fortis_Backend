import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { api } from '../services/api'
import type { Cart, CartItem } from '../types/api'
import { useAuth } from './AuthContext'

type GuestItem = CartItem & { transferUserId?: number; transferQuantity?: number }
const GUEST_CART='vita-fortis-guest-cart'
const readGuest=():GuestItem[]=>{try{return JSON.parse(sessionStorage.getItem(GUEST_CART)||'[]')}catch{return []}}
const saveGuest=(items:GuestItem[])=>{sessionStorage.setItem(GUEST_CART,JSON.stringify(items));window.dispatchEvent(new Event('vita-cart'))}
const guestCart=(items:CartItem[]):Cart=>{const subtotal=items.reduce((sum,item)=>sum+Number(item.subtotal),0);return{carrinhoId:0,usuarioId:0,carrinhoItens:items,subtotal,descontos:0,total:subtotal,versao:0,precoAlterado:false,alteracoesPreco:[]}}
type CartContextValue = { cart: Cart | null; loading: boolean; error: string; pendingGuest: GuestItem[]; retryTransfer: () => Promise<void>; correctGuest: (itemId:number,quantity:number) => Promise<void>; discardGuest: (itemId:number) => void; count: number; total: number; refresh: () => Promise<void>; add: (productId: number, quantity?: number) => Promise<void>; update: (itemId: number, quantity: number) => Promise<void>; remove: (itemId: number) => Promise<void>; clear: () => Promise<void> }
const CartContext = createContext<CartContextValue | null>(null)
export function CartProvider({ children }: { children: ReactNode }) {
  const {user}=useAuth();const [cart,setCart]=useState<Cart|null>(()=>guestCart(readGuest()));const [loading,setLoading]=useState(false);const [error,setError]=useState('');const [pendingGuest,setPendingGuest]=useState<GuestItem[]>([]);const busy=useRef(false);const transfer=useRef<Promise<void>|null>(null)
  const refresh=useCallback(async()=>{if(!user){setCart(guestCart(readGuest()));setError('');return}if(user.tipoUsuario==='ADMIN'){setCart(null);return}setLoading(true);try{setCart(await api.cart(user.id))}catch(cause){setError(cause instanceof Error?cause.message:'Não foi possível carregar sua sacola.')}finally{setLoading(false)}},[user?.id,user?.tipoUsuario])
  const retryTransfer=async()=>{
    if(!user||user.tipoUsuario==='ADMIN')return;
    if(transfer.current)return transfer.current;
    transfer.current=(async()=>{setLoading(true);let failure='';try{
      let account=await api.cart(user.id);
      for(const item of readGuest()){
        try{
          if(item.transferUserId!==user.id||item.transferQuantity===undefined){item.transferUserId=user.id;item.transferQuantity=(account.carrinhoItens.find(value=>value.produtoId===item.produtoId)?.quantidade||0)+item.quantidade;saveGuest(readGuest().map(value=>value.itemId===item.itemId?item:value))}
          account=await api.transferCart(user.id,item.produtoId,item.transferQuantity);
          saveGuest(readGuest().filter(value=>value.itemId!==item.itemId))
        }catch(cause){failure=item.produtoNome+': '+(cause instanceof Error?cause.message:'Não foi possível transferir.');break}
      }
      setCart(account);setPendingGuest(readGuest());setError(failure?'Itens preservados da sacola de visitante. '+failure+' Corrija a quantidade e tente novamente.':'')
    }catch(cause){setPendingGuest(readGuest());setError(cause instanceof Error?cause.message:'Não foi possível transferir sua sacola.')}finally{setLoading(false)}})();
    try{await transfer.current}finally{transfer.current=null}
  }
  useEffect(()=>{void(async()=>{if(user&&user.tipoUsuario!=='ADMIN'&&readGuest().length)await retryTransfer();else{setPendingGuest([]);await refresh()}})()},[user,refresh])
  const correctGuest=async(itemId:number,quantity:number)=>{const items=readGuest();const item=items.find(value=>value.itemId===itemId);if(!item)return;const product=await api.product(item.produtoId,true);if(!product.ativo||product.quantidadeEstoque<=0)throw new Error('Produto indisponível. Remova este item ou tente mais tarde.');item.quantidade=Math.min(product.quantidadeEstoque,Math.max(1,quantity));item.transferQuantity=item.quantidade;item.transferUserId=user?.id;item.subtotal=item.quantidade*Number(item.precoUnitario);saveGuest(items);setPendingGuest(items)}
  const discardGuest=(itemId:number)=>{const items=readGuest().filter(item=>item.itemId!==itemId);saveGuest(items);setPendingGuest(items);if(!items.length)setError('')}
  const run=async(action:(id:number)=>Promise<Cart>)=>{if(!user||user.tipoUsuario==='ADMIN')throw new Error('Faça login como cliente ou colaborador para comprar.');if(busy.current||transfer.current)throw new Error('Aguarde a atualização da sacola antes de tentar novamente.');busy.current=true;setLoading(true);setError('');try{setCart(await action(user.id))}catch(cause){setError(cause instanceof Error?cause.message:'Não foi possível atualizar sua sacola.');setCart(await api.cart(user.id));throw cause}finally{busy.current=false;setLoading(false)}}
  const add=async(productId:number,quantity=1)=>{if(user)return run(id=>api.addCart(id,productId,quantity));if(busy.current)throw new Error('Aguarde a atualização da sacola antes de tentar novamente.');busy.current=true;setLoading(true);try{const product=await api.product(productId,true);if(!product.ativo||product.quantidadeEstoque<=0)throw new Error('Produto indisponível.');const items=readGuest();const existing=items.find(item=>item.produtoId===productId);const desired=(existing?.quantidade||0)+quantity;quantity=Math.min(product.quantidadeEstoque,Math.max(1,desired));if(existing){existing.transferUserId=undefined;existing.transferQuantity=undefined;existing.quantidade=quantity;existing.subtotal=quantity*Number(existing.precoUnitario)}else items.push({itemId:-productId,produtoId:product.id,produtoNome:product.nome,produtoImagemUrl:product.imagemUrl,quantidade:quantity,precoUnitario:Number(product.precoFinal),subtotal:quantity*Number(product.precoFinal)});saveGuest(items);setCart(guestCart(items));setError(desired>product.quantidadeEstoque?'Quantidade limitada ao estoque disponível.':'')}finally{busy.current=false;setLoading(false)}}
  const update=async(itemId:number,quantity:number)=>{quantity=Math.max(1,quantity);if(user)return run(id=>api.updateCart(id,itemId,quantity));if(busy.current)throw new Error('Aguarde a atualização da sacola antes de tentar novamente.');busy.current=true;setLoading(true);try{const items=readGuest();const item=items.find(value=>value.itemId===itemId);if(item){const product=await api.product(item.produtoId,true);if(!product.ativo||product.quantidadeEstoque<=0)throw new Error('Produto indisponível. Remova o item da sacola.');item.transferQuantity=undefined;item.transferUserId=undefined;item.quantidade=Math.min(product.quantidadeEstoque,quantity);item.subtotal=item.quantidade*Number(item.precoUnitario);setError(quantity>product.quantidadeEstoque?'Estoque disponível: '+product.quantidadeEstoque+' unidade(s). Quantidade ajustada.':'')}saveGuest(items);setCart(guestCart(items))}finally{busy.current=false;setLoading(false)}}
  const remove=async(itemId:number)=>{if(user)return run(id=>api.removeCart(id,itemId));const items=readGuest().filter(item=>item.itemId!==itemId);saveGuest(items);setCart(guestCart(items))}
  const clear=async()=>{if(user)return run(id=>api.clearCart(id));saveGuest([]);setCart(guestCart([]))}
  const value=useMemo<CartContextValue>(()=>({cart,loading,error,pendingGuest,retryTransfer,correctGuest,discardGuest,count:cart?.carrinhoItens.reduce((sum,item)=>sum+item.quantidade,0)||0,total:Number(cart?.total??0),refresh,add,update,remove,clear}),[cart,loading,error,pendingGuest,refresh,user])
  return <CartContext.Provider value={value}>{children}</CartContext.Provider>
}
export const useCart=()=>{const context=useContext(CartContext);if(!context)throw new Error('CartProvider ausente');return context}
