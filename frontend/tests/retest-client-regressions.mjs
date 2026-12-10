import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright-core'

const base=process.env.QA_URL||'http://127.0.0.1:5197'
if(!/^http:\/\/(127\.0\.0\.1|localhost):/.test(base))throw new Error('Somente servidor local')
const out=fileURLToPath(new URL('../../output/correcoes-release-2026-12-10/frontend',import.meta.url))
await fs.mkdir(out,{recursive:true})
const browser=await chromium.launch({channel:'chrome',headless:true})
const products=[101,102].map(id=>({id,codigo:'FIXTURE-'+id,nome:'Produto local '+id,ativo:true,preco:20,precoFinal:20,quantidadeEstoque:5,categoria:'PROTEINAS',marca:'Fixture',atributos:{},descricao:'Produto exclusivo do teste visual.'}))
const user={id:991,nome:'Cliente fixture',email:'fixture@cliente.test',tipoUsuario:'CLIENTE',ativo:true}
const results=[]
async function contrast(locator){return locator.evaluate(element=>{
 const style=getComputedStyle(element);let surface=element;let background='rgba(0, 0, 0, 0)';let image='none'
 while(surface){const css=getComputedStyle(surface);if(css.backgroundColor!=='rgba(0, 0, 0, 0)'){background=css.backgroundColor;image=css.backgroundImage;break}surface=surface.parentElement}
 const luminance=color=>{const values=(color.match(/[\d.]+/g)||[]).slice(0,3).map(Number).map(value=>{value/=255;return value<=.04045?value/12.92:((value+.055)/1.055)**2.4});return .2126*values[0]+.7152*values[1]+.0722*values[2]}
 const a=luminance(style.color),b=luminance(background)
 return {color:style.color,background,image,ratio:(Math.max(a,b)+.05)/(Math.min(a,b)+.05)}
})}
try{for(const width of [390,360,430,1440]){
 const context=await browser.newContext({viewport:{width,height:width===1440?1000:844}})
 await context.route('**/*',route=>new URL(route.request().url()).origin===new URL(base).origin?route.continue():route.abort())
 let favoriteProducts=[...products],failRead=false,failRemoval=false,deleteCount=0
 await context.route('**/api/v1/**',async route=>{
  const url=new URL(route.request().url()),path=url.pathname,method=route.request().method();let status=200,json=[]
  if(path.endsWith('/auth/csrf'))json={headerName:'X-CSRF-TOKEN',token:'fixture-local'}
  else if(path.endsWith('/me'))json=user
  else if(path.endsWith('/loja'))json={nome:'Loja fixture'}
  else if(path.endsWith('/carrinhos/991'))json={carrinhoId:991,usuarioId:991,carrinhoItens:[],total:0}
  else if(path.endsWith('/usuarios/991/favoritos')){if(failRead){status=503;json={mensagem:'Falha controlada'}}else json=favoriteProducts}
  else if(path.includes('/usuarios/991/favoritos/')&&method==='DELETE'){
   deleteCount++;await new Promise(resolve=>setTimeout(resolve,120))
   if(failRemoval){status=503;json={mensagem:'Falha controlada'}}else favoriteProducts=favoriteProducts.filter(product=>product.id!==Number(path.split('/').at(-1)))
  }
  else if(path.endsWith('/produtos/101')||path.endsWith('/produtos/102'))json=products.find(product=>product.id===Number(path.split('/').at(-1)))
  else if(path.endsWith('/avaliacoes'))json=[{id:1,usuarioNome:'Cliente fixture',nota:5,comentario:'Comentário de avaliação apenas local.'}]
  else if(path.endsWith('/produtos'))json={content:[],totalElements:0,totalPages:0,number:0,first:true,last:true}
  return route.fulfill({status,json})
 })
 const page=await context.newPage();page.setDefaultTimeout(20000)
 await page.goto(base+'/catalogo?busca=vazio-fixture')
 const empty=page.getByRole('heading',{name:'Nenhum produto encontrado',exact:true});await empty.waitFor()
 const emptyContrast=await contrast(empty),emptyTextContrast=await contrast(page.locator('.state p'))
 const clearContrast=await contrast(page.getByRole('button',{name:'Limpar todos',exact:true}))
 assert.ok(emptyContrast.ratio>=4.5,JSON.stringify(emptyContrast));assert.ok(emptyTextContrast.ratio>=4.5);assert.ok(clearContrast.ratio>=4.5)
 await page.screenshot({path:out+'/rt02-vazio-'+width+'.png',fullPage:true})
 if(process.env.QA_ONLY_CONTRAST==='1'){results.push({width,status:'APROVADO',scope:'Frontend com API fixture',emptyContrast,emptyTextContrast,clearContrast});await context.close();continue}
 await page.evaluate(()=>localStorage.setItem('vita-fortis-favorites','[101,102]'))
 await page.goto(base+'/favoritos');await page.locator('.product-card').nth(1).waitFor()
 await page.getByRole('button',{name:'Remover Produto local 101 dos favoritos',exact:true}).click()
 await page.waitForFunction(()=>document.querySelectorAll('.product-card').length===1)
 assert.equal(await page.getByRole('heading',{name:'Produto local 101',exact:true}).count(),0)
 await page.reload();await page.getByRole('heading',{name:'Produto local 102',exact:true}).waitFor();assert.equal(await page.locator('.product-card').count(),1)
 await page.getByRole('button',{name:'Remover Produto local 102 dos favoritos',exact:true}).click()
 await page.getByRole('heading',{name:'Nenhum favorito ainda',exact:true}).waitFor()
 const favoritesEmptyContrast=await contrast(page.getByRole('heading',{name:'Nenhum favorito ainda',exact:true}));assert.ok(favoritesEmptyContrast.ratio>=4.5)
 await page.evaluate(user=>sessionStorage.setItem('vita-fortis-session',JSON.stringify({user})),user)
 failRead=true;await page.reload();await page.getByRole('button',{name:'Tentar novamente',exact:true}).waitFor()
 failRead=false;await page.getByRole('button',{name:'Tentar novamente',exact:true}).click();await page.locator('.product-card').nth(1).waitFor()
 assert.equal(await page.getByRole('button',{name:'Tentar novamente',exact:true}).count(),0)
 failRemoval=true
 await page.getByRole('button',{name:'Remover Produto local 101 dos favoritos',exact:true}).evaluate(button=>{for(let i=0;i<5;i++)button.click()})
 await page.locator('.favorite-feedback').waitFor();assert.equal(deleteCount,1);assert.equal(await page.locator('.product-card').count(),2)
 await page.getByRole('button',{name:'Remover Produto local 101 dos favoritos',exact:true}).waitFor()
 failRemoval=false;await page.getByRole('button',{name:'Remover Produto local 101 dos favoritos',exact:true}).click()
 await page.waitForFunction(()=>document.querySelectorAll('.product-card').length===1)
 await page.reload();await page.getByRole('heading',{name:'Produto local 102',exact:true}).waitFor();assert.equal(await page.locator('.product-card').count(),1)
 await page.screenshot({path:out+'/rt03-favorito-removido-'+width+'.png',fullPage:true})
 await page.getByRole('button',{name:'Remover Produto local 102 dos favoritos',exact:true}).click()
 await page.getByRole('heading',{name:'Nenhum favorito ainda',exact:true}).waitFor()
 await page.goto(base+'/produto/101')
 const reviews=page.locator('.product-section').filter({has:page.getByRole('heading',{name:'Avaliações',exact:true})})
 await reviews.locator('.review-grid article').waitFor()
 const reviewContrast=await contrast(reviews.getByRole('heading',{name:'Avaliações',exact:true}))
 const reviewTextContrast=await contrast(reviews.locator('.section-heading p'))
 const commentContrast=await contrast(reviews.locator('.review-grid p'))
 assert.ok(reviewContrast.ratio>=4.5,JSON.stringify(reviewContrast));assert.ok(reviewTextContrast.ratio>=4.5);assert.ok(commentContrast.ratio>=4.5)
 await reviews.scrollIntoViewIfNeeded();await page.screenshot({path:out+'/rt04-avaliacoes-'+width+'.png',fullPage:true})
 assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),true)
 results.push({width,status:'APROVADO',scope:'Frontend com API fixture; sem mutação externa',emptyContrast,emptyTextContrast,favoritesEmptyContrast,reviewContrast,reviewTextContrast,commentContrast,checks:['RT02 vazio e favoritos vazios legíveis','RT03 visitante remove card/lista/último vazio/recarga','RT03 autenticado erro de leitura e retry limpo','RT03 falha remoção preserva card e restaura coração','RT03 cliques rápidos:uma requisição','RT03 remoção confirmada/lista/recarga','RT04 título/subtítulo/comentário contraste>=4.5','sem overflow horizontal']})
 await context.close()
}
await fs.writeFile(out+(process.env.QA_ONLY_CONTRAST==='1'?'/regressoes-contraste-resultado.json':'/regressoes-resultado.json'),JSON.stringify(results,null,2));console.log(JSON.stringify(results.map(({width,status})=>({width,status}))))
}catch(error){await fs.writeFile(out+'/regressoes-falha.json',JSON.stringify({message:error.message,results},null,2));throw error}finally{await browser.close()}
