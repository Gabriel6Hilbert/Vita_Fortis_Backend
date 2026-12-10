export type UserRole = "ADMIN" | "COLABORADOR" | "CLIENTE";

export interface User {
  id: number;
  nome: string;
  email: string;
  cpf: string;
  telefone?: string;
  tipoUsuario: UserRole;
  ativo: boolean;
  permissaoRelatorios?: boolean;
  saldoCashback?: number;
  aceitaComunicacoes?: boolean;
}
export const isAdmin = (user: User | null | undefined) =>
  user?.tipoUsuario === "ADMIN";
export const isCollaborator = (user: User | null | undefined) =>
  user?.tipoUsuario === "COLABORADOR";
export interface StoreInfo {
  nome: string;
  descricao: string;
  telefone: string;
  email: string;
  instagram: string;
  endereco: string;
}
export interface CatalogRegistration { id: number; tipo: "CATEGORIA" | "ATRIBUTO"; codigo: string; nome: string; ativo: boolean }
export interface Product {
  atributos?: Record<string, string>;
  id: number;
  codigo: string;
  nome: string;
  descricao: string;
  marca?: string;
  unidade?: string;
  preco: number | null;
  valorDesconto?: number;
  precoFinal: number | null;
  descontoValor?: number;
  descontoPercentual?: number;
  quantidadeEstoque: number;
  categoria: string;
  ativo: boolean;
  imagemUrl?: string;
  imagensAdicionais?: string[]
  objetivos?: string[];
  esportes?: string[];
  vegano?: boolean;
  vegetariano?: boolean;
  linhaClinica?: boolean;
  lancamento?: boolean;
  destaque?: boolean;
  oferta?: boolean;
  kit?: boolean;
  valorItensSeparados?: number | null;
  subcategoria?: string;
  avaliacaoMedia?: number;
  maisVendido?: boolean;
}
export type HomeSectionKey = 'HERO' | 'OBJETIVOS' | 'OFERTAS' | 'MAIS_VENDIDOS' | 'DESTAQUES' | 'VIDEO' | 'LINHAS' | 'ATALHOS' | 'INSTITUCIONAL';
export interface HomeFooter {
  titulo: string;
  centralAtendimento: string;
  perguntasFrequentes: string;
  todasPoliticas: string;
  privacidade: string;
  cookies: string;
  termosCompra: string;
  entregaRetirada: string;
  trocasDevolucoes: string;
}
export interface HomeSection {
  id?: number;
  chave: HomeSectionKey;
  ativa: boolean;
  ordem: number;
  modo: 'MANUAL' | 'DINAMICO';
  titulo?: string;
  subtitulo?: string;
  mediaUrl?: string;
  videoUrl?: string;
  texto?: string;
  limite: number;
  produtoIds: number[];
}
export interface HomeGoal { id?:number; chave:'EMAGRECIMENTO'|'GANHO_DE_MASSA'|'PERFORMANCE'|'SAUDE_E_BEM_ESTAR'; titulo:string; imagemUrl?:string; textoAlternativo:string; ordem:number; ativo:boolean }
export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first: boolean;
  last: boolean;
}
export interface CategorySummary {
  nome?: string;
  categoria: string;
  quantidadeProdutos: number;
}
export interface BrandSummary { nome: string; quantidadeProdutos: number }
export interface GoalSummary { codigo: string; nome: string; quantidadeProdutos: number }
export interface CartItem {
  itemId: number;
  produtoId: number;
  produtoNome: string;
  produtoImagemUrl?: string;
  quantidade: number;
  precoUnitario: number;
  subtotal: number;
}
export interface Cart {
  carrinhoId: number;
  usuarioId: number;
  carrinhoItens: CartItem[];
  subtotal: number;
  descontos: number;
  total: number;
  cupomCodigo?: string;
  cupomId?: number;
  colaboradorNome?: string;
  cashbackColaborador?: number;
  versao: number;
  precoAlterado: boolean;
  alteracoesPreco: PriceChange[];
}
export interface PriceChange { produtoId: number; produtoNome: string; precoAnterior: number; precoAtual: number }
export interface OrderItem {
  id: number;
  produtoId: number;
  produtoNome: string;
  produtoImagemUrl?: string;
  quantidade: number;
  precoUnitario: number;
  subtotal: number;
}
export interface Order {
  statusPagBank?: string;
  pagBankSandbox?: boolean;
  pixCopiaECola?: string;
  pixQrCodeUrl?: string;
  pixExpiraEm?: string;
  id: number;
  usuarioId: number;
  dataPedido: string;
  subtotal: number;
  desconto: number;
  frete: number;
  total: number;
  status: string;
  statusPagamento: string;
  formaRecebimento: "RETIRADA" | "ENTREGA";
  prazoEntregaDias?: number;
  formaPagamento?: string;
  referenciaPagamentoMascarada?: string;
  itens: OrderItem[];
  cupomCodigo?: string;
  cashbackColaborador?: number;
  revisaoVersao?: number;
  precoAlterado?: boolean;
  alteracoesPreco?: PriceChange[];
}
export interface OrderStatusEvent {
  status: string;
  data: string;
  observacao?: string;
  descricao?: string;
}
export interface OrderDetail extends Order {
  enderecoMascarado?: string;
  historicoStatus?: OrderStatusEvent[];
}
export interface AdminOrderDetail {
  pedido: OrderDetail;
  clienteNome: string;
  clienteEmail: string;
  clienteTelefone?: string;
  enderecoEntrega?: string;
  whatsappUrl?: string;
}
export interface Review {
  id: number;
  produtoId: number;
  usuarioId: number;
  usuarioNome?: string;
  nota: number;
  comentario?: string;
  aprovado: boolean;
  criadoEm: string;
}
export interface AdminMetrics {
  limiteEstoqueBaixo: number;
  estoqueBaixo: {produtoId:number;codigo:string;nome:string;quantidade:number;ativo:boolean}[];
  faturamento: number;
  pedidos: number;
  ticketMedio: number;
  produtosVendidos: number;
  clientes: number;
  aguardandoRetirada: number;
  pedidosEntrega: number;
  comparacaoFaturamentoPercentual?: number;
  serieDiaria?: { periodo: string; faturamento: number; pedidos: number }[];
  serieMensal?: { periodo: string; faturamento: number; pedidos: number }[];
  categorias?: Record<string, number>;
  status?: Record<string, number>;
  maisVendidos?: {
    produtoId: number;
    nome: string;
    quantidade: number;
    faturamento?: number;
  }[];
  vendasRecentes?: {
    pedidoId: number;
    data: string;
    cliente: string;
    total: number;
    status: string;
  }[];
}
export interface Address {
  id: number;
  apelido?: string;
  cep: string;
  logradouro: string;
  numero: string;
  complemento?: string;
  bairro: string;
  cidade: string;
  uf: string;
  principal: boolean;
}
export type AddressInput = Omit<Address, "id">;
export interface Coupon {
  id: number;
  codigo: string;
  descricao?: string;
  tipo: "PERCENTUAL" | "FIXO";
  desconto: number;
  minSubtotal?: number;
  ativo: boolean;
  dataCadastro: string;
  dataVencimento?: string | null;
  dataInicio?: string | null;
  limiteUso?: number | null;
  colaboradorId?: number;
  colaboradorNome?: string;
  percentualCashback?: number;
  quantidadeUsos?: number;
  valorTotalConcedido?: number;
  pedidoIds?: number[];
}
export interface CashbackMovement {
  id: number;
  tipo: string;
  valor: number;
  saldoAnterior: number;
  saldoNovo: number;
  justificativa: string;
  pedidoId?: number;
  criadoEm: string;
}
export interface StockMovement {
  id: number;
  produtoId: number;
  produtoNome: string;
  quantidadeAnterior: number;
  quantidadeNova: number;
  variacao: number;
  motivo: string;
  responsavel: string;
  criadoEm: string;
}
export interface ImportHistory {
  id: number;
  nomeArquivo: string;
  hashArquivo: string;
  responsavel: string;
  criadoEm: string;
  resultado: string;
  inseridos: number;
  atualizados: number;
  rejeitados: number;
  detalhes: string;
}
export interface CollaboratorSummary {
  colaboradorId: number;
  saldo: number;
  destinoCashback?: 'PIX' | 'DESCONTO';
}
export type PrivacyRequestType = 'ACESSO' | 'CORRECAO' | 'EXCLUSAO';
export type PrivacyRequestStatus = 'PENDENTE' | 'EM_ANALISE' | 'ATENDIDA' | 'NEGADA';
export interface PrivacyRequest {
  id: number;
  protocolo: string;
  tipo: PrivacyRequestType;
  descricao: string;
  status: PrivacyRequestStatus;
  criadaEm: string;
  decisao?: string;
  justificativaAdmin?: string;
  processadaEm?: string;
}
export interface AdminPrivacyRequest extends PrivacyRequest {
  clienteId: number;
  clienteNome: string;
  clienteEmail: string;
  responsavel?: string;
}
export type CollaboratorReport = {
  movimentos: { id: number; criadoEm: string; tipo: 'CREDITO' | 'ESTORNO' | 'AJUSTE' | 'BAIXA'; valor: number }[]
  cupons: { codigo: string; ativo: boolean; percentualCashback: number | null }[]
}
