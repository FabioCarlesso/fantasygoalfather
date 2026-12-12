import { ChevronDown, Plus, Trash2 } from 'lucide-react';
import { useCallback, useState } from 'react';
import { POSICOES, type Posicao } from '../api/regras';
import type { ErroEscalacao } from '../api/times';
import { Card } from '../components/Card';
import { Aviso, BOTAO_PRIMARIO, BOTAO_SECUNDARIO, Selecao } from '../components/Form';
import { StatusBadge } from '../components/StatusBadge';
import { useIsWeb } from '../layout/useMediaQuery';
import { formatarCartoletas, formatarPontos } from '../lib/formato';
import { CampoFutebol } from './CampoFutebol';
import { CHIP, CHIP_ATIVO, CHIP_INATIVO } from './estilos';
import { MenuAtleta } from './MenuAtleta';
import { textoSaidas, type Rascunho } from './rascunho';
import type { Montagem } from './useMontagem';
import { TECNICO } from './validador';

interface PainelEscalacaoProps {
  montagem: Montagem;
  /** Toque numa vaga vazia. */
  onVaga: (posicao: Posicao) => void;
  /** Toque numa vaga do banco de reservas. */
  onReserva: (posicao: Posicao) => void;
}

const multiplicador = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });

function semRepetidas(erros: ErroEscalacao[]): string[] {
  return [...new Set(erros.map((e) => e.mensagem))];
}

/** Troca de esquema que tirou alguém: o aviso vale enquanto o rascunho for o da troca. */
interface TrocaDesfazivel {
  texto: string;
  depois: Rascunho;
  desfazer: () => void;
}

