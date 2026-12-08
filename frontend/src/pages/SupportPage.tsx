import { useEffect, useState } from 'react'
import { ChevronDown, ChevronRight, Headphones, Mail, MessageCircle, Phone } from 'lucide-react'
import { Link, useLocation, useSearchParams } from 'react-router-dom'
import { useAuth } from '../app/AuthContext'
import { ErrorState, Loading } from '../components/States'
import { faq, hasSensitiveText, orderFields, suggestedReasons, supportMessage, topics } from '../data/support'
import { getSupportOrders, getSupportSettings, type SupportOrder } from '../services/support'
import { api, ApiError } from '../services/api'
import '../styles/support.css'

function useSupportData<T>(load: () => Promise<T>, enabled = true) {
  const [value, setValue] = useState<T>()
  const [error, setError] = useState<Error>()
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    if (!enabled) return
    let current = true
    load().then(result => { if (current) setValue(result) })
      .catch((cause: Error) => { if (current) setError(cause) })
    return () => { current = false }
  }, [enabled, attempt, load])
  return { value, error, retry() { setError(undefined); setValue(undefined); setAttempt(previous => previous + 1) } }
}

export function SupportPage() {
  const { user } = useAuth()
  const [params] = useSearchParams()
  const initialOrder = params.get('pedido') || ''
  return <SupportForm key={JSON.stringify([user?.id, initialOrder])} signedIn={!!user} initialOrder={initialOrder} />
}

