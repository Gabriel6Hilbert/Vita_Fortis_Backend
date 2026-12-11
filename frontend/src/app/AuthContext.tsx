import { createContext, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { api, ApiError, getSession, setSession } from '../services/api'
import type { User } from '../types/api'

type AuthContextValue = { user: User | null; login: (email: string, password: string) => Promise<User>; updateUser:(user:User)=>void; logout: () => void }
const AuthContext = createContext<AuthContextValue | null>(null)
const LOGOUT_UNCONFIRMED='vita-fortis-logout-unconfirmed'

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(() => sessionStorage.getItem(LOGOUT_UNCONFIRMED)?null:getSession()?.user || null)
  const version = useRef(0)
  const pendingLogout=useRef<Promise<void>|null>(null)
  useEffect(() => {
    if(sessionStorage.getItem(LOGOUT_UNCONFIRMED)){setSession(null);return}
    if (!getSession()) return
    let active = true
    const requestVersion = version.current
    api.me().then((current) => {
      if (!active || requestVersion !== version.current) return
      setSession({ user: current })
      setUser(current)
    }).catch((error: unknown) => {
      if (active && requestVersion === version.current && error instanceof ApiError && [401, 403].includes(error.status)) {
        setSession(null)
        setUser(null)
      }
    })
    return () => { active = false }
  }, [])
  const confirmLogout=()=>{
    if(pendingLogout.current)return pendingLogout.current
    sessionStorage.setItem(LOGOUT_UNCONFIRMED,'1')
    const pending:Promise<void>=api.logout().then(()=>{sessionStorage.removeItem(LOGOUT_UNCONFIRMED)}).catch(()=>{
      throw new Error('Não foi possível confirmar a saída da sessão anterior. Tente entrar novamente para confirmar a saída antes de acessar outra conta.')
    }).finally(()=>{if(pendingLogout.current===pending)pendingLogout.current=null})
    pendingLogout.current=pending
    return pending
  }
  const login = async (email: string, password: string) => {
    const requestVersion=++version.current
    const exiting=pendingLogout.current||(sessionStorage.getItem(LOGOUT_UNCONFIRMED)?confirmLogout():null)
    if(exiting)await exiting
    if(requestVersion!==version.current)throw new Error('A sessão foi alterada. Tente entrar novamente.')
    const result=await api.login(email,password)
    if(requestVersion!==version.current)throw new Error('A sessão foi alterada. Tente entrar novamente.')
    setSession({user:result});setUser(result)
    return result
  }
  const logout = () => { version.current++; setSession(null); setUser(null); void confirmLogout().catch(()=>undefined) }
  const updateUser=(next:User)=>{const session=getSession();if(session)setSession({...session,user:next});setUser(next)}
  return <AuthContext.Provider value={useMemo(() => ({ user, login, updateUser, logout }), [user])}>{children}</AuthContext.Provider>
}

export const useAuth = () => { const context = useContext(AuthContext); if (!context) throw new Error('AuthProvider ausente'); return context }
