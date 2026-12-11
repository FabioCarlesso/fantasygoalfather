import { Trash2 } from 'lucide-react';
import { POSICOES, type Posicao } from '../api/regras';
import type { ErroEscalacao } from '../api/times';
import { Card } from '../components/Card';
import { ContagemFechamento } from '../components/ContagemFechamento';
import { Aviso, BOTAO_PRIMARIO, BOTAO_SECUNDARIO } from '../components/Form';
import { StatusBadge } from '../components/StatusBadge';
import { formatarCartoletas, formatarPontos } from '../lib/formato';
import { CampoFutebol } from './CampoFutebol';
import { CHIP, CHIP_ATIVO, CHIP_INATIVO } from './estilos';
import type { Montagem } from './useMontagem';

interface PainelEscalacaoProps {
  montagem: Montagem;
  /** Toque numa vaga vazia. */
  onVaga: (posicao: Posicao) => void;
}

const multiplicador = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });

function semRepetidas(erros: ErroEscalacao[]): string[] {
  return [...new Set(erros.map((e) => e.mensagem))];
}

/** Campo, saldo, pendências e o botão de salvar. */
export function PainelEscalacao({ montagem, onVaga }: PainelEscalacaoProps) {
  const { aberto, escalacao, regras, resultado, errosServidor, escalados, vagas, saldo } = montagem;
  const problemas = aberto ? [...errosServidor, ...resultado.erros] : [];
  const pendencias = semRepetidas(problemas);
  const avisos = aberto ? resultado.avisos : escalacao.avisos;
  const doAtleta = (id: number) =>
    semRepetidas([...problemas, ...avisos].filter((e) => e.atletaId === id));
  const vagasComErro = new Set(
    errosServidor.flatMap((e) => (e.vaga && e.atletaId === null ? [e.vaga] : [])),
  );
  const ordenados = POSICOES.flatMap((p) => escalados.filter((a) => a.posicao === p));

  return (
    <div className="flex flex-col gap-4">
      <ContagemFechamento status={montagem.status} aberto={aberto} fechaEm={montagem.fechaEm} />
      {!aberto && escalados.length === 0 && (
        <Aviso tipo="erro">Você não escalou nesta rodada. Espere o mercado reabrir.</Aviso>
      )}

      <div role="group" aria-label="Esquema" className="grid grid-cols-4 gap-2">
        {regras.esquemas.map(({ codigo }) => {
          const ativo = codigo === montagem.esquema;
          return (
            <button
              key={codigo}
              type="button"
              aria-pressed={ativo}
              disabled={!aberto}
              className={`${CHIP} px-2 ${ativo ? CHIP_ATIVO : CHIP_INATIVO}`}
              onClick={() => montagem.mudarEsquema(codigo)}
            >
              {codigo}
            </button>
          );
        })}
      </div>

      <dl className="grid grid-cols-3 gap-2 rounded-md border border-border bg-surface p-3 text-sm tabular-nums">
        {(
          [
            ['Patrimônio', montagem.patrimonio],
            ['Time', montagem.custo],
            ['Saldo', saldo],
          ] as const
        ).map(([rotulo, valor]) => (
          <div key={rotulo} className="min-w-0">
            <dt className="text-xs text-text-muted">{rotulo}</dt>
            <dd
              className={`font-bold ${
                rotulo !== 'Saldo' ? 'text-text' : saldo < 0 ? 'text-danger' : 'text-success'
              }`}
            >
              {formatarCartoletas(valor)}
            </dd>
          </div>
        ))}
      </dl>

      {!aberto && escalacao.pontos !== null && (
        <p className="font-semibold text-text">
          Pontos na rodada: {formatarPontos(escalacao.pontos)}
        </p>
      )}

      {vagas && (
        <CampoFutebol
          vagas={vagas}
          escalados={escalados}
          capitaoId={montagem.capitaoId}
          somenteLeitura={!aberto}
          atletasComErro={
            new Set(problemas.flatMap((e) => (e.atletaId === null ? [] : [e.atletaId])))
          }
          vagasComErro={vagasComErro}
          onVaga={onVaga}
          onAtleta={montagem.tornarCapitao}
        />
      )}

      {aberto && (
        <>
          <p className="text-xs text-text-muted">
            Toque num espaço vazio para abrir o mercado da posição. Toque num jogador para torná-lo
            capitão (×{multiplicador.format(regras.config.multiplicadorCapitao)}).
          </p>
          {escalacao.copiada && !montagem.alterado && (
            <p className="text-sm text-text-muted">
              Time repetido da rodada anterior. Se você não mexer, ele vale para esta.
            </p>
          )}
          {montagem.erroSalvar && <Aviso tipo="erro">{montagem.erroSalvar}</Aviso>}
          {pendencias.length > 0 && (
            <ul
              aria-label="Pendências"
              className="flex list-disc flex-col gap-1 pl-5 text-sm font-semibold text-danger"
            >
              {pendencias.map((mensagem) => (
                <li key={mensagem}>{mensagem}</li>
              ))}
            </ul>
          )}
          {montagem.salvo && !montagem.alterado && (
            <Aviso tipo="sucesso">Time salvo para a rodada {escalacao.rodada}.</Aviso>
          )}
          {montagem.alterado && (
            <p className="text-sm text-text-muted">Há alterações que ainda não foram salvas.</p>
          )}
          <div className="flex gap-3">
            <button
              type="button"
              className={BOTAO_SECUNDARIO}
              disabled={escalados.length === 0 || montagem.salvando}
              onClick={montagem.limpar}
            >
              Limpar
            </button>
            <button
              type="button"
              className={`${BOTAO_PRIMARIO} flex-1`}
              disabled={resultado.erros.length > 0 || montagem.salvando}
              onClick={montagem.salvar}
            >
              {montagem.salvando ? 'Salvando…' : 'Salvar time'}
            </button>
          </div>
        </>
      )}
      {!aberto && montagem.erroSalvar && <Aviso tipo="erro">{montagem.erroSalvar}</Aviso>}

      {ordenados.length > 0 && (
        <Card title={`Escalados (${ordenados.length})`}>
          <ul className="flex flex-col divide-y divide-border">
            {ordenados.map((atleta) => (
              <li key={atleta.id} className="flex items-center gap-3 py-2">
                <span className="w-8 shrink-0 text-xs font-bold text-text-muted">
                  {atleta.posicao}
                </span>
                <div className="min-w-0 flex-1 text-sm">
                  <p className="truncate font-semibold text-text">
                    {atleta.apelido}
                    {atleta.id === montagem.capitaoId && ' (C)'}
                  </p>
                  <p className="flex flex-wrap items-center gap-x-2 text-xs text-text-muted tabular-nums">
                    <span>{atleta.clube?.abreviacao ?? 'sem clube'}</span>
                    <span>
                      {atleta.preco === null ? 'sem preço' : formatarCartoletas(atleta.preco)}
                    </span>
                    <StatusBadge status={atleta.status} />
                  </p>
                  {doAtleta(atleta.id).map((mensagem) => (
                    <p
                      key={mensagem}
                      className={`text-xs ${
                        problemas.some((e) => e.mensagem === mensagem)
                          ? 'text-danger'
                          : 'text-warning'
                      }`}
                    >
                      {mensagem}
                    </p>
                  ))}
                </div>
                {aberto && (
                  <button
                    type="button"
                    aria-label={`Tirar ${atleta.apelido} do time`}
                    className="flex size-11 shrink-0 items-center justify-center rounded-full text-danger transition-colors hover:bg-surface-2"
                    onClick={() => montagem.remover(atleta.id)}
                  >
                    <Trash2 size={20} aria-hidden="true" />
                  </button>
                )}
              </li>
            ))}
          </ul>
        </Card>
      )}
    </div>
  );
}
