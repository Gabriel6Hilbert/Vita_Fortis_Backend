import { CreditCard, Headphones, Package, RotateCcw, Tag, XCircle } from 'lucide-react'
import type { SupportOrder } from '../services/support'
import { date, money, titleCase } from '../utils/format'

export const topics = [
  { title: 'Pagamentos', subtitle: 'Cobranças e aprovação', icon: CreditCard, purchase: true,
    intro: 'Preciso de ajuda com o pagamento de uma compra.',
    reasons: ['Pagamento descontado, mas pedido não aprovado', 'Problemas com pagamento via Pix', 'Cobrança duplicada', 'Problemas com cartão de crédito'] },
  { title: 'Meus pedidos', subtitle: 'Entrega e retirada', icon: Package, purchase: true,
    intro: 'Gostaria de verificar o recebimento do meu pedido.',
    reasons: ['Atraso na entrega', 'Problemas com a retirada do pedido'] },
  { title: 'Trocas e devoluções', subtitle: 'Devoluções e produtos', icon: RotateCcw, purchase: true,
    intro: 'Preciso de orientação sobre um produto recebido.',
    reasons: ['Troca ou devolução de produto', 'Produto incorreto ou faltando', 'Produto danificado'] },
  { title: 'Cancelamentos', subtitle: 'Cancelamento e estorno', icon: XCircle, purchase: true,
    intro: 'Gostaria que a equipe analisasse minha solicitação referente à compra.',
    reasons: ['Cancelamento de pedido', 'Solicitação de reembolso'] },
  { title: 'Cupons e descontos', subtitle: 'Aplicação de descontos', icon: Tag, purchase: true,
    intro: 'Gostaria de ajuda para verificar um cupom de desconto.',
    reasons: ['Problemas com cupons de desconto'] },
  { title: 'Outros assuntos', subtitle: 'Conta, produtos e dúvidas gerais', icon: Headphones, purchase: false,
    intro: 'Gostaria de falar com a equipe da Vita Fortis.',
    reasons: ['Dúvidas sobre produtos', 'Problemas com minha conta', 'Dúvidas gerais', 'Outros assuntos'] },
]

export const faq = [
  ['Como cancelar meu pedido?', 'Abra Meus pedidos, escolha Ver detalhes e toque em Preciso de ajuda. Selecione Cancelamento de pedido e converse com a equipe para que ela analise a solicitação.'],
  ['Meu pagamento foi descontado, mas não foi aprovado. O que fazer?', 'Confira o status em Meus pedidos. Em Pagamentos, escolha “Pagamento descontado, mas pedido não aprovado” e informe qual compra precisa de conferência.'],
  ['Como solicitar um reembolso?', 'Em Cancelamentos, selecione Solicitação de reembolso e o pedido correspondente. A equipe verificará o pagamento e orientará os próximos passos.'],
  ['Como solicitar uma troca ou devolução?', 'Selecione Trocas e devoluções, escolha o pedido e descreva o que aconteceu com o produto. Aguarde as orientações da equipe antes de enviá-lo.'],
  ['Como acompanhar meu pedido?', 'Entre na sua conta e abra Meus pedidos. Em Ver detalhes você encontra o status do pagamento e a linha do tempo da compra.'],
  ['Como funciona a retirada na loja?', 'Escolha Retirar na loja ao finalizar a compra. Acompanhe o pedido até o status Disponível para retirada e confirme as instruções com a equipe.'],
  ['Como utilizar um cupom de desconto?', 'Entre na sua conta, informe o código na sacola e aplique o cupom. Confira o desconto no resumo antes de finalizar a compra.'],
  ['Quais são as formas de pagamento?', 'A sacola oferece Pix e cartão. Confira as opções exibidas na etapa de pagamento ao finalizar a compra.'],
  ['Como entrar em contato com a Vita Fortis?', 'Consulte os canais e o horário em Fale com nossa equipe nesta página. Para conversar sobre uma compra, você pode vincular seu pedido à mensagem.'],
]

export function suggestedReasons(order: SupportOrder) {
  switch (order.status) {
    case 'CANCELADO': return ['Solicitação de reembolso']
    case 'DISPONIVEL_RETIRADA': return ['Problemas com a retirada do pedido']
    case 'ENVIADO': return ['Atraso na entrega']
    case 'ENTREGUE': return topics[2].reasons
    default: return order.statusPagamento === 'APROVADO' ? ['Cancelamento de pedido'] : topics[0].reasons
  }
}

const paymentNames: Record<string, string> = { PIX: 'Pix', CARTAO: 'Cartão', BOLETO: 'Boleto', SIMULADO: 'Simulado' }

export function orderFields(order: SupportOrder) {
  return [
    ['Cliente', order.nomeCliente], ['Pedido', '#' + order.id],
    ['Data da compra', order.dataPedido && date(order.dataPedido)],
    ['Valor total', order.total != null ? money(order.total) : ''],
    ['Forma de pagamento', paymentNames[order.formaPagamento || ''] || ''],
    ['Status do pedido', titleCase(order.status)], ['Status do pagamento', titleCase(order.statusPagamento)],
  ].filter(([, value]) => value)
}

// Texto livre só entra no link depois da revisão. Bloqueie também formatos
// comuns de credenciais, documentos, cartões e dados bancários colados.
export function hasSensitiveText(value: string) {
  const text = value.replace(/\b(?:0?[1-9]|[12]\d|3[01])[/-](?:0?[1-9]|1[0-2])[/-](?:19|20)\d{2}\b|\b(?:19|20)\d{2}-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\d|3[01])\b/g, '[data]')
  return /(?:\d[ .\-/]*){8,}|\b(?:cvv|cvc|csc|senha|password|token|bearer|chave\s+pix|pix\s+copia|ag[eê]ncia|conta\s+(?:corrente|banc[aá]ria))\s*[:=]?\s+\S+|(?:cvv|cvc|senha|token)\s*[:=]\S|[\w.-]+@[\w.-]+\.\w+|[a-z\d_/-]{24,}|https?:\/\//i.test(text)
}

export function supportMessage(reason: string, description: string, greeting: string, order?: SupportOrder) {
  const topic = topics.find(item => item.reasons.includes(reason))
  if (!topic || [description, greeting, order?.nomeCliente || ''].some(hasSensitiveText)) return ''
  return [
    greeting.trim() || 'Olá, equipe Vita Fortis!', topic.intro, 'Motivo: ' + reason,
    ...(order ? orderFields(order).map(([label, value]) => label + ': ' + value) : []),
    description.trim() && 'Descrição: ' + description.trim(),
  ].filter(Boolean).join('\n\n')
}
