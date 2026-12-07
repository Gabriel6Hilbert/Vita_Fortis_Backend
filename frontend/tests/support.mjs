import assert from 'node:assert/strict'
import { chromium } from 'playwright-core'

const browser = await chromium.launch({ channel: 'chrome', headless: true })
try {
  for (const width of [1440, 390]) {
    const context = await browser.newContext({ viewport: { width, height: 900 } })
    const page = await context.newPage()
    await page.route('**/api/v1/**', route => {
      const path = new URL(route.request().url()).pathname
      return route.fulfill({ json: path.endsWith('/atendimento') ? {
        whatsapp: '5531988987188', telefone: '5531988987188', email: 'atendimento@vitafortis.com.br',
        horario: 'Segunda a sexta, horário de teste', mensagem: '', whatsappAtivo: true, telefoneAtivo: true, emailAtivo: true,
      } : path.endsWith('/loja') ? { email: 'lojavitafortis@gmail.com' } : [] })
    })
    await page.goto((process.env.QA_URL || 'http://127.0.0.1:5196') + '/central-de-atendimento')
    await page.getByRole('heading', { name: 'Como podemos ajudar você?' }).waitFor()
    if (width === 390) await page.getByRole('button', { name: 'Abrir menu' }).click()
    await page.locator('nav#main-navigation').getByRole('link', { name: 'Políticas da loja' }).click()
    await page.getByRole('heading', { name: 'Políticas da Vita Fortis' }).waitFor()
    assert.equal(await page.locator('.legal-index a').count(), 5)
    await page.goto((process.env.QA_URL || 'http://127.0.0.1:5196') + '/central-de-atendimento')
    await page.locator('.sac-channels').getByRole('link', { name: 'atendimento@vitafortis.com.br', exact: true }).waitFor()
    await page.locator('.sac-channels').getByRole('link', { name: 'lojavitafortis@gmail.com', exact: true }).waitFor()
    await page.getByRole('link', { name: 'Consultar todas as políticas da loja' }).click()
    await page.getByRole('heading', { name: 'Políticas da Vita Fortis' }).waitFor()
    assert.equal(await page.locator('.legal-index a').count(), 5)
    await page.goto((process.env.QA_URL || 'http://127.0.0.1:5196') + '/central-de-atendimento')
    let testedReasons = 0
    for (const index of [0, 1, 2, 3, 4, 5]) {
      await page.locator('.sac-topic').nth(index).click()
      const reasons = await page.getByLabel('Motivo do atendimento').locator('option').allTextContents()
      for (const reason of reasons.slice(1)) {
        await page.getByLabel('Motivo do atendimento').selectOption(reason)
        await page.getByRole('button', { name: 'Revisar mensagem' }).click()
        const href = await page.getByRole('link', { name: 'Abrir no WhatsApp' }).getAttribute('href')
        assert.match(new URL(href).searchParams.get('text'), new RegExp(reason))
        testedReasons++
      }
    }
    assert.equal(testedReasons, 16)
    await page.getByRole('button', { name: /Pagamentos Cobranças/ }).click()
    await page.getByLabel('Motivo do atendimento').selectOption('Cobrança duplicada')
    await page.getByLabel('Descrição (opcional)').fill('Minha compra aparece duas vezes.')
    await page.getByRole('button', { name: 'Revisar mensagem' }).click()
    const link = page.getByRole('link', { name: 'Abrir no WhatsApp' })
    const url = new URL(await link.getAttribute('href'))
    assert.equal(url.hostname, 'wa.me')
    assert.match(url.searchParams.get('text'), /Cobrança duplicada/)
    await page.getByLabel('Descrição (opcional)').fill('CVV: 123')
    await page.getByRole('alert').waitFor()
    assert.equal(await link.count(), 0)
    assert.equal(await page.getByRole('button', { name: 'Revisar mensagem' }).isDisabled(), true)
    await page.getByRole('link', { name: 'Entrar para consultar meus pedidos' }).waitFor()
    assert.match(await page.getByRole('link', { name: /Ligar para/ }).getAttribute('href'), /^tel:\+/)
    assert.equal(await page.locator('.sac-faq details').count(), 9)
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false)
    await page.getByLabel('Descrição (opcional)').blur()
    await page.evaluate(() => scrollTo(0, 0))
    await page.screenshot({ path: '../output/sac-' + width + '.png', fullPage: true })
    console.log('PASSOU SAC público, links, privacidade, FAQ e largura ' + width)
    await context.close()
  }
} finally { await browser.close() }
