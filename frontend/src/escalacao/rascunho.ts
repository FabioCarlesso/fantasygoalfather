import type { AtletaMercado, Clube, StatusAtleta } from '../api/mercado';
import type { Posicao } from '../api/regras';
import type { ErroEscalacao, Escalacao } from '../api/times';
import { TECNICO, type Candidato } from './validador';

/** Atleta no rascunho: o que se sabia dele ao escalar (o mercado atual prevalece, veja `atualizar`). */
export interface AtletaRascunho {
  id: number;
  apelido: string;
  posicao: Posicao;
  clube: Clube | null;
  status: StatusAtleta;
  /** Nulo se o atleta não tem preço no mercado da rodada. */
  preco: number | null;
  pontos: number | null;
}

/** Escalação em edição, ainda não salva. Vale só para o time e a rodada em que foi começada. */
export interface Rascunho {
  timeId: number;
  temporada: number;
  rodada: number;
  esquema: string;
  atletas: AtletaRascunho[];
  capitaoId: number | null;
  /** Reservas por posição (#55), no máximo um por posição de jogador. */
  reservas: AtletaRascunho[];
  /** Reserva de luxo (#33): um dos reservas. Ausente em rascunhos salvos antes dele. */
  reservaLuxo?: number | null;
  /** Erros do backend na última tentativa de salvar; somem na próxima alteração. */
  errosServidor: ErroEscalacao[];
}

/** Esquema de quem ainda não escalou (o do protótipo), se existir na temporada. */
const ESQUEMA_PADRAO = '4-3-3';

export function esquemaInicial(codigos: string[]): string {
  return codigos.includes(ESQUEMA_PADRAO) ? ESQUEMA_PADRAO : (codigos[0] ?? ESQUEMA_PADRAO);
}

/** Rascunho igual à escalação salva (ou vazio). */
export function rascunhoDaEscalacao(escalacao: Escalacao, esquemaPadrao: string): Rascunho {
  return {
    timeId: escalacao.time.id,
    temporada: escalacao.temporada,
    rodada: escalacao.rodada,
    esquema: escalacao.esquema ?? esquemaPadrao,
    atletas: escalacao.atletas.map((a) => ({
      id: a.id,
      apelido: a.apelido,
      posicao: a.posicao,
      clube: a.clube,
      status: a.status,
      preco: a.precoCompra,
      pontos: a.pontos,
    })),
    capitaoId: escalacao.capitaoId,
    // `?? []`: backend anterior às reservas, durante o deploy.
    reservas: (escalacao.reservas ?? []).map((r) => ({
      id: r.id,
      apelido: r.apelido,
      posicao: r.posicao,
      clube: r.clube,
      status: r.status,
      preco: r.preco,
      pontos: r.pontos,
    })),
    reservaLuxo: (escalacao.reservas ?? []).find((r) => r.luxo)?.id ?? null,
    errosServidor: [],
  };
}

/** O rascunho é deste time e desta rodada? */
export function rascunhoVale(rascunho: Rascunho, escalacao: Escalacao): boolean {
  return (
    rascunho.timeId === escalacao.time.id &&
    rascunho.temporada === escalacao.temporada &&
    rascunho.rodada === escalacao.rodada
  );
}

export function atletaDoMercado(atleta: AtletaMercado): AtletaRascunho {
  const { id, apelido, posicao, clube, status, preco } = atleta;
  return { id, apelido, posicao, clube, status, preco, pontos: null };
}

/**
 * Preço, clube e status do mercado atual. O mercado só lista quem tem clube e preço na rodada: quem tem
 * clube e não aparece nele (ex.: escalação repetida da rodada anterior) está sem preço.
 */
export function atualizar(
  atletas: AtletaRascunho[],
  mercado: ReadonlyMap<number, AtletaMercado>,
): AtletaRascunho[] {
  return atletas.map((atleta) => {
    const atual = mercado.get(atleta.id);
    if (atual) return { ...atletaDoMercado(atual), pontos: atleta.pontos };
    return atleta.clube ? { ...atleta, preco: null } : atleta;
  });
}

export function candidato(atleta: AtletaRascunho): Candidato {
  const { id, apelido, posicao, clube, status, preco } = atleta;
  return { id, apelido, posicao, temClube: clube !== null, status, preco };
}

// Alterações: sempre devolvem um rascunho novo, sem os erros do último salvamento.

/** O reserva de luxo, se ainda está no banco. */
function luxoNoBanco(reservas: AtletaRascunho[], luxo: number | null | undefined): number | null {
  return reservas.some((r) => r.id === luxo) ? (luxo ?? null) : null;
}

