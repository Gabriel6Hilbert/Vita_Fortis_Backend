import assert from 'node:assert/strict'
import {chromium} from 'playwright-core'
import fs from 'node:fs/promises'
const base=process.env.QA_URL||'http://127.0.0.1:5197'
if(!/^http:\/\/(localhost|127\.0\.0\.1):/.test(base))throw Error('Somente local')
const out=process.env.QA_OUTPUT||'../output/correcoes-release-2026-12-10'
await fs.mkdir(out,{recursive:true})
const browser=await chromium.launch({channel:'chrome',headless:true})
try{
 const page=await browser.newPage()
 await page.route('**/api/v1/**',r=>r.fulfill({json:[]}))
 await page.goto(base+'/entrar')
 const results=await page.evaluate(async()=>{
  const {request}=await import('/src/services/api.ts')
  const nativeFetch=window.fetch, nativeTimeout=AbortSignal.timeout.bind(AbortSignal), nativeDelay=window.setTimeout.bind(window)
  const results=[];let active=null
  AbortSignal.timeout=ms=>{if(active)active.budgets.push(ms);return nativeTimeout(200)}
  window.setTimeout=(fn,ms,...args)=>nativeDelay(fn,ms>=750?5:ms,...args)
  window.fetch=async(url,options={})=>{
   if(String(url).endsWith('/auth/csrf'))return new Response(JSON.stringify({headerName:'X-CSRF-TOKEN',token:'local-fixture'}),{headers:{'content-type':'application/json'}})
   if(!String(url).includes('/qa-budget'))return nativeFetch(url,options)
   active.attempts++
   if(active.mode==='timeout')return new Promise((resolve,reject)=>options.signal.aborted?reject(options.signal.reason):options.signal.addEventListener('abort',()=>reject(options.signal.reason),{once:true}))
   if(active.mode==='network'&&active.attempts===1)throw new TypeError('local network fixture')
   if(active.mode==='user-abort')throw options.signal.reason
   if(active.mode==='html'||(active.mode==='html-recover'&&active.attempts===1))return new Response('<html>Render loading</html>',{headers:{'content-type':'text/html'}})
   if(active.mode==='503'||(active.mode==='503-recover'&&active.attempts===1))return new Response('{}',{status:503,headers:{'content-type':'application/json'}})
   if(active.mode==='204')return new Response(null,{status:204})
   return new Response('{"ok":true}',{headers:{'content-type':'application/json'}})
  }
  try{for(const [mode,method] of [['503-recover','GET'],['network','GET'],['html-recover','GET'],['html','GET'],['timeout','GET'],['user-abort','GET'],['503','POST'],['204','GET']]){
   active={mode,method,budgets:[],attempts:0};const started=performance.now()
   const options={method};if(mode==='user-abort'){const ctrl=new AbortController();ctrl.abort();options.signal=ctrl.signal}
   try{active.value=await request('/qa-budget',options)}catch(e){active.error=e.message;active.status=e.status}
   active.elapsed=performance.now()-started;results.push({...active})
  }}finally{window.fetch=nativeFetch;AbortSignal.timeout=nativeTimeout;window.setTimeout=nativeDelay}
  return results
 })
 for(const r of results){
  if(['503-recover','network','html-recover'].includes(r.mode)){assert.deepEqual(r.value,{ok:true});assert.equal(r.attempts,2);assert.deepEqual(r.budgets,[90000])}
  if(r.mode==='html'){assert.equal(r.status,503);assert.equal(r.attempts,3);assert.equal(r.value,undefined)}
  if(r.mode==='timeout'){assert.equal(r.attempts,1);assert.match(r.error,/levando mais tempo/);assert.deepEqual(r.budgets,[90000]);assert.ok(r.elapsed<800)}
  if(r.mode==='user-abort'){assert.equal(r.attempts,1);assert.equal(r.status,0);assert.deepEqual(r.budgets,[])}
  if(r.method==='POST'){assert.equal(r.attempts,1);assert.equal(r.status,503);assert.deepEqual(r.budgets,[90000,120000])}
  if(r.mode==='204')assert.equal(r.value,null)
 }
 await fs.writeFile(out+'/api-timeout-budget.json',JSON.stringify({scope:'API client real, fetch/clock simulados localmente. Limites200ms só no teste.',results},null,2))
 console.log('PASSOU: orçamento único de timeout, abort sem retry, recuperação503/HTML/rede, mutação sem replay e204.')
}finally{await browser.close()}
