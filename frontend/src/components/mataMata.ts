import type { Chaveamento, CriterioMataMata, FaseMataMata, MotivoVitoria } from '../api/ligas';
import type { StatusRodada } from '../api/mercado';

/** Nome da fase pelo número de confrontos: 1 é a final. */
export function nomeFase(confrontos: number): string {
  switch (confrontos) {
    case 1:
      return 'Final';
    case 2:
      return 'Semifinal';
    case 4:
      return 'Quartas de final';
    case 8:
      return 'Oitavas de final';
    default:
      return `${confrontos * 2} times`;
  }
}

export const TEXTO_CRITERIO: Record<CriterioMataMata, string> = {
  PONTOS_TEMPORADA: 'pontos na temporada',
  MAIOR_PONTUACAO: 'maior pontuação em uma rodada',
  PATRIMONIO: 'patrimônio',
};

export const TEXTO_CHAVEAMENTO: Record<Chaveamento, string> = {
  ALEATORIO: 'Sorteio aleatório',
  RANKING: 'Pela classificação na temporada (1º x último)',
};

/** Por que o vencedor passou, quando não foi só por mais pontos. */
export function textoMotivo(
  motivo: MotivoVitoria | null,
  criterio: CriterioMataMata | null,
): string | null {
  switch (motivo) {
    case 'NAO_ESCALOU':
      return 'Passou porque o adversário não escalou.';
    case 'DESEMPATE':
      return `Empate: passou no desempate por ${criterio ? TEXTO_CRITERIO[criterio] : 'critério da liga'}.`;
    case 'CABECA_DE_CHAVE':
      return 'Empate em tudo: passou o melhor cabeça de chave.';
    default:
      return null;
  }
}

const SITUACAO: Record<StatusRodada, string> = {
  ABERTO: 'a jogar',
  FECHADO: 'em andamento',
  EM_APURACAO: 'em andamento',
  CONSOLIDADA: 'encerrada',
};

/** "a jogar", "em andamento" ou "encerrada" (rodada fora do calendário: a jogar). */
export function situacaoFase(status: StatusRodada | null): string {
  return status ? SITUACAO[status] : 'a jogar';
}

/** "Quartas de final · rodada 5 · a jogar". */
export function tituloFase(fase: FaseMataMata): string {
  return `${nomeFase(fase.confrontos.length)} · rodada ${fase.rodada} · ${situacaoFase(fase.status)}`;
}

/** Fase em disputa agora: a primeira ainda não encerrada; nula se todas acabaram. */
export function faseAtual(fases: FaseMataMata[]): FaseMataMata | null {
  return fases.find((f) => f.status !== 'CONSOLIDADA') ?? null;
}

/** Agrupa os confrontos em pares: os dois de cada par se cruzam na fase seguinte. */
export function emPares<T>(itens: T[]): T[][] {
  const pares: T[][] = [];
  for (let i = 0; i < itens.length; i += 2) pares.push(itens.slice(i, i + 2));
  return pares;
}
