import assert from 'node:assert/strict'
import {chromium} from 'playwright-core'
const base=process.env.QA_URL||'http://127.0.0.1:5197'
const browser=await chromium.launch({channel:'chrome',headless:true})
try {
 for(const width of [1440,390]) {
  const page=await browser.newPage({viewport:{width,height:900}})
  const phrase='Uma frase longa com espaços e café no jardim '.repeat(3)
  let registrations=0,logins=0,resets=0
  await page.route('**/api/v1/**',route=>{
   const path=new URL(route.request().url()).pathname
   let json=[]
   if(path.endsWith('/me'))json={id:1,nome:'QA',tipoUsuario:'CLIENTE'}
   if(path.includes('/carrinhos/'))json={carrinhoItens:[],total:0}
   if(path.endsWith('/csrf'))json={headerName:'X-CSRF-TOKEN',token:'teste'}
   if(path.endsWith('/cadastro')){registrations++;assert.equal(route.request().postDataJSON().senha,phrase);json={id:1}}
   if(path.endsWith('/login')){logins++;assert.equal(route.request().postDataJSON().senha,'curta');json={id:1,nome:'QA',tipoUsuario:'CLIENTE'}}
   if(path.endsWith('/redefinicao-senha')){resets++;assert.equal(route.request().postDataJSON().novaSenha,phrase);json={message:'Senha redefinida com sucesso.'}}
   return route.fulfill({json})
  })
  await page.goto(base+'/entrar')
  await page.getByRole('button',{name:'Cadastrar',exact:true}).click()
  await page.getByLabel('Nome completo').fill('Teste de interface')
  await page.locator('[name="cpf"]').fill('12345678909')
  await page.getByLabel('E-mail',{exact:true}).fill('teste@example.test')
  const password=page.locator('[name="senha"]')
  await password.fill('curta')
  await page.locator('.auth-card form button.button.primary').click()
  await page.getByRole('alert').filter({hasText:'15 a 256'}).waitFor()
  assert.equal(registrations,0)
  await password.fill(phrase)
  assert.equal(await password.inputValue(),phrase)
  assert.equal(await password.getAttribute('maxlength'),null)
  await page.locator('.auth-card form button.button.primary').click()
  await page.getByRole('status').filter({hasText:'Conta criada'}).waitFor()
  assert.equal(registrations,1)
  await page.locator('[name="senha"]').fill('curta')
  await page.locator('.auth-card form button.button.primary').click()
  await page.waitForURL(base+'/')
  assert.equal(logins,1,'login legado não aplica nova política')
  await page.goto(base+'/entrar?recuperar='+'a'.repeat(43))
  await page.locator('[name="senha"]').fill(phrase)
  await page.locator('[name="confirmacao"]').fill(phrase)
  await page.locator('.auth-card form button.button.primary').click()
  await page.getByRole('status').filter({hasText:'Senha redefinida'}).waitFor()
  assert.equal(resets,1)
  console.log(`PASSOU UI de senha ${width}px: fraca bloqueada, frase preservada, login legado e redefinição (API simulada)`)
  await page.close()
 }
} finally {await browser.close()}
