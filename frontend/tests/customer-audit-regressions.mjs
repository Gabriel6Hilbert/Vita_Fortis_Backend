import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import { chromium } from 'playwright-core'

const base=process.env.QA_URL||'http://127.0.0.1:5197'
if(!/^http:\/\/(127\.0\.0\.1|localhost):/.test(base))throw new Error('Somente servidor local')
const out='../output/auditoria-cliente-2026-12-09/correcoes/frontend'
await fs.mkdir(out,{recursive:true})
const browser=await chromium.launch({channel:'chrome',headless:true})
const product={id:991,nome:'Produto de teste local',ativo:true,preco:20,precoFinal:20,quantidadeEstoque:2,categoria:'CARBOIDRATROS',marca:'QA',atributos:{}}
const results=[]
try{for(const width of [390,360,430,1440]){
 const context=await browser.newContext({viewport:{width,height:900}})
 await context.route('**/*',route=>new URL(route.request().url()).origin===new URL(base).origin?route.continue():route.abort())
 await context.route('**/api/v1/**',route=>{const path=new URL(route.request().url()).pathname;let json=[];let status=200;
 if(path.endsWith('/auth/csrf'))json={headerName:'X-CSRF-TOKEN',token:'local-only'};
 else if(path.endsWith('/auth/login')){status=403;json={}}
 else if(path.endsWith('/atendimento'))json={whatsapp:'5500000000000',whatsappAtivo:true};
 else if(path.endsWith('/loja'))json={nome:'Loja local'};
 else if(path.endsWith('/produtos/991'))json=product;
 else if(path.endsWith('/produtos'))json={content:[],totalElements:0,totalPages:0,number:0,first:true,last:true};
 return route.fulfill({status,json})})
 const page=await context.newPage();page.setDefaultTimeout(15000)
 await page.goto(base+'/produto/991')
 await page.getByRole('button',{name:'Aumentar quantidade',exact:true}).waitFor()
 await page.getByRole('button',{name:'Adicionar à sacola',exact:true}).click()
 await page.locator('.purchase-status').filter({hasText:'Produto adicionado'}).waitFor()
 await page.goto(base+'/sacola')
 await page.getByText('Entre na sua conta para verificar as opções de pagamento.').waitFor()
 assert.equal(await page.locator('.whatsapp-float').count(),0)
 await page.getByRole('button',{name:'Aumentar quantidade',exact:true}).click()
 await page.waitForFunction(()=>document.querySelector('.quantity span')?.textContent==='2')
 await page.getByRole('button',{name:'Aumentar quantidade',exact:true}).click()
 await page.getByRole('status').filter({hasText:'Estoque disponível: 2'}).waitFor()
 assert.equal(await page.locator('.quantity span').textContent(),'2')
 await page.reload();assert.equal(await page.locator('.quantity span').textContent(),'2')
 await page.screenshot({path:out+'/sacola-'+width+'.png',fullPage:true})
 await page.goto(base+'/catalogo?objetivos=GANHO_DE_MASSA')
 await page.getByText('Ainda não há produtos associados a este objetivo.',{exact:false}).waitFor()
 await page.getByRole('button',{name:'Explorar catálogo completo'}).click()
 assert.equal(new URL(page.url()).search,'')
 const validation=await page.evaluate(async()=>{const {hasSensitiveText}=await import('/src/data/support.ts');const {validateAddress,validatePhone}=await import('/src/utils/customerValidation.ts');const invalid=(fn)=>{try{fn();return false}catch{return true}};const address={cep:'30140071',uf:'MG',numero:'12A'};return {legitimate:['Recebi embalagem de 900 g','Cliente 0912','Pedido 2026'].every(v=>!hasSensitiveText(v)),sensitive:['CVV: 123','senha: segredo','123.456.789-09','4111111111111111'].every(hasSensitiveText),address:[{...address,cep:'00000000'},{...address,uf:'XX'},{...address,numero:'-1'}].every(v=>invalid(()=>validateAddress(v))),phone:invalid(()=>validatePhone('abc')),validPhone:!invalid(()=>validatePhone('(31) 99999-9999')),validAddress:!invalid(()=>validateAddress(address))}})
 assert.ok(Object.values(validation).every(Boolean),JSON.stringify(validation))
 await page.goto(base+'/entrar');await page.getByLabel('E-mail',{exact:true}).fill('cliente@teste.local');await page.locator('[name=senha]').fill('inválida');await page.locator('form').getByRole('button',{name:'Entrar',exact:true}).click();await page.getByRole('alert').filter({hasText:'E-mail ou senha inválidos.'}).waitFor()
 results.push({width,status:'APROVADO',tests:['estoque anônimo','persistência e recarga','orientação visitante','WhatsApp checkout','nomes quantidade','objetivo vazio e recuperação','SAC medidas/documentos','endereço/telefone frontend','copy login'],scope:'Frontend com API simulada; não comprova integração Spring ou PagBank'})
 await context.close()
}
const context=await browser.newContext({viewport:{width:390,height:900}})
const user={id:991,nome:'Cliente Local',email:'local@teste.local',tipoUsuario:'CLIENTE',ativo:true}
let cart={carrinhoId:991,usuarioId:991,carrinhoItens:[],subtotal:0,descontos:0,total:0,versao:1}
let transfers=0,couponRequests=0
let order={id:991,usuarioId:991,dataPedido:'2026-12-09T12:00:00',itens:[],status:'AGUARDANDO_PAGAMENTO',statusPagamento:'PENDENTE',formaPagamento:'PIX',formaRecebimento:'RETIRADA',total:40,pagBankSandbox:true,pixCopiaECola:'PIX-FIXTURE-SEM-VALOR',pixExpiraEm:'2026-12-09T13:00:00'}
await context.route('**/*',route=>new URL(route.request().url()).origin===new URL(base).origin?route.continue():route.abort())
await context.route('**/api/v1/**',async route=>{
 const path=new URL(route.request().url()).pathname;const method=route.request().method();let json=[],status=200
 if(path.endsWith('/auth/csrf'))json={headerName:'X-CSRF-TOKEN',token:'local-only'}
 else if(path.endsWith('/me'))json=user
 else if(path.endsWith('/privacidade/solicitacoes'))json=[{id:991,protocolo:'PROTOCOLO-LOCAL-991',tipo:'ACESSO',criadaEm:'2026-12-09T12:00:00',status:'ABERTA'}]
 else if(path.endsWith('/produtos/991'))json=product
 else if(path.endsWith('/configuracao-pagamento'))json={modo:'LOCAL_SIMULADO'}
 else if(path.endsWith('/pedidos/usuario/991'))json=[order]
 else if(path.endsWith('/conciliar')){order={...order,statusPagamento:'APROVADO'};json=order}
 else if(path.includes('/transferencia')){transfers++;const body=route.request().postDataJSON();if(body.quantidade>2){status=400;json={mensagem:'Estoque insuficiente.'}}else{cart={...cart,carrinhoItens:[{itemId:991,produtoId:991,produtoNome:product.nome,quantidade:body.quantidade,precoUnitario:20,subtotal:body.quantidade*20}],subtotal:body.quantidade*20,total:body.quantidade*20};json=cart}}
 else if(path.includes('/cupom')){couponRequests++;cart={...cart,cupomId:method==='DELETE'?undefined:7,descontos:method==='DELETE'?0:4,total:method==='DELETE'?40:36};json=cart}
 else if(path.endsWith('/carrinhos/991'))json=cart
 return route.fulfill({status,json})
})
await context.addInitScript(({user,product})=>{if(!sessionStorage.getItem('audit-seeded')){sessionStorage.setItem('audit-seeded','1');sessionStorage.setItem('vita-fortis-session',JSON.stringify({user}));sessionStorage.setItem('vita-fortis-guest-cart',JSON.stringify([{itemId:-991,produtoId:991,produtoNome:product.nome,quantidade:3,precoUnitario:20,subtotal:60}]))}},{user,product})
const page=await context.newPage();page.setDefaultTimeout(15000)
await page.goto(base+'/sacola')
await page.getByRole('alert').filter({hasText:'Itens preservados'}).waitFor()
await page.reload();await page.getByRole('alert').filter({hasText:'Itens preservados'}).waitFor()
await page.getByRole('button',{name:'Corrigir quantidade de Produto de teste local'}).click()
await page.getByRole('alert').filter({hasText:'2 unidade(s)'}).waitFor()
await page.getByRole('button',{name:'Tentar transferência novamente'}).click()
await page.locator('.cart-item').waitFor()
assert.equal(cart.carrinhoItens[0].quantidade,2)
assert.equal(await page.evaluate(()=>JSON.parse(sessionStorage.getItem('vita-fortis-guest-cart')).length),0)
await page.getByRole('button',{name:'Aplicar',exact:true}).click()
await page.getByRole('status').filter({hasText:'Informe um código de cupom'}).waitFor()
assert.equal(couponRequests,0)
await page.getByPlaceholder('Digite o código').fill('LOCAL')
await page.getByRole('button',{name:'Aplicar',exact:true}).click()
await page.getByRole('button',{name:'Remover cupom',exact:true}).click()
await page.getByRole('status').filter({hasText:'Cupom removido'}).waitFor()
assert.equal(cart.total,40);assert.equal(cart.descontos,0);assert.equal(couponRequests,2)
await page.screenshot({path:out+'/transferencia-cupom-390.png',fullPage:true})
await page.goto(base+'/pedidos')
await page.getByText('Vencimento do Pix:',{exact:false}).waitFor()
await page.evaluate(()=>Object.defineProperty(navigator,'clipboard',{configurable:true,value:{writeText:async value=>{window.copiedPix=value}}}))
await page.getByRole('button',{name:'Copiar código Pix'}).click()
await page.getByRole('status').filter({hasText:'Código Pix copiado.'}).waitFor()
assert.equal(await page.evaluate(()=>window.copiedPix),'PIX-FIXTURE-SEM-VALOR')
await page.evaluate(()=>Object.defineProperty(navigator,'clipboard',{configurable:true,value:{writeText:async()=>{throw new Error('Negado')}}}))
await page.getByRole('button',{name:'Copiar código Pix'}).click()
await page.getByRole('status').filter({hasText:'copie manualmente'}).waitFor()
await page.getByRole('button',{name:'Consultar pagamento de teste'}).click()
await page.getByText('Pagamento Aprovado',{exact:false}).waitFor()
assert.equal(await page.getByRole('button',{name:'Copiar código Pix'}).count(),0)
assert.equal(await page.getByRole('button',{name:'Consultar pagamento de teste'}).count(),1)
results.push({width:390,status:'APROVADO',tests:['Pix fixture vencimento','cópia clipboard e fallback','conciliação fixture aprovado','consulta pós aprovação'],scope:'Resposta simulada; não comprova Pix ou provedor real'})
await page.goto(base+'/conta')
const protocol=page.getByText('PROTOCOLO-LOCAL-991',{exact:true})
await protocol.waitFor()
const colorBefore=await protocol.evaluate(element=>getComputedStyle(element).color)
await page.getByRole('button',{name:'Salvar perfil',exact:true}).click()
await page.getByText('Perfil atualizado.',{exact:true}).waitFor()
assert.equal(await protocol.evaluate(element=>getComputedStyle(element).color),colorBefore)
assert.equal(colorBefore,'rgb(11, 11, 10)')
await page.getByRole('button',{name:'Novo endereço',exact:true}).click()
await page.getByRole('button',{name:'Fechar endereço',exact:true}).waitFor()
await page.keyboard.press('Escape')
assert.equal(await page.evaluate(()=>document.activeElement.textContent.trim()),'Novo endereço')
results.push({width:390,status:'APROVADO',tests:['contraste protocolo preservado após sucesso','modal endereço nome de fechamento e retorno foco'],scope:'Frontend com API simulada'})
results.push({width:390,status:'APROVADO',tests:['transferência rejeitada preservada com conta vazia','recarga após falha','corrigir quantidade e recuperar transferência','cupom vazio sem HTTP','remoção e totais'],transfers,scope:'Frontend com API simulada'})
await context.close()
await fs.writeFile(out+'/resultado.json',JSON.stringify(results,null,2));console.log(JSON.stringify(results))
}finally{await browser.close()}