function comReservas(rascunho: Rascunho, reservas: AtletaRascunho[]): Rascunho {
  return {
    ...rascunho,
    reservas,
    reservaLuxo: luxoNoBanco(reservas, rascunho.reservaLuxo),
    errosServidor: [],
  };
}

export function adicionar(rascunho: Rascunho, atleta: AtletaRascunho): Rascunho {
  if (rascunho.atletas.some((a) => a.id === atleta.id)) return rascunho;
  // Quem vira titular sai do banco.
  return {
    ...comReservas(
      rascunho,
      rascunho.reservas.filter((r) => r.id !== atleta.id),
    ),
    atletas: [...rascunho.atletas, atleta],
  };
}

/** Põe o atleta no banco; quem já era o reserva da posição sai. */
export function adicionarReserva(rascunho: Rascunho, atleta: AtletaRascunho): Rascunho {
  if (rascunho.reservas.some((r) => r.id === atleta.id)) return rascunho;
  return comReservas(rascunho, [
    ...rascunho.reservas.filter((r) => r.posicao !== atleta.posicao),
    atleta,
  ]);
}

export function removerReserva(rascunho: Rascunho, id: number): Rascunho {
  return comReservas(
    rascunho,
    rascunho.reservas.filter((r) => r.id !== id),
  );
}

/** Marca o reserva como o de luxo (#33); se já era, desmarca. */
export function alternarLuxo(rascunho: Rascunho, id: number): Rascunho {
  if (!rascunho.reservas.some((r) => r.id === id)) return rascunho;
  return { ...rascunho, reservaLuxo: rascunho.reservaLuxo === id ? null : id, errosServidor: [] };
}

function comAtletas(rascunho: Rascunho, atletas: AtletaRascunho[]): Rascunho {
  const capitaoFica = atletas.some((a) => a.id === rascunho.capitaoId);
  return {
    ...rascunho,
    atletas,
    capitaoId: capitaoFica ? rascunho.capitaoId : null,
    errosServidor: [],
  };
}

export function remover(rascunho: Rascunho, id: number): Rascunho {
  return comAtletas(
    rascunho,
    rascunho.atletas.filter((a) => a.id !== id),
  );
}

export function limpar(rascunho: Rascunho): Rascunho {
  return { ...comAtletas(rascunho, []), reservas: [], reservaLuxo: null };
}

/** Torna o atleta capitão; se já era, deixa o time sem capitão. O técnico não pode ser capitão. */
export function alternarCapitao(rascunho: Rascunho, id: number): Rascunho {
  const atleta = rascunho.atletas.find((a) => a.id === id);
  if (!atleta || atleta.posicao === TECNICO) return rascunho;
  return { ...rascunho, capitaoId: rascunho.capitaoId === id ? null : id, errosServidor: [] };
}

/** Troca o esquema e tira os excedentes de cada posição (ficam os escalados primeiro). */
export function trocarEsquema(
  rascunho: Rascunho,
  esquema: string,
  vagas: Record<Posicao, number>,
): Rascunho {
  const usadas: Partial<Record<Posicao, number>> = {};
  const atletas = rascunho.atletas.filter(({ posicao }) => {
    const n = (usadas[posicao] = (usadas[posicao] ?? 0) + 1);
    return n <= vagas[posicao];
  });
  // Reserva de uma posição que o novo esquema não tem sai do banco.
  const reservas = rascunho.reservas.filter(({ posicao }) => vagas[posicao] > 0);
  return { ...comReservas(comAtletas(rascunho, atletas), reservas), esquema };
}

/** Quem estava em `antes` e não está em `depois` (ex.: os que `trocarEsquema` tirou), titulares e reservas. */
export function saidas(
  antes: Rascunho,
  depois: Rascunho,
): { atletas: AtletaRascunho[]; reservas: AtletaRascunho[] } {
  const ficaram = (lista: AtletaRascunho[]) => new Set(lista.map((a) => a.id));
  const titulares = ficaram(depois.atletas);
  const banco = ficaram(depois.reservas);
  return {
    atletas: antes.atletas.filter((a) => !titulares.has(a.id)),
    reservas: antes.reservas.filter((r) => !banco.has(r.id)),
  };
}

const lista = new Intl.ListFormat('pt-BR', { style: 'long', type: 'conjunction' });

/** "Saiu ATA 10 (ATA)" / "Saíram ATA 10 (ATA) e Zagueiro (reserva de ZAG)". */
export function textoSaidas(atletas: AtletaRascunho[], reservas: AtletaRascunho[]): string {
  const nomes = [
    ...atletas.map((a) => `${a.apelido} (${a.posicao})`),
    ...reservas.map((r) => `${r.apelido} (reserva de ${r.posicao})`),
  ];
  return `${nomes.length === 1 ? 'Saiu' : 'Saíram'} ${lista.format(nomes)}`;
}
