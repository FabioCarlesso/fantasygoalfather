import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { meuTimeQuery, minhaEscalacaoQuery } from '../api/times';
import { useMercado } from '../escalacao/useMercado';
import { Card } from './Card';
import { ContagemFechamento } from './ContagemFechamento';
import { ErroCarregar } from './ErroCarregar';
import { Esqueleto } from './Esqueleto';
import { BOTAO_PRIMARIO } from './Form';

/** Prazo do mercado e atalho para a escalação, na tela Início. Busca os próprios dados. */
export function PrazoMercado() {
  const { consulta, status, aberto, fechaEm } = useMercado();
  const time = useQuery(meuTimeQuery).data;
  const { data: escalacao } = useQuery({ ...minhaEscalacaoQuery, enabled: time !== undefined });

  if (!status) {
    return consulta.isError ? (
      <ErroCarregar
        mensagem="Não foi possível carregar o prazo do mercado."
        onTentar={() => void consulta.refetch()}
      />
    ) : (
      <Esqueleto alturas={['h-40']} />
    );
  }

  const escalou = (escalacao?.atletas.length ?? 0) > 0;
  return (
    <Card aria-label="Prazo do mercado" className="flex flex-col gap-3">
      <p className="text-xs font-semibold tracking-wide text-text-muted uppercase">
        Rodada {status.rodada} · Brasileirão {status.temporada}
      </p>
      <h2 className="font-display text-2xl leading-none text-text">
        {aberto ? 'Mercado aberto' : 'Mercado fechado'}
      </h2>
      <ContagemFechamento status={status} aberto={aberto} fechaEm={fechaEm} />
      <Link to="/escalacao" className={BOTAO_PRIMARIO}>
        {escalou || !aberto ? 'Ver meu time' : 'Montar meu time'}
      </Link>
    </Card>
  );
}
