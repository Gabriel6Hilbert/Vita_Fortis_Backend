import { useEffect, useState, type FormEvent } from 'react'
import { Mail, MessageCircle, Phone } from 'lucide-react'
import { ErrorState, Loading } from './States'
import { getAdminSupportSettings, saveSupportSettings, type SupportSettings } from '../services/support'
import '../styles/support-admin.css'

const channels = [
  { label: 'WhatsApp', field: 'whatsapp', enabled: 'whatsappAtivo', type: 'tel', icon: MessageCircle },
  { label: 'Telefone', field: 'telefone', enabled: 'telefoneAtivo', type: 'tel', icon: Phone },
  { label: 'E-mail', field: 'email', enabled: 'emailAtivo', type: 'email', icon: Mail },
] as const

export function SupportAdmin() {
  const [settings, setSettings] = useState<SupportSettings | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [error, setError] = useState('')
  const [saved, setSaved] = useState(false)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let active = true
    setError('')
    getAdminSupportSettings().then(result => { if (active) setSettings(result) })
      .catch(cause => { if (active) setError(cause instanceof Error ? cause.message : 'Falha ao carregar o atendimento.') })
    return () => { active = false }
  }, [attempt])

  function update(patch: Partial<SupportSettings>) {
    setSettings(current => current && { ...current, ...patch })
    setSaved(false)
    setError('')
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!settings || saving) return
    setSaving(true)
    setSaved(false)
    setError('')
    try {
      const result = await saveSupportSettings(settings)
      setSettings(result)
      window.dispatchEvent(new Event('vita-fortis:support-updated'))
      setSaved(true)
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Falha ao salvar o atendimento.')
    } finally {
      setSaving(false)
    }
  }

  if (!settings) return error
    ? <ErrorState message={error} retry={() => setAttempt(value => value + 1)} />
    : <Loading label="Carregando configurações de atendimento…" />

  return <form className="chart-card form support-admin" onSubmit={save}>
    <h2>Canais de atendimento</h2>
    <p>Informe os contatos oficiais. Para WhatsApp e telefone, inclua o código do país e o DDD.</p>
    <fieldset disabled={saving} className="support-admin-fields">
      {channels.map(({ label, field, enabled, type, icon: Icon }) => <fieldset key={field} className="support-admin-channel">
        <legend><Icon size={17} aria-hidden="true" /> {label}</legend>
        <label>{type === 'tel' ? 'Número de ' + label : 'Endereço de e-mail'}
          <input type={type} value={settings[field] ?? ''} required={settings[enabled]}
            maxLength={type === 'email' ? 254 : 30} onChange={event => update({ [field]: event.target.value })} />
        </label>
        <label className="check-row"><input type="checkbox" checked={settings[enabled]}
          onChange={event => update({ [enabled]: event.target.checked })} /> Canal ativo</label>
      </fieldset>)}
      <label>Dias e horários de atendimento
        <input value={settings.horario ?? ''} maxLength={240} onChange={event => update({ horario: event.target.value })} />
      </label>
      <label>Mensagem padrão de atendimento
        <textarea value={settings.mensagem ?? ''} maxLength={500} rows={3} onChange={event => update({ mensagem: event.target.value })} />
      </label>
    </fieldset>
    {error && <p className="form-error" role="alert">{error}</p>}
    {saved && <p className="form-success" role="status">Configurações de atendimento salvas.</p>}
    <button className="button primary" disabled={saving}>{saving ? 'Salvando…' : 'Salvar configurações'}</button>
  </form>
}
