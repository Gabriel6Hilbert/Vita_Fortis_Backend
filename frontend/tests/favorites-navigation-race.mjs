import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright-core'

const base=process.env.QA_URL||'http://127.0.0.1:5197'
if(!/^http:\/\/(127\.0\.0\.1|localhost):/.test(base))throw new Error('Somente ambiente local')
const out=process.env.QA_OUTPUT||fileURLToPath(new URL('../../output/correcoes-release-2026-12-10/frontend/favorites-navigation',import.meta.url))
await fs.mkdir(out,{recursive:true})
const browser=await chromium.launch({channel:'chrome',headless:true})
const users=[991,992].map(id=>({id,nome:'Cliente fixture '+id,email:'fixture'+id+'@cliente.test',tipoUsuario:'CLIENTE',ativo:true}))
const products=[101,102,232].map(id=>({id,nome:id===232?'Kit QA navegação':'Favorito anterior '+id,codigo:'FIXTURE-'+id,ativo:true,quantidadeEstoque:5,preco:20,precoFinal:20,categoria:'PROTEINAS',marca:'QA',atributos:{}}))
const results=[]
try{for(const width of [390,1440])for(const scenario of ['SUCCESS','FAILURE','SWITCH_ACCOUNT','STALE_READ','DETAIL']){
 const context=await browser.newContext({viewport:{width,height:900}})
 await context.addInitScript(user=>sessionStorage.setItem('vita-fortis-session',JSON.stringify({user})),users[0])
 const page=await context.newPage();page.setDefaultTimeout(20000)
 let activeUser=users[0],favoriteSets={991:[101,102],992:[102]},postCount=0,reads991=0,reads992=0,documents=0
 let releasePost,postStarted,releaseStale,staleStarted,holdStale=scenario==='STALE_READ',staleCaptured=false
 const postGate=new Promise(resolve=>{releasePost=resolve}),postSignal=new Promise(resolve=>{postStarted=resolve})
 const staleGate=new Promise(resolve=>{releaseStale=resolve}),staleSignal=new Promise(resolve=>{staleStarted=resolve})
 page.on('request',request=>{if(request.resourceType()==='document')documents++})
 await context.route('**/*',route=>new URL(route.request().url()).origin===new URL(base).origin?route.continue():route.abort())
 await context.route('**/api/v1/**',async route=>{
  const path=new URL(route.request().url()).pathname,method=route.request().method();let json=[],status=200
  if(path.endsWith('/auth/csrf'))json={headerName:'X-CSRF-TOKEN',token:'fixture-local'}
  else if(path.endsWith('/me'))json=activeUser
  else if(path.endsWith('/auth/logout')){activeUser=null;status=204;json=null}
  else if(path.endsWith('/auth/login')){activeUser=users[1];json=activeUser}
  else if(/\/usuarios\/(991|992)\/favoritos$/.test(path)){
   const id=Number(path.split('/')[4]);if(id===991)reads991++;else reads992++
   json=products.filter(product=>favoriteSets[id].includes(product.id))
   if(holdStale&&!staleCaptured&&new URL(page.url()).pathname==='/favoritos'){staleCaptured=true;staleStarted();await staleGate}
  }
  else if(/\/usuarios\/(991|992)\/favoritos\/232$/.test(path)&&method==='POST'){
   const id=Number(path.split('/')[4]);postCount++;postStarted();await postGate
   if(scenario==='FAILURE'){status=400;json={mensagem:'Falha controlada da mutação'}}else{favoriteSets[id]=[...favoriteSets[id],232];json=products[2]}
  }
  else if(path.includes('/carrinhos/'))json={carrinhoId:1,usuarioId:activeUser?.id,carrinhoItens:[],total:0}
  else if(path.endsWith('/produtos/232'))json=products[2]
  else if(path.endsWith('/produtos'))json={content:products,totalElements:3,totalPages:1,first:true,last:true,number:0}
  else if(path.endsWith('/loja'))json={nome:'Loja fixture'}
  return status===204?route.fulfill({status}):route.fulfill({status,json})
 })
 const nav=async name=>{if(width===390)await page.getByRole('button',{name:'Abrir menu',exact:true}).click();await page.locator('#main-navigation').getByRole('link',{name,exact:true}).click()}
 await page.goto(base+(scenario==='DETAIL'?'/produto/232':'/catalogo'))
 if(scenario==='DETAIL')await page.getByRole('button',{name:'Favoritar',exact:true}).click()
 else await page.getByRole('button',{name:'Favoritar Kit QA navegação',exact:true}).click()
 await postSignal
 if(scenario==='SWITCH_ACCOUNT'){
  if(width===390)await page.getByRole('button',{name:'Abrir menu',exact:true}).click()
  await page.getByRole('button',{name:'Sair',exact:true}).click()
  await page.getByRole('link',{name:'Entrar',exact:true}).first().click()
  await page.getByLabel('E-mail',{exact:true}).fill(users[1].email);await page.locator('[name=senha]').fill('FixtureLocal!2026#ABC')
  await page.locator('form').getByRole('button',{name:'Entrar',exact:true}).click();await page.waitForURL(url=>url.pathname!=='/entrar')
 }
 await nav('Meus favoritos');await page.waitForURL(url=>url.pathname==='/favoritos')
 if(scenario==='STALE_READ')await staleSignal
 else await page.waitForFunction(count=>document.querySelectorAll('.product-card').length===count,scenario==='SWITCH_ACCOUNT'?1:2)
 const beforeReads=reads992
 const response=page.waitForResponse(response=>response.request().method()==='POST'&&response.url().endsWith('/favoritos/232'))
 releasePost();await response
 if(scenario==='SUCCESS'||scenario==='STALE_READ'||scenario==='DETAIL'){
  await page.getByRole('heading',{name:'Kit QA navegação',exact:true}).waitFor()
  if(scenario==='STALE_READ'){releaseStale();await page.evaluate(()=>new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve))))}
  assert.equal(await page.locator('.product-card').count(),3)
  assert.ok(reads991>=2)
 }else{
  await page.evaluate(()=>new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve))))
  assert.equal(await page.getByRole('heading',{name:'Kit QA navegação',exact:true}).count(),0)
  assert.equal(await page.locator('.product-card').count(),scenario==='SWITCH_ACCOUNT'?1:2)
  if(scenario==='SWITCH_ACCOUNT')assert.equal(reads992,beforeReads,'Conclusão de outra conta não deve atualizar a conta atual')
 }
 assert.equal(postCount,1);assert.equal(documents,1,'A atualização precisa acontecer sem reload')
 await page.screenshot({path:out+'/'+scenario.toLowerCase()+'-'+width+'.png',fullPage:true})
 results.push({width,scenario,status:'APROVADO',postCount,reads991,reads992,documents,scope:'Frontend/API fixture; POST explicitamente pendente durante navegação SPA; sem mudança externa'})
 releaseStale();await context.close()
}
await fs.writeFile(out+'/resultado.json',JSON.stringify(results,null,2));console.log(JSON.stringify(results))
}finally{await browser.close()}
