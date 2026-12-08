import { request } from './api'

export type PaymentMode = 'LOCAL_SIMULADO' | 'PAGBANK_SANDBOX' | 'INDISPONIVEL'
export const paymentConfig = () => request<{ modo: PaymentMode }>('/pedidos/configuracao-pagamento', { cache: 'no-store' }, true)
