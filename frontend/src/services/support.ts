import { request } from './api'

export interface SupportSettings {
  whatsapp: string
  telefone: string
  email: string
  horario: string
  mensagem: string
  whatsappAtivo: boolean
  telefoneAtivo: boolean
  emailAtivo: boolean
}

export interface SupportOrder {
  id: number
  nomeCliente: string
  dataPedido: string
  total: number
  formaPagamento?: string
  status: string
  statusPagamento: string
}

export const getSupportSettings = () => request<SupportSettings>('/atendimento', { cache: 'no-store' })
export const getSupportOrders = () => request<SupportOrder[]>('/atendimento/pedidos', { cache: 'no-store' }, true)
export const getAdminSupportSettings = () => request<SupportSettings>('/admin/atendimento', { cache: 'no-store' }, true)
export const saveSupportSettings = (settings: SupportSettings) =>
  request<SupportSettings>('/admin/atendimento', { method: 'PUT', body: JSON.stringify(settings) }, true)