/** Campo, saldo, pendências e o botão de salvar. */
export function PainelEscalacao({ montagem, onVaga, onReserva }: PainelEscalacaoProps) {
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

  const isWeb = useIsWeb();
  // Jogador do campo com o menu de ações aberto (#62) e onde ele está na tela.
  const [menu, setMenu] = useState<{ id: number; ancora: DOMRect } | null>(null);
  const fecharMenu = useCallback(() => setMenu(null), []);
  const noMenu = aberto && menu ? escalados.find((a) => a.id === menu.id) : undefined;
  const [troca, setTroca] = useState<TrocaDesfazivel | null>(null);
  const trocaVisivel = troca && troca.depois === montagem.atual ? troca : null;
  const comPendencia = ordenados.filter((a) => doAtleta(a.id).length > 0);
  const comErro = comPendencia.some((a) => problemas.some((e) => e.atletaId === a.id));

  function mudarEsquema(codigo: string) {
    const resultado = montagem.mudarEsquema(codigo);
    const saiu = resultado && resultado.atletas.length + resultado.reservas.length > 0;
    setTroca(
      saiu
        ? {
            texto: textoSaidas(resultado.atletas, resultado.reservas),
            depois: resultado.depois,
            desfazer: resultado.desfazer,
          }
        : null,
    );
  }

  return (
    <div className="flex flex-col gap-4">
      {!aberto && escalados.length === 0 && (
        <Aviso tipo="erro">Você não escalou nesta rodada. Espere o mercado reabrir.</Aviso>
      )}

      <div className="flex flex-col gap-1">
        <div className="flex items-center justify-between gap-3">
          <Selecao
            label="Esquema"
            inline
            className="w-auto font-bold"
            value={montagem.esquema}
            disabled={!aberto}
            onChange={(e) => mudarEsquema(e.target.value)}
          >
            {regras.esquemas.map(({ codigo }) => (
              <option key={codigo} value={codigo}>
                {codigo}
              </option>
            ))}
          </Selecao>
          <p className="flex flex-col items-end tabular-nums">
            <span className="text-xs text-text-muted">Saldo</span>
            <strong className={`text-lg ${saldo < 0 ? 'text-danger' : 'text-success'}`}>
              {formatarCartoletas(saldo)}
            </strong>
          </p>
        </div>
        <p className="text-xs text-text-muted tabular-nums">
          Patrimônio {formatarCartoletas(montagem.patrimonio)} · Time{' '}
          {formatarCartoletas(montagem.custo)}
        </p>
      </div>

      {trocaVisivel && (
        <div
          role="status"
          className="flex items-center gap-3 rounded-lg border border-warning bg-surface p-3 text-sm text-text shadow-sm"
        >
          <p className="min-w-0 flex-1">{trocaVisivel.texto}</p>
          <button
            type="button"
            className={BOTAO_SECUNDARIO}
            onClick={() => {
              trocaVisivel.desfazer();
              setTroca(null);
            }}
          >
            Desfazer
          </button>
        </div>
      )}

      {(escalacao.creditos ?? []).map(({ valor, motivo }) => (
        <Aviso key={`${motivo}-${valor}`} tipo="sucesso">
          +{formatarCartoletas(valor)} no patrimônio: {motivo} (rodada {escalacao.rodada})
        </Aviso>
      ))}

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
          onAtleta={(id, ancora) => setMenu({ id, ancora })}
        />
      )}
      {menu && noMenu && (
        <MenuAtleta
          atleta={noMenu}
          doMercado={montagem.atletas.data?.find((a) => a.id === noMenu.id)}
          capitao={noMenu.id === montagem.capitaoId}
          podeSerCapitao={noMenu.posicao !== TECNICO}
          multiplicador={multiplicador.format(regras.config.multiplicadorCapitao)}
          mensagens={doAtleta(noMenu.id).map((texto) => ({
            texto,
            erro: problemas.some((e) => e.mensagem === texto),
          }))}
          formato={isWeb ? 'popover' : 'folha'}
          ancora={menu.ancora}
          onCapitao={() => {
            montagem.tornarCapitao(noMenu.id);
            fecharMenu();
          }}
          onRemover={() => {
            montagem.remover(noMenu.id);
            fecharMenu();
          }}
          onTrocar={() => {
            // Sai antes: o saldo liberado já vale para escolher o substituto.
            montagem.remover(noMenu.id);
            fecharMenu();
            onVaga(noMenu.posicao);
          }}
          onFechar={fecharMenu}
        />
      )}

      {montagem.reservasLigadas && vagas && (
        <BancoReservas
          montagem={montagem}
          onReserva={onReserva}
          problemas={problemas}
          mensagens={doAtleta}
        />
      )}

      {aberto && (
        <>
          <p className="text-xs text-text-muted">
            Toque num espaço vazio para abrir o mercado da posição. Toque num jogador para ver as
            ações: capitão (×{multiplicador.format(regras.config.multiplicadorCapitao)}), remover ou
            trocar.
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
        <Card as="details" className="group">
          <summary className="flex min-h-touch cursor-pointer list-none items-center gap-2 text-lg font-semibold text-text [&::-webkit-details-marker]:hidden">
            <span className="flex-1">Escalados ({ordenados.length})</span>
            {comPendencia.length > 0 && (
              <span className={`text-sm font-semibold ${comErro ? 'text-danger' : 'text-warning'}`}>
                {comPendencia.length} com pendência
              </span>
            )}
            <ChevronDown
              size={20}
              aria-hidden="true"
              className="shrink-0 text-text-muted transition-transform group-open:rotate-180"
            />
          </summary>
          <ul className="mt-2 flex flex-col divide-y divide-border">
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

interface BancoReservasProps {
  montagem: Montagem;
  onReserva: (posicao: Posicao) => void;
  problemas: ErroEscalacao[];
  mensagens: (id: number) => string[];
}

/**
 * Banco de reservas (#55): uma vaga por posição de jogador do esquema. O reserva entra no lugar do titular
 * da posição que não entrar em campo, se fizer mais pontos. Não entra no custo do time.
 */
function BancoReservas({ montagem, onReserva, problemas, mensagens }: BancoReservasProps) {
  const { aberto, vagas, reservas, escalados, escalacao } = montagem;
  const posicoes = POSICOES.filter((p) => p !== 'TEC' && (vagas?.[p] ?? 0) > 0);
  const nome = (id: number) => escalados.find((a) => a.id === id)?.apelido ?? 'o titular';
  const substituiu = new Map((escalacao.reservas ?? []).map((r) => [r.id, r.substituiu]));
  if (!aberto && reservas.length === 0) return null;

  return (
    <Card title="Banco de reservas">
      <p className="mb-2 text-xs text-text-muted">
        O reserva entra no lugar do titular da posição que não entrar em campo, se fizer mais
        pontos. Pode custar até o preço do titular mais barato da posição e não entra no custo do
        time.
        {montagem.luxoLigado &&
          ' O reserva de luxo entra até no lugar de quem jogou: substitui o titular da posição que fizer menos pontos que ele.'}
      </p>
      <ul className="flex flex-col divide-y divide-border">
        {posicoes.map((posicao) => {
          const reserva = reservas.find((r) => r.posicao === posicao);
          if (!reserva) {
            return aberto ? (
              <li key={posicao} className="flex items-center gap-3 py-2">
                <span className="w-8 shrink-0 text-xs font-bold text-text-muted">{posicao}</span>
                <button
                  type="button"
                  className="flex min-h-touch flex-1 items-center gap-2 rounded-md border border-dashed border-border px-3 text-sm text-text-muted hover:bg-surface-2"
                  onClick={() => onReserva(posicao)}
                >
                  <Plus size={18} aria-hidden="true" />
                  Adicionar reserva de {posicao}
                </button>
              </li>
            ) : null;
          }
          const entrou = substituiu.get(reserva.id);
          const luxo = reserva.id === montagem.reservaLuxo;
          return (
            <li key={posicao} className="flex items-center gap-3 py-2">
              <span className="w-8 shrink-0 text-xs font-bold text-text-muted">{posicao}</span>
              <div className="min-w-0 flex-1 text-sm">
                <p className="truncate font-semibold text-text">
                  {reserva.apelido}
                  {luxo && ' (luxo)'}
                </p>
                <p className="flex flex-wrap items-center gap-x-2 text-xs text-text-muted tabular-nums">
                  <span>{reserva.clube?.abreviacao ?? 'sem clube'}</span>
                  <span>
                    {reserva.preco === null ? 'sem preço' : formatarCartoletas(reserva.preco)}
                  </span>
                  <StatusBadge status={reserva.status} />
                  {!aberto && reserva.pontos !== null && (
                    <span>{formatarPontos(reserva.pontos)} pts</span>
                  )}
                </p>
                {!aberto && entrou != null && (
                  <p className="text-xs font-semibold text-success">
                    Entrou no lugar de {nome(entrou)}
                    {luxo && ' (reserva de luxo)'}
                  </p>
                )}
                {aberto && montagem.luxoLigado && (
                  <button
                    type="button"
                    aria-pressed={luxo}
                    aria-label={
                      luxo
                        ? `Desmarcar ${reserva.apelido} como reserva de luxo`
                        : `Marcar ${reserva.apelido} como reserva de luxo`
                    }
                    className={`${CHIP} mt-1 px-3 text-sm ${luxo ? CHIP_ATIVO : CHIP_INATIVO}`}
                    onClick={() => montagem.alternarLuxo(reserva.id)}
                  >
                    {luxo ? 'Reserva de luxo' : 'Tornar luxo'}
                  </button>
                )}
                {mensagens(reserva.id).map((mensagem) => (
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
                <>
                  <button
                    type="button"
                    className="min-h-touch shrink-0 rounded-md px-2 text-sm font-semibold text-primary hover:bg-surface-2"
                    onClick={() => onReserva(posicao)}
                  >
                    Trocar
                  </button>
                  <button
                    type="button"
                    aria-label={`Tirar ${reserva.apelido} do banco`}
                    className="flex size-11 shrink-0 items-center justify-center rounded-full text-danger transition-colors hover:bg-surface-2"
                    onClick={() => montagem.removerReserva(reserva.id)}
                  >
                    <Trash2 size={20} aria-hidden="true" />
                  </button>
                </>
              )}
            </li>
          );
        })}
      </ul>
    </Card>
  );
}
