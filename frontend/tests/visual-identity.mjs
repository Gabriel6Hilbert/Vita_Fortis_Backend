import assert from 'node:assert/strict'
import { mkdir } from 'node:fs/promises'
import { chromium } from 'playwright-core'

const base = process.env.QA_URL || 'http://127.0.0.1:5197'
const phase = process.env.QA_PHASE || 'depois'
const output = '../output/ajustes-locais-2026-12-07'
await mkdir(output, { recursive: true })
const product = {id:1,nome:'Produto de teste de interface',descricao:'Descrição de teste',marca:'Vita Fortis',categoria:'PROTEINAS',preco:100,precoFinal:100,quantidadeEstoque:10,ativo:true,imagemUrl:'/assets/imagens/proteina_exemplo.png',objetivos:[],galeria:[]}
const browser = await chromium.launch({ channel:'chrome', headless:true })
try {
  for (const width of [1440,390]) {
    const page = await browser.newPage({viewport:{width,height:900}})
    let custom = false
    await page.route('**/api/v1/**', route => {
      const path = new URL(route.request().url()).pathname
      const json = path.endsWith('/home/secoes') ? [{chave:'HERO',...(custom ? {titulo:'Sua evolução começa aqui',subtitulo:'Banner configurado no admin para teste visual.',mediaUrl:'/assets/imagens/banner-foto-1.jpg'} : {}),ordem:10,ativa:true,limite:4,produtoIds:[]}, {chave:'INSTITUCIONAL',ordem:90,ativa:true,limite:1,produtoIds:[]}]
        : path.endsWith('/produtos/1') ? product : path.endsWith('/produtos') ? {content:[product],totalElements:1,totalPages:1,number:0,first:true,last:true}
        : path.endsWith('/loja') ? {descricao:'Teste local de interface'} : []
      return route.fulfill({json})
    })
    for (const [name,path] of [['home','/'],['catalogo','/catalogo'],['produto','/produto/1'],['sac','/central-de-atendimento']]) {
      await page.goto(base+path)
      await page.locator('h1').first().waitFor()
      await page.screenshot({path:`${output}/${phase}-${name}-${width}.png`,fullPage:false})
      assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`${name}: overflow ${width}`)
      if (phase !== 'antes') {
        const logo = page.locator('.brand-official')
        assert.match(await logo.getAttribute('src'),/logo-vita-fortis-original.jpg/)
        await logo.evaluate(img=>img.decode())
        if(name === 'produto') {
          assert.equal(await page.locator('.detail-price strong').evaluate(el=>getComputedStyle(el).color),'rgb(255, 255, 255)')
          assert.equal(await page.locator('.stock-line').evaluate(el=>getComputedStyle(el).color),'rgb(255, 255, 255)')
        }
        if(name === 'home') {
          const hero = page.locator('.hero-carousel')
          assert.equal(await hero.locator('h1').evaluate(el=>getComputedStyle(el).textAlign),'left')
          assert.equal(await hero.locator('.hero-backdrop').evaluate(el=>getComputedStyle(el).backgroundPosition),'0% 50%, 0% 50%')
          const bounds=await hero.boundingBox(),cta=await hero.locator('.button.primary').boundingBox()
          assert.ok(cta.y+cta.height<=bounds.y+bounds.height)
          await page.locator('.hero-dots button').nth(1).click()
          await page.getByRole('heading',{name:'GANHAR MASSA',exact:true}).waitFor()
        }
      }
    }
    custom=true
    await page.goto(base)
    await page.getByRole('heading',{name:'Sua evolução começa aqui'}).waitFor()
    await page.screenshot({path:`${output}/${phase}-hero-admin-${width}.png`})
    console.log(`PASSOU ${phase}: Home padrão/admin, catálogo, produto e SAC ${width}px (API simulada)`)
    await page.close()
  }
} finally { await browser.close() }