function SupportForm({ signedIn, initialOrder }: { signedIn: boolean; initialOrder: string }) {
  const location = useLocation()
  const channels = useSupportData(getSupportSettings)
  const store = useSupportData(api.store)
  const [topicIndex, setTopicIndex] = useState<number | null>(null)
  const [reason, setReason] = useState('')
  const [orderId, setOrderId] = useState(initialOrder)
  const [description, setDescription] = useState('')
  const [review, setReview] = useState(false)
  const topic = topicIndex == null ? undefined : topics[topicIndex]
  const showOrders = !!initialOrder || !!topic?.purchase
  const orders = useSupportData(getSupportOrders, signedIn && showOrders)
  const order = showOrders ? orders.value?.find(item => String(item.id) === orderId) : undefined
  const settings = channels.value
  const message = supportMessage(reason, description, settings?.mensagem || '', order)
  const sensitive = hasSensitiveText(description)
  const wa = settings?.whatsappAtivo && settings.whatsapp?.replace(/\D/g, '')
  const phone = settings?.telefoneAtivo && settings.telefone?.replace(/\D/g, '')
  const email = settings?.emailAtivo && settings.email
  const startLogin = <Link className="sac-link" to="/entrar" state={{ from: location.pathname + location.search }}>Entrar para consultar meus pedidos</Link>

  function chooseReason(value: string) {
    setTopicIndex(topics.findIndex(item => item.reasons.includes(value)))
    setReason(value)
    setReview(false)
  }
  const chooseTopic = (index: number) => {
    setTopicIndex(index)
    const options = topics[index].reasons
    setReason(options.length === 1 ? options[0] : '')
    setReview(false)
  }

  return <div className="container sac">
    <header className="sac-hero"><Headphones aria-hidden="true" /><div><p>Central de Atendimento</p>
      <h1>Como podemos ajudar você?</h1><span>Escolha um assunto para falar com a Vita Fortis.</span></div></header>
    <div className="sac-layout"><div className="sac-main">
      <section aria-labelledby="sac-topics"><h2 id="sac-topics">Assuntos de atendimento</h2>
        <div className="sac-grid">{topics.map(({ title, subtitle, icon: Icon }, index) =>
          <button type="button" className="sac-topic" aria-pressed={index === topicIndex} key={title} onClick={() => chooseTopic(index)}>
            <Icon size={21} aria-hidden="true" /><strong>{title}</strong><span>{subtitle}</span></button>)}</div>
      </section>
      {showOrders && <section className="sac-panel" aria-labelledby="sac-order"><h2 id="sac-order">Pedido relacionado</h2>
        {!signedIn ? startLogin : orders.error ? <><ErrorState message={orders.error.message} retry={orders.retry} />{orders.error instanceof ApiError && orders.error.status === 401 && startLogin}</>
          : !orders.value ? <Loading label="Consultando seus pedidos…" /> : <>
            {orders.value.length > 0 && <label>Vincular pedido<select value={order ? orderId : ''} onChange={event => { setOrderId(event.target.value); setReview(false) }}>
              <option value="">Continuar sem vincular pedido</option>
              {orders.value.map(item => <option key={item.id} value={item.id}>Pedido #{item.id}</option>)}</select></label>}
            {orderId && !order && <p role="status">Pedido indisponível nesta conta.</p>}
            {!orders.value.length && <p>Você ainda não tem pedidos nesta conta.</p>}
            {order && <OrderContext order={order} chooseReason={chooseReason} />}
          </>}
      </section>}
      {topic && <section className="sac-panel" id="sac-message"><h2>{topic.title}</h2>
        {topic.title === 'Cancelamentos' && <p>A equipe analisará sua solicitação. Cancelamento ou recusa de pagamento não confirmam reembolso. O estorno depende de conferência manual e confirmação no PagBank.</p>}
        <label>Motivo do atendimento<select value={reason} onChange={event => { setReason(event.target.value); setReview(false) }}>
          <option value="">Selecione o motivo</option>{topic.reasons.map(item => <option key={item}>{item}</option>)}</select></label>
        <label>Descrição (opcional)<textarea rows={3} maxLength={700} aria-describedby="sac-privacy" value={description}
          onChange={event => { setDescription(event.target.value); setReview(false) }} /></label>
        <small id="sac-privacy">Descreva o problema sem informar senhas, documentos, dados bancários, códigos de segurança ou de pagamento.</small>
        {sensitive && <p className="sac-error" role="alert">Revise a descrição e remova dados ou sequências que possam identificar uma conta, cartão ou credencial.</p>}
        {wa && <div className="sac-message-actions">
          {!reason && <small>Selecione o motivo para preparar sua mensagem.</small>}
          {reason && !message && !sensitive && <small>Algum dado da mensagem precisa de revisão. Utilize outro canal de atendimento.</small>}
          {review && message ? <><div className="sac-preview"><b>Confira sua mensagem</b><p>{message}</p></div>
            <a className="button primary" href={'https://wa.me/' + wa + '?text=' + encodeURIComponent(message)} target="_blank" rel="noopener noreferrer" referrerPolicy="no-referrer">Abrir no WhatsApp <ChevronRight size={16} /></a>
            <button className="button secondary" onClick={() => setReview(false)}>Voltar à edição</button></>
            : <button className="button primary" disabled={!message || (!!orderId && showOrders && signedIn && !orders.value && !orders.error)} onClick={() => setReview(true)}>Revisar mensagem</button>}
        </div>}
      </section>}
    </div>
    <aside className="sac-panel sac-channels"><h2>Fale com nossa equipe</h2>
      {channels.error ? <ErrorState message={channels.error.message} retry={channels.retry} /> : !settings ? <Loading label="Consultando canais…" /> : <>
        {wa && <><strong><MessageCircle /> WhatsApp disponível</strong><small>Escolha um assunto e um motivo. Revise a mensagem logo abaixo da descrição antes de abrir o WhatsApp.</small>{topic && <a className="sac-link" href="#sac-message">Ir para minha mensagem</a>}</>}
        {phone && <><strong><Phone /> Telefone</strong><a className="button secondary" href={'tel:+' + phone}>Ligar para +{phone}</a>
          <small>{settings.horario ? 'Atendimento nos dias e horários abaixo.' : 'Canal ativo • horário ainda não informado.'}</small></>
        }
        {settings.horario && <p className="sac-hours"><b>Horário de atendimento</b>{settings.horario}</p>}
        {email && <a href={'mailto:' + email} className="sac-link"><Mail size={17} /> {email}</a>}
        {settings.emailAtivo && store.value?.email && store.value.email !== email &&
          <a href={'mailto:' + store.value.email} className="sac-link"><Mail size={17} /> {store.value.email}</a>}
        {!wa && <p role="status">WhatsApp indisponível no momento. {phone || email || (settings.emailAtivo && store.value?.email) ? 'Utilize um dos canais disponíveis acima.' : 'Nenhum canal de contato está disponível no momento. Tente novamente mais tarde.'}</p>}
      </>}
    </aside></div>
    <section id="faq" className="sac-faq"><h2>Perguntas frequentes</h2>
      <Link className="sac-link" to="/politicas">Consultar todas as políticas da loja</Link>
      {faq.map(([question, answer]) => <details key={question}><summary>{question}<ChevronDown size={18} /></summary><p>{answer}</p></details>)}</section>
  </div>
}

function OrderContext({ order, chooseReason }: { order: SupportOrder; chooseReason: (value: string) => void }) {
  return <><dl className="sac-order-data">{orderFields(order).map(([label, value]) =>
    <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>
    <h3>Sugestões para este pedido</h3><div className="sac-suggestions">{suggestedReasons(order).map(value =>
      <button key={value} type="button" onClick={() => chooseReason(value)}>{value}</button>)}</div></>
}
