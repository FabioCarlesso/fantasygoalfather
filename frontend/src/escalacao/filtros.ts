import type { AtletaMercado, StatusAtleta } from '../api/mercado';
import type { Posicao } from '../api/regras';

export type Ordem = 'preco' | 'media' | 'ultima' | 'variacao' | 'nome';

export const ORDENS: { valor: Ordem; texto: string }[] = [
  { valor: 'preco', texto: 'Maior preço' },
  { valor: 'media', texto: 'Maior média' },
  { valor: 'ultima', texto: 'Última pontuação' },
  { valor: 'variacao', texto: 'Maior valorização' },
  { valor: 'nome', texto: 'Nome' },
];

export interface FiltrosMercado {
  posicao: Posicao | null;
  clubeId: number | null;
  status: StatusAtleta | null;
  busca: string;
  ordem: Ordem;
}

const VALOR: Record<Exclude<Ordem, 'nome'>, (a: AtletaMercado) => number> = {
  preco: (a) => a.preco,
  media: (a) => a.media,
  ultima: (a) => a.ultimaPontuacao ?? -Infinity,
  variacao: (a) => a.variacao,
};

function semAcento(texto: string): string {
  return texto.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
}

/** Filtra e ordena o mercado. Números do maior para o menor; empates pelo nome. */
export function filtrar(atletas: AtletaMercado[], filtros: FiltrosMercado): AtletaMercado[] {
  const { posicao, clubeId, status, ordem } = filtros;
  const busca = semAcento(filtros.busca.trim());
  const porNome = (a: AtletaMercado, b: AtletaMercado) =>
    a.apelido.localeCompare(b.apelido, 'pt-BR');
  return atletas
    .filter(
      (a) =>
        (!posicao || a.posicao === posicao) &&
        (clubeId === null || a.clube?.id === clubeId) &&
        (!status || a.status === status) &&
        (!busca || semAcento(`${a.apelido} ${a.nome}`).includes(busca)),
    )
    .sort((a, b) => {
      if (ordem === 'nome') return porNome(a, b);
      const [va, vb] = [VALOR[ordem](a), VALOR[ordem](b)];
      return va === vb ? porNome(a, b) : vb - va;
    });
}
