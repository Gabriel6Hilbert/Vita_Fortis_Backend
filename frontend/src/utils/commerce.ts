const FAVORITES = 'vita-fortis-favorites'
const RECENT = 'vita-fortis-recent'
export const FAVORITES_CHANGED='vita-favorites'
export type FavoritesChange={userId:number|null;version:number}
const favoriteVersions=new Map<number|null,number>()
export const favoritesVersion=(userId:number|null)=>favoriteVersions.get(userId)||0
export const notifyFavoritesChanged=(userId:number|null)=>{
  const version=favoritesVersion(userId)+1
  favoriteVersions.set(userId,version)
  window.dispatchEvent(new CustomEvent<FavoritesChange>(FAVORITES_CHANGED,{detail:{userId,version}}))
}
const read = (key: string): number[] => { try { return JSON.parse(localStorage.getItem(key) || '[]') } catch { return [] } }
export const favoriteIds = () => read(FAVORITES)
export const toggleFavorite = (id: number) => { const values = read(FAVORITES); const next = values.includes(id) ? values.filter((item) => item !== id) : [id, ...values]; localStorage.setItem(FAVORITES, JSON.stringify(next)); notifyFavoritesChanged(null); return next.includes(id) }
export const addRecentlyViewed = (id: number) => localStorage.setItem(RECENT, JSON.stringify([id, ...read(RECENT).filter((item) => item !== id)].slice(0, 8)))
export const recentlyViewedIds = () => read(RECENT)
