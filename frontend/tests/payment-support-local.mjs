import assert from 'node:assert/strict'
import {chromium} from 'playwright-core'

// Respostas de pagamento simuladas, sem chamadas ao PagBank.
const base=process.env.QA_URL||'http://127.0.0.1:5197'
const user={id:1,nome:'Cliente QA',email:'qa@example.test',tipoUsuario:'CLIENTE'}
const order={id:7,dataPedido:'2026-12-07T12:00:00',total:100,subtotal:100,desconto:0,frete:0,itens:[],status:'PENDENTE',statusPagamento:'PENDENTE',formaPagamento:'PIX',formaRecebimento:'RETIRADA',pagBankSandbox:true,pixCopiaECola:'PIX-SIMULADO-NAO-PAGAR',pixQrCodeUrl:'/assets/imagens/logo-vita-fortis-original.jpg',revisaoVersao:1}
const cart={carrinhoId:1,usuarioId:1,carrinhoItens:[{itemId:1,produtoId:1,produtoNome:'Produto QA',quantidade:1,precoUnitario:100,subtotal:100}],subtotal:100,total:100,descontos:0,versao:1,alteracoesPreco:[]}
const browser=await chromium.launch({channel:'chrome',headless:true})
try {
 for(const width of [1440,390]) {
  const page=await browser.newPage({viewport:{width,height:900}})
  let mode='PAGBANK_SANDBOX',channel=true,publicKey=true,created=0,keyRequests=0
  await page.addInitScript(({user})=>{
   sessionStorage.setItem('vita-fortis-session',JSON.stringify({user}))
   window.PagSeguro={encryptCard:()=>({hasErrors:false,encryptedCard:'CRIPTOGRAMA-SIMULADO'})}
  },{user})
  await page.route('**/api/v1/**',async route=>{
   const request=route.request(),path=new URL(request.url()).pathname
   let json=[]
   if(path.endsWith('/me'))json=user
   else if(path.endsWith('/auth/csrf'))json={headerName:'X-CSRF-TOKEN',token:'simulado'}
   else if(path.endsWith('/configuracao-pagamento'))json={modo:mode}
   else if(path.endsWith('/cartao-sandbox')){keyRequests++;json=publicKey?{chavePublica:'CHAVE-SIMULADA'}:{}}
   else if(path.endsWith('/revisao'))json=order
   else if(path.endsWith('/pedidos')&&request.method()==='POST'){
    const body=request.postDataJSON();assert.equal(body.cartaoCriptografado,'CRIPTOGRAMA-SIMULADO')
    assert.equal(JSON.stringify(body).includes('4111111111111111'),false)
    created++;json={...order,formaPagamento:'CARTAO'}
   }
   else if(path.includes('/carrinhos/'))json=cart
   else if(path.endsWith('/pedidos/usuario/1'))json=[order]
   else if(path.endsWith('/pedidos/7'))json={...order,historicoStatus:[]}
   else if(path.endsWith('/atendimento/pedidos'))json=[{...order,nomeCliente:'Cliente QA'}]
   else if(path.endsWith('/atendimento'))json={whatsapp:channel?'5511999990000':'',whatsappAtivo:channel,telefoneAtivo:false,emailAtivo:false,mensagem:''}
   return route.fulfill({json})
  })
  await page.goto(base+'/sacola')
  await page.getByText('PagBank sandbox — pagamentos de teste',{exact:true}).waitFor()
  await page.getByLabel(/^Pagamento/).selectOption('CARTAO')
  await page.getByRole('button',{name:/Revisar pedido/}).click()
  await page.getByText('Use apenas cartão fictício do sandbox',{exact:true}).waitFor()
  assert.equal(keyRequests,1)
  for(const [name,value] of Object.entries({cardHolder:'CLIENTE QA',cardNumber:'4111111111111111',cardMonth:'12',cardYear:'2030',cardCode:'123'})) await page.locator(`[name="${name}"]`).fill(value)
  await page.getByRole('button',{name:/Confirmar pedido/}).click()
  await page.waitForURL('**/pedidos?novo=7')
  assert.equal(created,1)
  await page.reload()
  await page.getByLabel('Pix copia e cola').waitFor()
  assert.equal(await page.getByLabel('Pix copia e cola').inputValue(),'PIX-SIMULADO-NAO-PAGAR')
  await page.getByRole('button',{name:'Ver detalhes do pedido #7'}).click()
  await page.getByRole('dialog').getByRole('link',{name:'Preciso de ajuda'}).click()
  await page.getByRole('button',{name:/Cancelamentos Cancelamento/}).click()
  await page.getByLabel('Motivo do atendimento').selectOption('Cancelamento de pedido')
  await page.getByRole('button',{name:'Revisar mensagem'}).click()
  let url=new URL(await page.getByRole('link',{name:'Abrir no WhatsApp'}).getAttribute('href'))
  assert.equal(url.hostname,'wa.me');assert.match(url.searchParams.get('text'),/Pedido: #7/)
  await page.getByRole('button',{name:/Pagamentos Cobranças/}).click()
  await page.getByLabel('Motivo do atendimento').selectOption('Pagamento descontado, mas pedido não aprovado')
  await page.getByRole('button',{name:'Revisar mensagem'}).click()
  url=new URL(await page.getByRole('link',{name:'Abrir no WhatsApp'}).getAttribute('href'))
  assert.match(url.searchParams.get('text'),/Status do pagamento: Pendente/)
  assert.doesNotMatch(url.searchParams.get('text'),/Estornado/)
  await page.getByLabel('Vincular pedido').selectOption('')
  await page.getByRole('button',{name:'Revisar mensagem'}).click()
  assert.doesNotMatch(new URL(await page.getByRole('link',{name:'Abrir no WhatsApp'}).getAttribute('href')).searchParams.get('text'),/Pedido: #/)
  assert.equal(created,1,'SAC não cria nem cancela pedidos')
  channel=false
  await page.reload()
  await page.getByText(/Nenhum canal de contato está disponível/).waitFor()
  assert.equal(await page.locator('a[href^="tel:"],a[href^="mailto:"],a[href^="https://wa.me/"]').count(),0)
  mode='LOCAL_SIMULADO'
  await page.goto(base+'/sacola');await page.getByText('Pagamento local simulado',{exact:true}).waitFor()
  await page.getByLabel(/^Pagamento/).selectOption('CARTAO')
  await page.getByRole('button',{name:/Revisar pedido/}).click()
  await page.getByRole('button',{name:/Confirmar pedido/}).waitFor()
  assert.equal(await page.locator('[name="cardNumber"]').count(),0)
  publicKey=false;mode='PAGBANK_SANDBOX'
  await page.reload();await page.getByLabel(/^Pagamento/).selectOption('CARTAO')
  await page.getByRole('button',{name:/Revisar pedido/}).click()
  await page.getByText(/Chave pública do sandbox indisponível/).waitFor()
  assert.equal(created,1)
  mode='INDISPONIVEL'
  await page.reload();await page.getByRole('button',{name:/Revisar pedido/}).click()
  await page.locator('p.summary-message').filter({hasText:'O serviço de pagamento está indisponível'}).waitFor()
  assert.equal(created,1)
  console.log(`PASSOU checkout sandbox/local/indisponível, Pix após reload e SAC contextual ${width}px (simulados, sem envio)`)
  await page.close()
 }
} finally {await browser.close()}
