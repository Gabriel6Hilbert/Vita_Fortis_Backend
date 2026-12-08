import assert from 'node:assert/strict'
import {chromium} from 'playwright-core'
const base=process.env.QA_URL||'http://127.0.0.1:5197'
const browser=await chromium.launch({channel:'chrome',headless:true})
try {
 const context=await browser.newContext()
 await context.addInitScript(()=>sessionStorage.setItem('vita-fortis-session',JSON.stringify({user:{id:1,nome:'Cliente QA',tipoUsuario:'CLIENTE'}})))
 const page=await context.newPage()
 let calls=0, finishFailures, expired=false
 const failures=new Promise(resolve=>{finishFailures=resolve})
 page.on('requestfailed',request=>{if(new URL(request.url()).pathname==='/api/v1/me'&&calls>=6)finishFailures()})
 await page.route('**/api/v1/**',async route=>{
  const path=new URL(route.request().url()).pathname
  if(path==='/api/v1/me'){
   if(expired)return route.fulfill({status:401,json:{mensagem:'Sessão expirada'}})
   calls++;return route.abort('failed')
  }
  return route.fulfill({json:path.includes('/carrinhos/')?{carrinhoItens:[],total:0}:path.endsWith('/produtos')?{content:[],totalElements:0}:[]})
 })
 await page.goto(base)
 await failures
 await page.evaluate(()=>new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve))))
 assert.equal(await page.evaluate(()=>!!sessionStorage.getItem('vita-fortis-session')),true,'Erro transitório não deve apagar sessão autenticada')
 await page.getByRole('link',{name:'Minha conta',exact:true}).waitFor()
 expired=true
 await page.reload()
 await page.waitForFunction(()=>!sessionStorage.getItem('vita-fortis-session'))
 await page.getByRole('link',{name:'Entrar',exact:true}).first().waitFor()
 console.log('PASSOU sessão: rede transitória preserva usuário e HTTP 401 encerra acesso local')
 await context.close()
} finally {await browser.close()}
