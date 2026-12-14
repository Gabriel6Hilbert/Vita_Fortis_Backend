import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright-core'

const base=process.env.QA_URL||'http://127.0.0.1:5197'
if(!/^http:\/\/(127\.0\.0\.1|localhost):/.test(base))throw new Error('Somente servidor local')
const out=process.env.QA_OUTPUT||fileURLToPath(new URL('../../output/correcoes-release-2026-12-10/frontend/logout-login',import.meta.url))
await fs.mkdir(out,{recursive:true})
const browser=await chromium.launch({channel:'chrome',headless:true})
const oldUser={id:991,nome:'Anterior fixture',email:'anterior@cliente.test',tipoUsuario:'CLIENTE',ativo:true}
const newUser={id:992,nome:'Novo fixture',email:'novo@cliente.test',tipoUsuario:'CLIENTE',ativo:true}
const results=[]
try{for(const width of [390,1440])for(const scenario of ['DELAYED_SUCCESS','FAIL_RETRY','FAIL_RELOAD_RETRY','STALE_ME']){
 const context=await browser.newContext({viewport:{width,height:900}})
 await context.addCookies([{name:'JSESSIONID',value:'old-fixture',url:base}])
 await context.addInitScript(user=>{if(!sessionStorage.getItem('logout-race-seeded')){sessionStorage.setItem('logout-race-seeded','1');sessionStorage.setItem('vita-fortis-session',JSON.stringify({user}))}},oldUser)
 const page=await context.newPage();page.setDefaultTimeout(20000)
 let serverUser=oldUser,logoutPosts=0,loginPosts=0,csrfReads=0,releaseMe,meReleased=scenario!=='STALE_ME'
 const meGate=new Promise(resolve=>{releaseMe=resolve})
 const releases=[],started=[],logoutSignals=[],logoutGates=[],logoutTokens=[]
 for(let i=0;i<2;i++){logoutSignals[i]=new Promise(resolve=>{started[i]=resolve});logoutGates[i]=new Promise(resolve=>{releases[i]=resolve})}
 const network=[]
 await context.route('**/*',route=>new URL(route.request().url()).origin===new URL(base).origin?route.continue():route.abort())
 await context.route('**/api/v1/**',async route=>{
  const request=route.request(),path=new URL(request.url()).pathname,method=request.method();network.push({method,path})
  let json=[],status=200,headers={}
  if(path.endsWith('/auth/csrf'))json={headerName:'X-CSRF-TOKEN',token:'fixture-'+(++csrfReads)}
  else if(path.endsWith('/auth/logout')){
   const index=logoutPosts++;logoutTokens.push(request.headers()['x-csrf-token']);started[index]?.();await logoutGates[index]
   if(index===0&&scenario.startsWith('FAIL')){status=503;json={mensagem:'Falha controlada do logout'}}
   else{serverUser=null;status=204;headers={'Set-Cookie':'JSESSIONID=; Path=/; Max-Age=0; SameSite=Lax'}}
  }
  else if(path.endsWith('/auth/login')){loginPosts++;serverUser=newUser;json=newUser;headers={'Set-Cookie':'JSESSIONID=new-fixture; Path=/; SameSite=Lax'}}
  else if(path.endsWith('/me')){json=serverUser;if(!meReleased)await meGate;if(!json){status=401;json={mensagem:'Sessão expirada'}}}
  else if(path.includes('/carrinhos/'))json={carrinhoItens:[],total:0}
  else if(path.endsWith('/loja'))json={nome:'Loja fixture'}
  else if(path.endsWith('/produtos'))json={content:[],totalElements:0,totalPages:0,number:0}
  return status===204?route.fulfill({status,headers}):route.fulfill({status,headers,json})
 })
 const settle=()=>page.evaluate(()=>new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve))))
 const submit=async()=>{
  await page.getByLabel('E-mail',{exact:true}).fill(newUser.email)
  await page.locator('[name=senha]').fill('fixture-existing-login')
  await page.locator('form').getByRole('button',{name:'Entrar',exact:true}).click()
 }
 try{
  await page.goto(base+'/conta')
  if(width===390)await page.getByRole('button',{name:'Abrir menu',exact:true}).click()
  await page.locator('#main-navigation').getByRole('button',{name:'Sair',exact:true}).click()
  await logoutSignals[0]
  assert.equal(await page.evaluate(()=>sessionStorage.getItem('vita-fortis-session')),null)
  await page.getByRole('link',{name:'Entrar',exact:true}).first().click()
  await submit();await settle()
  assert.equal(loginPosts,0,'POST login deve aguardar resposta do logout')
  assert.equal(await page.locator('.auth-card form').getAttribute('aria-busy'),'true')
  releases[0]()
  if(scenario.startsWith('FAIL')){
   await page.getByRole('alert').filter({hasText:'Não foi possível confirmar a saída da sessão anterior.'}).waitFor()
   assert.equal(loginPosts,0,'Falha de logout não pode enviar login')
   assert.equal(await page.evaluate(()=>sessionStorage.getItem('vita-fortis-logout-unconfirmed')),'1')
   await page.screenshot({path:out+'/'+scenario.toLowerCase()+'-bloqueado-'+width+'.png',fullPage:true})
   if(scenario==='FAIL_RELOAD_RETRY'){
    await page.reload();await page.getByRole('heading',{name:'Boas-vindas de volta',exact:true}).waitFor()
    assert.equal(await page.evaluate(()=>sessionStorage.getItem('vita-fortis-logout-unconfirmed')),'1')
    assert.equal(loginPosts,0,'Recarga não pode ignorar saída não confirmada')
   }
   await submit();await logoutSignals[1];await settle()
   assert.equal(loginPosts,0,'Retry precisa confirmar logout antes do novo POST login')
   assert.equal(logoutPosts,2);assert.notEqual(logoutTokens[0],logoutTokens[1],'Retry deve obter CSRF novo')
   releases[1]()
  }
  await page.waitForURL(url=>url.pathname==='/')
  await page.getByRole('link',{name:'Minha conta',exact:true}).waitFor()
  if(scenario==='STALE_ME'){meReleased=true;releaseMe();await settle()}
  const stored=await page.evaluate(()=>JSON.parse(sessionStorage.getItem('vita-fortis-session'))?.user?.id)
  assert.equal(stored,newUser.id,'Resposta antiga de /me não pode reinstalar conta anterior')
  const me=await page.evaluate(async()=>{const {api}=await import('/src/services/api.ts');return {id:(await api.me()).id}})
  assert.equal(me.id,newUser.id);assert.equal(serverUser.id,newUser.id);assert.equal(loginPosts,1)
  assert.equal(await page.evaluate(()=>sessionStorage.getItem('vita-fortis-logout-unconfirmed')),null)
  const cookie=(await context.cookies(base)).find(cookie=>cookie.name==='JSESSIONID');assert.equal(cookie?.value,'new-fixture')
  await page.getByRole('link',{name:'Minha conta',exact:true}).click()
  await page.getByRole('heading',{name:'Olá, Novo.',exact:true}).waitFor()
  await page.reload();await page.getByRole('heading',{name:'Olá, Novo.',exact:true}).waitFor();await settle()
  assert.equal(await page.evaluate(()=>JSON.parse(sessionStorage.getItem('vita-fortis-session'))?.user?.id),newUser.id)
  await page.screenshot({path:out+'/'+scenario.toLowerCase()+'-recuperado-'+width+'.png',fullPage:true})
  results.push({scenario,width,status:'APROVADO',logoutPosts,loginPosts,csrfReads,oldMeIgnored:scenario==='STALE_ME',checks:['nenhum POSTlogin enquanto logout pendente','saída sem confirmação bloqueia login','retry e CSRFnovo quando falha','marcador persiste na recarga quando falha','cookie/sessão/GETme pertencem à nova conta','navegação e recarga da conta funcionam'],network,scope:'ClienteHTTP e UI reais com APIfixture; nenhuma conta, senha ou mensagem externa alterada'})
 }finally{meReleased=true;releaseMe();releases.forEach(release=>release());await context.close()}
}
await fs.writeFile(out+'/resultado.json',JSON.stringify(results,null,2));console.log(JSON.stringify(results.map(({scenario,width,status,logoutPosts,loginPosts})=>({scenario,width,status,logoutPosts,loginPosts}))))
}finally{await browser.close()}
