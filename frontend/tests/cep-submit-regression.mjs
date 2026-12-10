import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright-core'

const base=process.env.QA_URL||'http://127.0.0.1:5197'
if(!/^http:\/\/(127\.0\.0\.1|localhost):/.test(base))throw new Error('Somente ambiente local')
const out=fileURLToPath(new URL('../../output/auditoria-cliente-2026-12-09/correcoes/frontend',import.meta.url))
const browser=await chromium.launch({channel:'chrome',headless:true})
const user={id:991,nome:'Cliente fixture',tipoUsuario:'CLIENTE',email:'fixture@cliente.test',ativo:true}
const cart={carrinhoId:991,usuarioId:991,carrinhoItens:[{itemId:991,produtoId:991,produtoNome:'Fixture local',quantidade:1,precoUnitario:20,subtotal:20}],subtotal:20,descontos:0,total:20,versao:1}
const results=[]
try{for(const postal of ['INVALID','UNAVAILABLE']){
 const context=await browser.newContext({viewport:{width:390,height:844}})
 await context.addInitScript(user=>sessionStorage.setItem('vita-fortis-session',JSON.stringify({user})),user)
 let lookups=0,addresses=0,reviews=0
 await context.route('**/*',async route=>{
  const url=new URL(route.request().url()),path=url.pathname
  if(url.origin!==new URL(base).origin){if(url.hostname==='viacep.com.br'){lookups++;await new Promise(resolve=>setTimeout(resolve,100));return postal==='INVALID'?route.fulfill({json:{erro:true}}):route.abort()}return route.abort()}
  if(!path.startsWith('/api/'))return route.continue()
  let json=[]
  if(path.endsWith('/auth/csrf'))json={headerName:'X-CSRF-TOKEN',token:'local-only'}
  else if(path.endsWith('/me'))json=user
  else if(path.endsWith('/carrinhos/991'))json=cart
  else if(path.endsWith('/configuracao-pagamento'))json={modo:'LOCAL_SIMULADO'}
  else if(path.endsWith('/enderecos')&&route.request().method()==='POST'){addresses++;json={id:991,...route.request().postDataJSON()}}
  else if(path.endsWith('/pedidos/revisao')){reviews++;json={id:991,itens:[],total:20,frete:0,desconto:0,revisaoVersao:1}}
  return route.fulfill({json})
 })
 const page=await context.newPage();page.setDefaultTimeout(15000)
 await page.goto(base+'/sacola')
 await page.getByLabel('Como deseja receber?',{exact:false}).selectOption('ENTREGA')
 await page.getByLabel('Endereço (rua ou avenida)',{exact:true}).fill('Rua de teste')
 await page.getByLabel('Número',{exact:true}).fill('12')
 await page.getByLabel('Bairro',{exact:true}).fill('Centro')
 await page.getByLabel('Cidade',{exact:true}).fill('Belo Horizonte')
 await page.locator('.cart-address-grid select').selectOption('MG')
 // CEP é o último campo. Enter submete sem blur anterior.
 await page.getByLabel('CEP',{exact:true}).fill('30140071')
 await page.getByLabel('CEP',{exact:true}).press('Enter')
 await page.getByRole('status').filter({hasText:postal==='INVALID'?'CEP não encontrado. Confira o CEP antes de continuar.':'marque a confirmação manual'}).waitFor()
 assert.equal(lookups,1);assert.equal(addresses,0);assert.equal(reviews,0)
 if(postal==='UNAVAILABLE'){
  await page.getByRole('checkbox',{name:'Confirmação manual do endereço',exact:true}).check()
  await page.getByRole('button',{name:'Revisar pedido',exact:true}).click()
  await page.getByRole('button',{name:'Confirmar pedido',exact:true}).waitFor()
  assert.equal(addresses,1);assert.equal(reviews,1)
 }
 await page.screenshot({path:out+'/cep-enter-'+postal.toLowerCase()+'-390.png',fullPage:true})
 results.push({postal,status:'APROVADO',lookups,addresses,reviews,scope:'API postal e loja simuladas; nenhum pedido/pagamento criado'})
 await context.close()
}
await fs.writeFile(out+'/cep-enter-resultado.json',JSON.stringify(results,null,2));console.log(JSON.stringify(results))
}finally{await browser.close()}
