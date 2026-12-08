import { createContext, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { api, ApiError, getSession, setSession } from '../services/api'
import type { User } from '../types/api'

type AuthContextValue = { user: User | null; login: (email: string, password: string) => Promise<User>; updateUser:(user:User)=>void; logout: () => void }
const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(() => getSession()?.user || null)
  const version = useRef(0)
  useEffect(() => {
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
  const login = async (email: string, password: string) => { const requestVersion = ++version.current; const result = await api.login(email, password); if (requestVersion === version.current) { setSession({ user: result }); setUser(result) } return result }
  const logout = () => { version.current++; void api.logout().catch(()=>undefined); setSession(null); setUser(null) }
  const updateUser=(next:User)=>{const session=getSession();if(session)setSession({...session,user:next});setUser(next)}
  return <AuthContext.Provider value={useMemo(() => ({ user, login, updateUser, logout }), [user])}>{children}</AuthContext.Provider>
}

export const useAuth = () => { const context = useContext(AuthContext); if (!context) throw new Error('AuthProvider ausente'); return context }
