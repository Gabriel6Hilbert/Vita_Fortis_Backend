type CardInput = {
  publicKey: string;
  holder: string;
  number: string;
  expMonth: string;
  expYear: string;
  securityCode: string;
};

type PagBankWindow = Window & {
  PagSeguro?: {
    encryptCard(input: CardInput): { hasErrors: boolean; encryptedCard?: string };
  };
};

let loading: Promise<void> | undefined;

function loadSdk(): Promise<void> {
  if ((window as PagBankWindow).PagSeguro) return Promise.resolve();
  loading ??= new Promise<void>((resolve, reject) => {
    const script = document.createElement("script");
    script.src = "https://assets.pagseguro.com.br/checkout-sdk-js/rc/dist/browser/pagseguro.min.js";
    script.onload = () => resolve();
    script.onerror = () => {
      script.remove();
      loading = undefined;
      reject(new Error("O serviço de cartão não carregou. Tente novamente."));
    };
    document.head.append(script);
  });
  return loading;
}

export async function encryptSandboxCard(fields: HTMLFieldSetElement, publicKey: string) {
  await loadSdk();
  const field = (name: string) => fields.querySelector<HTMLInputElement>(`[name="${name}"]`)?.value ?? "";
  const result = (window as PagBankWindow).PagSeguro?.encryptCard({
    publicKey,
    holder: field("cardHolder").trim(),
    number: field("cardNumber").replace(/\D/g, ""),
    expMonth: field("cardMonth"),
    expYear: field("cardYear"),
    securityCode: field("cardCode"),
  });
  if (!result || result.hasErrors || !result.encryptedCard) {
    throw new Error("Confira os dados do cartão de teste e tente novamente.");
  }
  fields.querySelectorAll("input").forEach(input => { input.value = ""; });
  return result.encryptedCard;
}
