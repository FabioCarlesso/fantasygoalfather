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

/** "Quartas de final · rodada 5 · a jogar". */
export function tituloFase(fase: FaseMataMata): string {
  const situacao = fase.status ? SITUACAO[fase.status] : 'a jogar';
  return `${nomeFase(fase.confrontos.length)} · rodada ${fase.rodada} · ${situacao}`;
}
