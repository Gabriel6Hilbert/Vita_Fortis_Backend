import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import {chromium} from 'playwright-core'
const base=process.env.QA_URL||'http://127.0.0.1:5197'
if(!/^http:\/\/(127\.0\.0\.1|localhost):/.test(base))throw Error('Somente local')
const browser=await chromium.launch({channel:'chrome',headless:true})
try {
 const page=await browser.newPage()
 await page.goto(base+'/@vite/client')
 const result=await page.evaluate(async()=>{
  const {hasSensitiveText}=await import('/src/data/support.ts')
  return {
   safe:['Recebi embalagem de 900 g','Cliente Correcoes 0912','Recebi em 09/12/2026','Compra em 2026-12-09, pedido #42'].map(text=>hasSensitiveText(text)),
   sensitive:['CPF 123.456.789-09','4111 1111 1111 1111','CVV:123','senha: segredo','token: segredo','Conta bancaria 123456789'].map(text=>hasSensitiveText(text)),
  }
 })
 assert.ok(result.safe.every(value=>!value))
 assert.ok(result.sensitive.every(Boolean))
 await fs.writeFile('../output/auditoria-cliente-2026-12-09/correcoes/frontend/sac-numeros-datas.json',JSON.stringify({status:'APROVADO',cases:10,scope:'Função real via Vite; sem mensagens externas'},null,2))
 console.log('PASSOU: gramagem, nome, datas e pedido aceitos; documentos/cartões/credenciais bloqueados.')
} finally {await browser.close()}
