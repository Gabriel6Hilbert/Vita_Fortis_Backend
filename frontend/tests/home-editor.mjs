import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import { chromium } from 'playwright-core'

const base = process.env.QA_URL || 'http://127.0.0.1:5196'
const admin = { id: 99, nome: 'Admin de teste', email: 'admin@example.org', tipoUsuario: 'ADMIN' }
const keys = ['HERO', 'OBJETIVOS', 'OFERTAS', 'MAIS_VENDIDOS', 'DESTAQUES', 'VIDEO', 'LINHAS', 'ATALHOS', 'INSTITUCIONAL']
const defaults = { titulo: 'Ajuda e políticas', centralAtendimento: 'Central de Atendimento', perguntasFrequentes: 'Perguntas frequentes', todasPoliticas: 'Todas as políticas', privacidade: 'Privacidade', cookies: 'Cookies', termosCompra: 'Termos de compra', entregaRetirada: 'Entrega e retirada', trocasDevolucoes: 'Trocas e devoluções' }
const out = '../output/home-editor-2026-12-07'
await fs.mkdir(out, { recursive: true })
// Fixture CC0 de teste, nunca usada como conteúdo da loja: https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4
const videoBytes = await fs.readFile(process.env.HOME_VIDEO_FIXTURE || out + '/fixture.mp4')
const browser = await chromium.launch({ channel: 'chrome', headless: true })
try {
  for (const width of [1440, 390]) {
    let sections = keys.map((chave, i) => ({ chave, ativa: true, ordem: (i + 1) * 10, modo: 'DINAMICO', titulo: chave, limite: 4, produtoIds: [] }))
    let footer = { ...defaults }, fail = false, videoUploads = 0
    const context = await browser.newContext({ viewport: { width, height: 900 } })
    await context.addInitScript(user => { if (!sessionStorage.getItem('home-test-visitor')) sessionStorage.setItem('vita-fortis-session', JSON.stringify({ user })) }, admin)
    const page = await context.newPage()
    page.setDefaultTimeout(10000)
    const faults = []
    page.on('pageerror', error => faults.push(error.message))
    await page.route('**/api/v1/**', async route => {
      const path = new URL(route.request().url()).pathname, method = route.request().method()
      let json = []
      if (path.endsWith('/me')) json = admin
      else if (path.endsWith('/auth/csrf')) json = { headerName: 'X-CSRF-TOKEN', token: 'test-only' }
      else if (path.endsWith('/loja')) json = { nome: 'Vita Fortis' }
      else if (path.endsWith('/atendimento')) json = { whatsappAtivo: false, telefoneAtivo: false, emailAtivo: false }
      else if (path.endsWith('/home/rodape')) { if (method === 'PUT') footer = route.request().postDataJSON(); json = footer }
      else if (path.endsWith('/videos/config')) json = { maxBytes: 26214400, types: ['video/mp4', 'video/webm'] }
      else if (path.endsWith('/secoes/videos')) { videoUploads++; json = { url: '/uploads/home/videos/fixture.mp4' } }
      else if (path.endsWith('/secoes/ordem')) {
        const order = route.request().postDataJSON().secoes
        sections = sections.map(s => ({ ...s, ordem: order.find(v => v.chave === s.chave).posicao })).sort((a, b) => a.ordem - b.ordem)
        json = sections
      } else if (method === 'PUT' && path.includes('/home/secoes/')) {
        if (fail) { fail = false; return route.fulfill({ status: 400, json: { mensagem: 'Falha de teste ao salvar. Rascunho preservado.' } }) }
        const draft = route.request().postDataJSON()
        sections = sections.map(s => s.chave === draft.chave ? { ...draft, ordem: s.ordem } : s)
        json = sections.find(s => s.chave === draft.chave)
      } else if (path.endsWith('/home/secoes')) json = sections
      else if (path.endsWith('/produtos')) json = { content: [], totalElements: 0 }
      else if (path.endsWith('/metricas')) json = {}
      return route.fulfill({ json })
    })
    await page.route('**/uploads/home/videos/fixture.mp4', route => route.fulfill({ contentType: 'video/mp4', body: videoBytes }))
    const open = async () => { await page.goto(base + '/admin'); await page.getByRole('button', { name: 'Home', exact: true }).click() }
    const card = name => page.locator('.home-section-editor').filter({ has: page.getByRole('heading', { name, exact: true }) })
    await open()
    const video = card('Vídeo'), offers = card('Ofertas')
    await video.getByLabel('Título exibido', { exact: true }).fill('Vídeo editado')
    await offers.getByLabel('Texto de apoio', { exact: true }).fill('Rascunho de outra seção')
    await video.getByRole('button', { name: 'Mover Vídeo para cima', exact: true }).click()
    await page.getByRole('button', { name: 'Salvar nova ordem', exact: true }).click()
    await page.getByRole('status').filter({ hasText: 'Nova posição salva' }).waitFor()
    assert.equal(await offers.getByLabel('Texto de apoio', { exact: true }).inputValue(), 'Rascunho de outra seção')
    assert.equal(await video.getByLabel('Título exibido', { exact: true }).inputValue(), 'Vídeo editado')
    await video.getByRole('button', { name: 'Mover Vídeo para cima', exact: true }).click()
    await video.getByRole('button', { name: 'Salvar Vídeo', exact: true }).click()
    await page.getByRole('status').filter({ hasText: 'Vídeo salvo' }).waitFor()
    assert.equal(sections.find(s => s.chave === 'VIDEO').ordem, 40)
    assert.equal(await offers.getByLabel('Texto de apoio', { exact: true }).inputValue(), 'Rascunho de outra seção')
    await open()
    assert.equal(await video.getByLabel('Título exibido', { exact: true }).inputValue(), 'Vídeo editado')
    await video.getByLabel('Texto de apoio', { exact: true }).fill('Rascunho após erro')
    fail = true
    await video.getByRole('button', { name: 'Salvar Vídeo', exact: true }).click()
    await page.getByRole('alert').filter({ hasText: 'Falha de teste' }).waitFor()
    assert.equal(await video.getByLabel('Texto de apoio', { exact: true }).inputValue(), 'Rascunho após erro')
    await video.getByLabel('URL do vídeo', { exact: true }).fill('https://media.example.org/clipe.mp4')
    await video.getByLabel('Aviso exibido quando não houver vídeo', { exact: true }).fill('Aviso separado')
    await video.getByRole('button', { name: 'Salvar Vídeo', exact: true }).click()
    await page.getByRole('status').filter({ hasText: 'Vídeo salvo' }).waitFor()
    assert.equal(sections.find(s => s.chave === 'VIDEO').videoUrl, 'https://media.example.org/clipe.mp4')
    assert.equal(sections.find(s => s.chave === 'VIDEO').texto, 'Aviso separado')
    const uploadInput = video.locator('input[type=file][accept="video/mp4,video/webm"]')
    await uploadInput.setInputFiles({ name: 'invalido.svg', mimeType: 'image/svg+xml', buffer: Buffer.from('<svg/>') })
    await page.getByRole('alert').filter({ hasText: 'Use um vídeo MP4 ou WebM de até 25 MB' }).waitFor()
    await uploadInput.setInputFiles({ name: 'grande.mp4', mimeType: 'video/mp4', buffer: Buffer.alloc(26214401) })
    await page.getByRole('alert').filter({ hasText: 'Use um vídeo MP4 ou WebM de até 25 MB' }).waitFor()
    assert.equal(videoUploads, 0)
    await uploadInput.setInputFiles({ name: 'fixture.mp4', mimeType: 'video/mp4', buffer: videoBytes })
    await page.getByRole('status').filter({ hasText: 'Vídeo enviado' }).waitFor()
    assert.equal(videoUploads, 1)
    await video.getByRole('button', { name: 'Salvar Vídeo', exact: true }).click()
    await page.getByRole('status').filter({ hasText: 'Vídeo salvo' }).waitFor()
    const footerCard = card('Ajuda e políticas')
    await footerCard.getByLabel('Título do bloco', { exact: true }).fill('Ajuda da loja')
    await footerCard.getByRole('button', { name: 'Salvar Ajuda e políticas', exact: true }).click()
    await page.getByRole('status').filter({ hasText: 'Rótulos do rodapé salvos' }).waitFor()
    await open()
    assert.equal(await footerCard.getByLabel('Título do bloco', { exact: true }).inputValue(), 'Ajuda da loja')
    await page.waitForFunction(() => document.querySelector('.home-video-source video')?.videoWidth > 0).catch(async error => { throw new Error(error.message + JSON.stringify(await video.locator('video').evaluate(e => ({src:e.currentSrc,error:e.error?.message,ready:e.readyState}))) + ' bytes=' + videoBytes.length) })
    // O recorte longo do editor oculta somente superfícies fixas que se sobreporiam à captura.
    await page.addStyleTag({ content: '.header,.announcement,.admin-nav,.skip-link { visibility:hidden !important; }' })
    await footerCard.screenshot({ path: out + '/rodape-' + width + '.png' })
    await video.screenshot({ path: out + '/video-' + width + '.png' })
    await page.evaluate(() => { sessionStorage.removeItem('vita-fortis-session'); sessionStorage.setItem('home-test-visitor', '1') })
    await page.goto(base + '/')
    await page.locator('.footer-grid').getByRole('heading', { name: 'Ajuda da loja', exact: true }).waitFor()
    assert.equal(await page.locator('.footer-grid').getByRole('link', { name: 'Privacidade', exact: true }).getAttribute('href'), '/politica-de-privacidade')
    await page.waitForFunction(() => document.querySelector('.home-video-frame video')?.videoWidth > 0)
    await page.locator('.home-video-frame video').evaluate(element => element.play())
    await page.waitForFunction(() => document.querySelector('.home-video-frame video')?.currentTime > 0)
    await page.locator('.home-video-frame').screenshot({ path: out + '/video-publico-' + width + '.png' })
    assert.deepEqual(faults, [])
    console.log('PASSOU Home admin ordem, edição, rascunhos, erro, vídeo e rodapé ' + width + 'px (API simulada)')
    await context.close()
  }
} finally { await browser.close() }
