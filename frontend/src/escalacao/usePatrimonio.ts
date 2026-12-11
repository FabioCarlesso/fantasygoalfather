import { useQuery } from '@tanstack/react-query';
import { atletasMercadoQuery } from '../api/mercado';
import { meuTimeQuery, minhaEscalacaoQuery } from '../api/times';
import { atualizar, rascunhoDaEscalacao } from './rascunho';
import { useRascunho } from './useRascunho';
import { somar } from './validador';

export interface ResumoPatrimonio {
  patrimonio: number;
  saldo: number;
}

/**
 * Patrimônio do time e saldo da escalação (a do rascunho, se houver). `null` enquanto carrega ou se o
 * participante ainda não criou o time.
 */
export function usePatrimonio(): ResumoPatrimonio | null {
  const time = useQuery(meuTimeQuery).data;
  const { data: escalacao } = useQuery({ ...minhaEscalacaoQuery, enabled: time !== undefined });
  const { rascunho } = useRascunho(escalacao);
  // Só lê o que as telas do jogo já buscaram: o cabeçalho não baixa o mercado.
  const { data: mercado } = useQuery({
    ...atletasMercadoQuery(escalacao?.rodada),
    enabled: false,
  });

  if (!time) return null;
  if (!escalacao) return { patrimonio: time.patrimonio, saldo: time.patrimonio };
  if (!escalacao.mercadoAberto) return { patrimonio: time.patrimonio, saldo: escalacao.saldo };

  let { atletas } = rascunho ?? rascunhoDaEscalacao(escalacao, '');
  if (mercado) atletas = atualizar(atletas, new Map(mercado.map((a) => [a.id, a])));
  const custo = somar(atletas.map((a) => a.preco ?? 0));
  return { patrimonio: time.patrimonio, saldo: somar([escalacao.patrimonio, -custo]) };
}
