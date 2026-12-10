import { ArrowRight, Minus, Plus, Trash2 } from "lucide-react";
import { FormEvent, useEffect, useRef, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../app/AuthContext";
import { useCart } from "../app/CartContext";
import { Empty, ErrorState, Loading } from "../components/States";
import { ApiError, api, type OrderInput } from "../services/api";
import type { Address, AddressInput, Order } from "../types/api";
import { UFS, validateAddress } from "../utils/customerValidation";
import { money } from "../utils/format";
import { encryptSandboxCard } from "../services/pagbank";
import { paymentConfig, type PaymentMode } from "../services/payment";

const emptyAddress: AddressInput = {
  apelido: "Casa",
  cep: "",
  logradouro: "",
  numero: "",
  complemento: "",
  bairro: "",
  cidade: "",
  uf: "",
  principal: true,
};


export function CartPage() {
  const cepRequest=useRef(0);
  const cardFields = useRef<HTMLFieldSetElement>(null);
  const removalDialog = useRef<HTMLDialogElement>(null);
  const [removal, setRemoval] = useState<{ message: string; confirm: () => void } | null>(null);
  const requestRemoval = (message: string, confirm: () => void) => {
    setRemoval({ message, confirm });
    removalDialog.current?.showModal();
  };
  const { user } = useAuth();
  const {
    cart,
    loading,
    error: cartError,
    total,
    update,
    remove,
    clear,
    refresh,
    pendingGuest, retryTransfer, correctGuest, discardGuest,
  } = useCart();
  const [couponBusy,setCouponBusy]=useState(false);
  const [coupon, setCoupon] = useState("");
  const [message, setMessage] = useState("");
  const [ordering, setOrdering] = useState(false);
  const [clearing, setClearing] = useState(false);
  const [reviewing, setReviewing] = useState(false);
  const [quote, setQuote] = useState<Order | null>(null);
  const [reviewedInput, setReviewedInput] = useState<OrderInput | null>(null);
  const [receiving, setReceiving] = useState<"RETIRADA" | "ENTREGA">(
    "RETIRADA",
  );
  const [payment, setPayment] = useState("PIX");
  const [pagBankPublicKey, setPagBankPublicKey] = useState<string>();
  const [paymentMode, setPaymentMode] = useState<PaymentMode>();
  const [paymentConfigError, setPaymentConfigError] = useState('');
  const [addressError, setAddressError] = useState("");
  const [addressReload, setAddressReload] = useState(0);
  const [confirmationUncertain, setConfirmationUncertain] = useState(false);
  const [addresses, setAddresses] = useState<Address[]>([]);
  const [addressId, setAddressId] = useState<number | undefined>();
  const [newAddress, setNewAddress] = useState<AddressInput>(emptyAddress);
  const [cepChecked,setCepChecked]=useState('');
  const [cepUnavailable,setCepUnavailable]=useState(false);
  const [cepManual,setCepManual]=useState(false);
  const [cepBusy,setCepBusy]=useState(false);
  const [cepInvalid,setCepInvalid]=useState(false);
  const [cepStatus,setCepStatus]=useState('');
  const navigate = useNavigate();

  useEffect(() => {
    if (!user) return;
    let current = true;
    paymentConfig().then(config => { if (current) setPaymentMode(config.modo); })
      .catch(() => { if (current) setPaymentConfigError('Não foi possível verificar o ambiente de pagamento. Recarregue a página para tentar novamente.'); });
    return () => { current = false; };
  }, [user]);

  useEffect(() => {
    if (!user) return;
    let active = true;
    setAddressError("");
    api
      .addresses(user.id)
      .then((items) => {
        if (!active) return;
        setAddresses(items);
        setAddressId(items.find((item) => item.principal)?.id ?? items[0]?.id);
      })
      .catch(error => {
        if (active) setAddressError(error instanceof Error ? error.message : "Não foi possível carregar seus endereços.");
      });
    return () => { active = false; };
  }, [user, addressReload]);

  useEffect(() => {
    setReviewing(false);
    setQuote(null);
    setReviewedInput(null);
  }, [cart, user?.id]);

  useEffect(() => {
    if (cart?.precoAlterado) setMessage("O preço de um ou mais produtos foi atualizado. Revise os novos valores antes de confirmar.");
  }, [cart?.versao, cart?.precoAlterado]);

  if (loading && !cart)
    return (
      <div className="page container">
        <Loading />
      </div>
    );
  if (cartError && !cart)
    return (
      <div className="page container">
        <ErrorState message={cartError} retry={refresh} />
      </div>
    );
  const pendingPanel = pendingGuest.length > 0 && <section className="review-alert" role="alert"><strong>Itens preservados da sacola de visitante</strong><p>{cartError || "Confira os itens que ainda não foram transferidos."}</p>{pendingGuest.map(item=><div key={item.itemId}><span>{item.produtoNome} — {item.quantidade} unidade(s)</span><button type="button" disabled={loading} onClick={()=>void correctGuest(item.itemId,Math.max(1,item.quantidade-1)).catch(error=>setMessage(error.message))}>Corrigir quantidade de {item.produtoNome}</button><button type="button" disabled={loading} onClick={()=>discardGuest(item.itemId)}>Remover item preservado</button></div>)}<button type="button" className="button secondary" disabled={loading} onClick={()=>void retryTransfer()}>Tentar transferência novamente</button>{message&&<p>{message}</p>}</section>;
  if (!cart?.carrinhoItens.length)
    return (
      <div className="page container">
        {pendingPanel}
        <Empty
          title="Sua sacola está vazia"
          text="Explore o catálogo para encontrar produtos para seu objetivo."
        />
        <div className="center">
          <Link className="button primary" to="/catalogo">
            Explorar produtos
          </Link>
        </div>
      </div>
    );

  const finish = async (event: FormEvent) => {
    event.preventDefault();
    if (!user) { navigate('/entrar', { state: { from: '/sacola' } }); return; }
    if (ordering) return;
    setOrdering(true);
    setMessage("");
    setConfirmationUncertain(false);
    const confirming = Boolean(reviewing && quote && reviewedInput);
    try {
      if (!paymentMode || paymentMode === 'INDISPONIVEL') throw new Error(paymentConfigError || 'O serviço de pagamento está indisponível. Tente novamente mais tarde.');
      let selectedAddressId = addressId;
      if (receiving === "ENTREGA" && !selectedAddressId) {
        validateAddress(newAddress);
        if(cepBusy)throw new Error("Aguarde a consulta do CEP.");
        const checked=cepChecked===newAddress.cep;
        const postal=checked?(cepInvalid?'INVALID':cepUnavailable?'UNAVAILABLE':'FOUND'):await lookupCep();
        if(postal==='INVALID'||!postal)throw new Error("CEP não encontrado. Confira o CEP antes de continuar.");
        if(postal==='UNAVAILABLE'&&!cepManual)throw new Error("Consulta de CEP indisponível. Confira o endereço e marque a confirmação manual antes de continuar.");
        if(cepInvalid)throw new Error("CEP não encontrado. Confira o CEP antes de continuar.");
        const address = await api.createAddress(user.id, newAddress);
        selectedAddressId = address.id;
        setAddresses((current) => [...current, address]);
        setAddressId(address.id);
      }
      const input: OrderInput = {
        usuarioId: user.id,
        itens: cart.carrinhoItens.map((item) => ({
          produtoId: item.produtoId,
          quantidade: item.quantidade,
        })),
        cupomId: cart.cupomId,
        formaRecebimento: receiving,
        enderecoId: receiving === "ENTREGA" ? selectedAddressId : undefined,
        formaPagamento: payment,
      };
      if (!reviewing || !quote || !reviewedInput) {
        if (input.formaPagamento === "CARTAO" && paymentMode === 'PAGBANK_SANDBOX') {
          const config = await api.sandboxCardConfig();
          if (!config.chavePublica) throw new Error('Chave pública do sandbox indisponível. Nenhum pagamento foi iniciado.');
          setPagBankPublicKey(config.chavePublica);
        }
        const result = await api.reviewOrder(input);
        setReviewedInput({ ...input, revisaoVersao: result.revisaoVersao });
        setQuote(result);
        if (selectedAddressId) setAddressId(selectedAddressId);
        setReviewing(true);
        setMessage(result.precoAlterado
          ? "O preço de um ou mais produtos foi atualizado. Confira novamente todos os valores."
          : "Confira o frete, o prazo e o total calculados antes de confirmar.");
        return;
      }
      if (quote.revisaoVersao == null) throw new Error("A revisão venceu. Revise o pedido novamente.");
      if (reviewedInput.formaPagamento === 'CARTAO' && paymentMode === 'PAGBANK_SANDBOX' && (!pagBankPublicKey || !cardFields.current)) throw new Error('O formulário de cartão do sandbox não está disponível. Revise o pedido novamente.');
      const cartaoCriptografado = pagBankPublicKey && reviewedInput.formaPagamento === "CARTAO" && cardFields.current
        ? await encryptSandboxCard(cardFields.current, pagBankPublicKey)
        : undefined;
      const order = await api.createOrder({ ...reviewedInput, revisaoVersao: quote.revisaoVersao, totalRevisado: Number(quote.total), cartaoCriptografado });
      if (order.statusPagBank === "DECLINED") {
        setReviewing(false);
        setQuote(null);
        setReviewedInput(null);
        setMessage(reviewedInput.formaPagamento === "CARTAO"
          ? "Cartão recusado. Seu pedido não foi pago. Revise a sacola para tentar novamente."
          : "Pix recusado. Seu pedido não foi pago. Revise a sacola para tentar novamente.");
        await refresh().catch(() => undefined);
        return;
      }
      // O servidor esvazia a sacola na mesma transação que cria o pedido.
      void refresh();
      navigate(`/pedidos?novo=${order.id}`, { state: { checkoutOrder: order } });
    } catch (error) {
      if (confirming && error instanceof ApiError && (error.status === 0 || error.status >= 500)) {
        setConfirmationUncertain(true);
        setMessage("Não foi possível confirmar o resultado. Confira Meus pedidos antes de tentar de novo.");
        return;
      }
      setReviewing(false);
      setQuote(null);
      setReviewedInput(null);
      setMessage(
        error instanceof Error
          ? error.message
          : "Não foi possível criar o pedido.",
      );
      await refresh().catch(() => undefined);
    } finally {
      setOrdering(false);
    }
  };

  const applyCoupon = async () => {
    if (!user) { setMessage('Entre na sua conta para aplicar um cupom.'); return; }
    if (!coupon.trim()) { setMessage('Informe um código de cupom ou use Remover cupom.'); return; }
    if (couponBusy) return;
    setCouponBusy(true);
    try {
      await api.applyCoupon(user.id, coupon.trim());
      await refresh();
      setMessage("Cupom aplicado.");
    } catch (error) {
      setMessage(error instanceof Error ? error.message : "Cupom inválido.");
    } finally { setCouponBusy(false); }
  };

  const clearCart = async () => {
    setClearing(true);
    setMessage("");
    try {
      await clear();
    } catch (error) {
      setMessage(
        error instanceof Error
          ? error.message
          : "Não foi possível limpar a sacola.",
      );
    } finally {
      setClearing(false);
    }
  };

  const field = (key: keyof AddressInput, value: string) => {
    if(key==='cep'){cepRequest.current+=1;setCepBusy(false);setCepInvalid(false);setCepUnavailable(false);setCepManual(false);setCepChecked('');setCepStatus('');}
    setNewAddress((current) => ({ ...current, [key]: value }));
  };
  const changeCart = async (action: () => Promise<void>) => {
    setReviewing(false); setQuote(null); setReviewedInput(null);
    try { await action(); } catch (error) { setMessage(error instanceof Error ? error.message : 'Não foi possível atualizar a sacola.'); }
  };
  const lookupCep=async()=>{
    const cep=newAddress.cep.replace(/\D/g,'');const version=++cepRequest.current;
    if(!/^\d{8}$/.test(cep)||/^(\d)\1{7}$/.test(cep)){setCepInvalid(true);setCepStatus('Informe um CEP válido com 8 dígitos.');setCepChecked(cep);return 'INVALID';}
    setCepBusy(true);setCepInvalid(false);setCepUnavailable(false);setCepStatus('Consultando CEP…');
    try{
      const response=await fetch(`https://viacep.com.br/ws/${cep}/json/`,{signal:AbortSignal.timeout(20_000)});
      if(!response.ok)throw new Error();const data=await response.json();if(version!==cepRequest.current)return;
      setCepChecked(cep);if(data.erro){setCepInvalid(true);setCepStatus('CEP não encontrado. Confira e tente novamente.');return 'INVALID';}
      setNewAddress(current=>({...current,cep,logradouro:data.logradouro||current.logradouro,bairro:data.bairro||current.bairro,cidade:data.localidade||current.cidade,uf:data.uf||current.uf}));setCepStatus('Endereço localizado. Confira o número e os dados.');return 'FOUND';
    }catch{if(version!==cepRequest.current)return;setCepChecked(cep);setCepUnavailable(true);setCepStatus('Consulta de CEP indisponível. Confira os dados preenchidos antes de continuar.');return 'UNAVAILABLE';}
    finally{if(version===cepRequest.current)setCepBusy(false);}
  };


  return (
    <div className="page container">
      <header className="page-header compact">
        <span className="eyebrow">Sua seleção</span>
        <h1>Sacola e checkout</h1>
      </header>
      <dialog className="cart-removal-dialog" ref={removalDialog} aria-labelledby="cart-removal-title" onClose={() => setRemoval(null)}>
        <h2 id="cart-removal-title">{removal?.message}</h2>
        <form method="dialog" className="profile-actions">
          <button className="button secondary" autoFocus>Cancelar</button>
          <button className="button primary" onClick={() => removal?.confirm()}>Remover</button>
        </form>
      </dialog>
      {pendingPanel}
      <form className="cart-layout" onSubmit={finish}>
        <section className="cart-items">
          {cart.carrinhoItens.map((original) => { const priced = quote?.itens.find(item => item.produtoId === original.produtoId); const item = priced ? { ...original, precoUnitario: priced.precoUnitario, subtotal: priced.subtotal } : original; return (
            <article className="cart-item" key={item.itemId}>
              <div className="cart-thumb">
                <img
                  src={
                    item.produtoImagemUrl ||
                    "/assets/imagens/proteina_exemplo.png"
                  }
                  onError={(event) => {
                    event.currentTarget.src =
                      "/assets/imagens/proteina_exemplo.png";
                  }}
                  alt={item.produtoNome}
                />
              </div>
              <div className="cart-item-main">
                <h2>{item.produtoNome}</h2>
                <p>{money(item.precoUnitario)} por unidade</p>
                <div className="quantity small">
                  <button
                    type="button"
                    onClick={() =>
                      void changeCart(() => update(item.itemId, Math.max(1, item.quantidade - 1)))
                    }
                    disabled={loading || ordering || item.quantidade<=1} aria-label="Diminuir quantidade"
                  >
                    <Minus />
                  </button>
                  <span>{item.quantidade}</span>
                  <button
                    type="button"
                    onClick={() => void changeCart(() => update(item.itemId, item.quantidade + 1))}
                    disabled={loading || ordering} aria-label="Aumentar quantidade"
                  >
                    <Plus />
                  </button>
                </div>
              </div>
              <div className="cart-item-price">
                <strong>{money(item.subtotal)}</strong>
                <button
                  type="button"
                  onClick={() => {
                    requestRemoval("Remover " + item.produtoNome + " da sacola?", () => { void changeCart(() => remove(item.itemId)); });
                  }}
                  aria-label="Remover"
                >
                  <Trash2 />
                </button>
              </div>
            </article>
          )})}
          <button
            type="button"
            className="text-button danger clear-cart"
            onClick={() => {
              requestRemoval("Remover todos os produtos da sacola?", () => { void clearCart(); });
            }}
            disabled={clearing || loading || ordering}
          >
            <Trash2 size={16} /> {clearing ? "Limpando…" : "Limpar sacola"}
          </button>
        </section>
        <aside className="summary">
          <h2>Finalização</h2>
          {reviewing && (
            <div className="review-alert">
              <strong>Revisão final</strong>
              <span>
                Confira itens, entrega, pagamento, desconto e total. {paymentMode === 'PAGBANK_SANDBOX' ? 'O resultado será informado pelo PagBank sandbox.' : 'O pagamento local ficará pendente para confirmação administrativa.'}
              </span>
            </div>
          )}
          <div className="checkout-section">
            <div className="review-alert" role="status"><strong>{!user ? 'Entre para finalizar' : paymentMode === 'PAGBANK_SANDBOX' ? 'PagBank sandbox — pagamentos de teste' : paymentMode === 'LOCAL_SIMULADO' ? 'Pagamento local simulado' : 'Pagamento indisponível'}</strong><span>{!user ? 'Entre na sua conta para verificar as opções de pagamento.' : paymentMode === 'PAGBANK_SANDBOX' ? 'Use somente dados de teste autorizados pelo PagBank. Cartões são criptografados pelo SDK do provedor. Nenhuma cobrança real deve ser realizada.' : paymentMode === 'LOCAL_SIMULADO' ? 'Nenhuma cobrança é enviada ao PagBank. Não informe dados de cartão ou Pix. Este ambiente não gera QR Code funcional.' : paymentMode === 'INDISPONIVEL' ? 'O serviço de pagamento está indisponível neste ambiente. Tente novamente mais tarde.' : paymentConfigError || 'Verificando a disponibilidade do serviço de pagamento…'}</span></div>
            <label className="checkout-field">
              Como deseja receber?
              <select
                disabled={reviewing || ordering}
                value={receiving}
                onChange={(event) =>
                  setReceiving(event.target.value as "RETIRADA" | "ENTREGA")
                }
              >
                <option value="RETIRADA">Retirar na loja</option>
                <option value="ENTREGA">Receber no endereço</option>
              </select>
            </label>
          </div>
          {receiving === "ENTREGA" &&
            (addressError ? <p className="form-error" role="alert">{addressError} <button type="button" className="text-action" onClick={() => setAddressReload(value => value + 1)}>Consultar endereços novamente</button></p> : addresses.length ? (
              <div className="checkout-section address-section-cart">
                <label className="checkout-field">
                  Endereço
                  <select
                    value={addressId}
                    disabled={reviewing || ordering}
                    onChange={(event) =>
                      setAddressId(Number(event.target.value))
                    }
                  >
                    {addresses.map((address) => (
                      <option key={address.id} value={address.id}>
                        {address.apelido || address.logradouro} - {address.cep}
                      </option>
                    ))}
                  </select>
                </label>
              </div>
            ) : (
              <div className="checkout-section address-section-cart">
                <strong className="section-label">Endereço de entrega</strong>
                <div className="form-grid cart-address-grid">
                  <label>
                    CEP
                    <input
                      required
                      pattern="[0-9]{8}"
                      value={newAddress.cep}
                      onChange={(event) =>
                        field("cep", event.target.value.replace(/\D/g, ""))
                      }
                      onBlur={()=>{if(cepChecked!==newAddress.cep)void lookupCep()}}
                    />
                    {cepStatus&&<small role="status">{cepStatus}</small>}
                  </label>
                  {cepUnavailable&&<label className="check-row full"><input type="checkbox" aria-label="Confirmação manual do endereço" checked={cepManual} onChange={event=>setCepManual(event.target.checked)}/> Conferi manualmente o CEP e os dados do endereço; a consulta está indisponível.</label>}
                  <label>
                    Endereço (rua ou avenida)
                    <input
                      required
                      value={newAddress.logradouro}
                      onChange={(event) =>
                        field("logradouro", event.target.value)
                      }
                    />
                  </label>
                  <label>
                    Número
                    <input
                      required
                      value={newAddress.numero}
                      onChange={(event) => field("numero", event.target.value)}
                    />
                  </label>
                  <label>
                    Complemento
                    <input
                      value={newAddress.complemento}
                      onChange={(event) =>
                        field("complemento", event.target.value)
                      }
                    />
                  </label>
                  <label>
                    Bairro
                    <input
                      required
                      value={newAddress.bairro}
                      onChange={(event) => field("bairro", event.target.value)}
                    />
                  </label>
                  <label>
                    Cidade
                    <input
                      required
                      value={newAddress.cidade}
                      onChange={(event) => field("cidade", event.target.value)}
                    />
                  </label>
                  <label>
                    UF
                    <select required value={newAddress.uf} onChange={(event)=>field("uf",event.target.value)}><option value="">Selecione</option>{UFS.map(uf=><option key={uf}>{uf}</option>)}</select>
                  </label>
                </div>
              </div>
            ))}
          <div className="checkout-section">
            <label className="checkout-field">
              Pagamento
              <select
                disabled={reviewing || ordering}
                value={payment}
                onChange={(event) => setPayment(event.target.value)}
              >
                <option value="PIX">Pix</option>
                <option value="CARTAO">Cartão</option>
              </select>
            </label>
            {reviewing && payment === "CARTAO" && pagBankPublicKey && (
              <fieldset ref={cardFields} className="checkout-section" disabled={ordering}>
                <legend>Use apenas cartão fictício do sandbox</legend>
                <label className="checkout-field">Titular <input name="cardHolder" required autoComplete="off" /></label>
                <label className="checkout-field">Número <input name="cardNumber" required inputMode="numeric" autoComplete="off" /></label>
                <label className="checkout-field">Mês <input name="cardMonth" required inputMode="numeric" maxLength={2} autoComplete="off" /></label>
                <label className="checkout-field">Ano <input name="cardYear" required inputMode="numeric" maxLength={4} autoComplete="off" /></label>
                <label className="checkout-field">CVV <input name="cardCode" type="password" required inputMode="numeric" maxLength={4} autoComplete="off" /></label>
              </fieldset>
            )}
          </div>
          <div className="summary-line">
            <span>Subtotal</span>
            <strong>{money(quote?.subtotal ?? cart.subtotal ?? total)}</strong>
          </div>
          {((reviewing ? quote?.desconto : cart.descontos) || 0) > 0 && (
            <div className="summary-line discount-line">
              <span>Desconto ({cart.cupomCodigo})</span>
              <strong>-{money(quote?.desconto ?? cart.descontos)}</strong>
            </div>
          )}
          <div className="summary-line">
            <span>Frete</span>
            <span>
              {receiving === "RETIRADA" ? "Grátis" : quote ? money(quote.frete) : "Disponível na revisão"}
            </span>
          </div>
          {receiving === "RETIRADA" && <p className="summary-message">Retirada sem frete. O pedido pode levar até 24 horas para preparação; endereço e horário de retirada ainda serão informados.</p>}
          {quote && receiving === "ENTREGA" && <p className="summary-message">Preparação em até 24 horas. Fora de BH e região, entrega em até {quote.prazoEntregaDias} dias úteis. O prazo para BH e região ainda está pendente. Frete grátis somente quando o valor dos produtos após desconto for maior que R$ 200,00.</p>}
          <div className="coupon">
            <label>
              Cupom
              <input
                value={coupon}
                disabled={reviewing || ordering}
                onChange={(event) => setCoupon(event.target.value)}
                placeholder="Digite o código"
              />
            </label>
            <button type="button" disabled={reviewing || ordering || couponBusy} onClick={applyCoupon}>
              Aplicar
            </button>
          </div>
          {cart.cupomId && <button type="button" className="text-button" disabled={reviewing || ordering || couponBusy} onClick={async()=>{if(!user||couponBusy)return;setCouponBusy(true);try{await api.removeCoupon(user.id);setCoupon('');await refresh();setMessage('Cupom removido. Totais recalculados.')}catch(error){setMessage(error instanceof Error?error.message:'Não foi possível remover o cupom.')}finally{setCouponBusy(false)}}}>Remover cupom</button>}
          {((reviewing ? quote?.cashbackColaborador : cart.cashbackColaborador) || 0) > 0 && (
            <p className="cashback-disclosure">
              Este pedido gerará {money(reviewing ? quote?.cashbackColaborador : cart.cashbackColaborador)} de cashback
              para {cart.colaboradorNome}. Esse valor não é desconto nem crédito
              para o cliente.
            </p>
          )}
          <div className="summary-total">
            <span>{receiving === 'ENTREGA' && !quote ? 'Total sem frete' : 'Total'}</span>
            <strong>{money(quote?.total ?? cart.total ?? total)}</strong>
          </div>
          {(message || cartError) && <p className="summary-message" role="status">{message || cartError}</p>}
          {confirmationUncertain && <Link className="button secondary" to="/pedidos">Conferir Meus pedidos</Link>}
          {reviewing && (
            <button
              type="button"
              className="button secondary"
              onClick={() => {
                setConfirmationUncertain(false);
                setReviewing(false);
                setQuote(null);
                setReviewedInput(null);
                setMessage("Atualizando a sacola com os valores vigentes…");
                void refresh().then(() => setMessage("")).catch(error => setMessage(error instanceof Error ? error.message : "Não foi possível atualizar a sacola."));
              }}
            >
              Voltar e editar
            </button>
          )}
          <button className="button primary" disabled={ordering || loading || couponBusy || pendingGuest.length>0 || Boolean(user && receiving === "ENTREGA" && !addressId && (cepBusy || cepInvalid)) || confirmationUncertain || (receiving === "ENTREGA" && Boolean(addressError)) || (reviewing && quote?.revisaoVersao == null)}>
            {ordering ? (
              reviewing ? "Finalizando…" : "Revisando…"
            ) : reviewing ? (
              <>
                Confirmar pedido <ArrowRight size={18} />
              </>
            ) : (
              <>
                {user ? 'Revisar pedido' : 'Entrar para finalizar'} <ArrowRight size={18} />
              </>
            )}
          </button>
        </aside>
      </form>
    </div>
  );
}
