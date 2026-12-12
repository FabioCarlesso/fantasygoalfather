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
  /** Esconde quem não pode ser escalado agora (#63). */
  soEscalaveis: boolean;
}

/** Filtros com que o mercado abre a cada visita (#63): só prováveis e só quem dá para escalar. */
export const FILTROS_PADRAO = { status: 'PROVAVEL', soEscalaveis: true } as const;

export interface ResultadoFiltro {
  lista: AtletaMercado[];
  /** Quantos passariam pelos outros filtros, mas estão escondidos por não poderem ser escalados. */
  ocultos: number;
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

/**
 * Filtra e ordena o mercado. Números do maior para o menor; empates pelo nome. Com `soEscalaveis`, quem
 * `naoEscalavel` aponta sai da lista e entra na contagem de ocultos. Quem `fixo` aponta (já está no time ou no banco)
 * não é escondido pelo status nem pelo filtro de escaláveis: é por ele que se tira com o "−".
 */
export function filtrar(
  atletas: AtletaMercado[],
  filtros: FiltrosMercado,
  naoEscalavel: (atleta: AtletaMercado) => boolean = () => false,
  fixo: (atleta: AtletaMercado) => boolean = () => false,
): ResultadoFiltro {
  const { posicao, clubeId, status, ordem, soEscalaveis } = filtros;
  const busca = semAcento(filtros.busca.trim());
  const porNome = (a: AtletaMercado, b: AtletaMercado) =>
    a.apelido.localeCompare(b.apelido, 'pt-BR');
  let ocultos = 0;
  const lista = atletas
    .filter(
      (a) =>
        (!posicao || a.posicao === posicao) &&
        (clubeId === null || a.clube?.id === clubeId) &&
        (!status || a.status === status || fixo(a)) &&
        (!busca || semAcento(`${a.apelido} ${a.nome}`).includes(busca)),
    )
    .filter((a) => {
      const esconde = soEscalaveis && !fixo(a) && naoEscalavel(a);
      if (esconde) ocultos++;
      return !esconde;
    })
    .sort((a, b) => {
      if (ordem === 'nome') return porNome(a, b);
      const [va, vb] = [VALOR[ordem](a), VALOR[ordem](b)];
      return va === vb ? porNome(a, b) : vb - va;
    });
  return { lista, ocultos };
}
