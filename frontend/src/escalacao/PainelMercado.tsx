import { Minus, Plus, SlidersHorizontal } from 'lucide-react';
import { useMemo, useState, type ReactNode } from 'react';
import type { AtletaMercado, StatusAtleta } from '../api/mercado';
import { POSICOES, type Posicao } from '../api/regras';
import { AvatarIniciais } from '../components/AvatarIniciais';
import { ContagemFechamento } from '../components/ContagemFechamento';
import { ErroCarregar } from '../components/ErroCarregar';
import { Esqueleto } from '../components/Esqueleto';
import { BOTAO_SECUNDARIO, Campo, Selecao } from '../components/Form';
import { StatusBadge } from '../components/StatusBadge';
import { formatarCartoletas, formatarPontos, formatarVariacao } from '../lib/formato';
import { CHIP, CHIP_ATIVO, CHIP_INATIVO } from './estilos';
import { filtrar, FILTROS_PADRAO, ORDENS, type Ordem } from './filtros';
import type { Montagem } from './useMontagem';
import { indisponivel, somar } from './validador';

interface PainelMercadoProps {
  montagem: Montagem;
  posicao: Posicao | null;
  onPosicao: (posicao: Posicao | null) => void;
  onEscalar: (atleta: AtletaMercado) => void;
  /** Escolhendo o reserva da posição (#55): o botão põe no banco. */
  modoReserva?: boolean;
  /** Veio de uma vaga do campo e volta para ela ao escalar. */
  voltaAoCampo: boolean;
  /** Tabela na web, ao lado do campo; cards no celular. */
  formato: 'cards' | 'tabela';
}

/** Quantos atletas aparecem por vez. */
const POR_VEZ = 30;

const STATUS: [StatusAtleta, string][] = [
  ['PROVAVEL', 'Provável'],
  ['DUVIDA', 'Dúvida'],
  ['SUSPENSO', 'Suspenso'],
  ['CONTUNDIDO', 'Contundido'],
  ['NULO', 'Nulo'],
];

/** Atletas à venda, com filtros e o motivo de cada um não poder ser escalado. */
export function PainelMercado({
  montagem,
  posicao,
  onPosicao,
  onEscalar,
  modoReserva = false,
  voltaAoCampo,
  formato,
}: PainelMercadoProps) {
  const { aberto, vagas, escalados, reservas, saldo, esquema, atletas: consulta } = montagem;
  const reservaAtual = modoReserva ? reservas.find((r) => r.posicao === posicao) : undefined;
  const [busca, setBusca] = useState('');
  const [ordem, setOrdem] = useState<Ordem>('preco');
  const [clube, setClube] = useState('');
  // Voltam ao padrão a cada visita (#63): o estado vive enquanto a tela está montada.
  const [status, setStatus] = useState<StatusAtleta | ''>(FILTROS_PADRAO.status);
  const [soEscalaveis, setSoEscalaveis] = useState<boolean>(FILTROS_PADRAO.soEscalaveis);

  const atletas = consulta.data;
  const clubes = useMemo(() => {
    const porId = new Map<number, string>();
    for (const a of atletas ?? []) if (a.clube) porId.set(a.clube.id, a.clube.nome);
    return [...porId].sort(([, a], [, b]) => a.localeCompare(b, 'pt-BR'));
  }, [atletas]);
  const dentro = (atleta: AtletaMercado) =>
    modoReserva
      ? reservas.some((r) => r.id === atleta.id)
      : escalados.some((a) => a.id === atleta.id);
  // O motivo de cada atleta não poder entrar (o mesmo erro do backend), calculado uma vez por render: serve ao
  // filtro de escaláveis e ao aviso de cada card. Com o mercado fechado, ninguém está bloqueado.
  const bloqueios = new Map(
    aberto
      ? (atletas ?? []).map((atleta) => [
          atleta.id,
          dentro(atleta)
            ? null
            : modoReserva
              ? montagem.bloqueioReserva(atleta)
              : montagem.bloqueio(atleta),
        ])
      : [],
  );
  const bloqueio = (atleta: AtletaMercado) => bloqueios.get(atleta.id) ?? null;
  const { lista, ocultos } = filtrar(
    atletas ?? [],
    {
      posicao,
      clubeId: clube ? Number(clube) : null,
      status: status || null,
      busca,
      ordem,
      soEscalaveis,
    },
    (atleta) => bloqueio(atleta) !== null,
    // Quem já está no time ou no banco nunca some por status ou bloqueio: é por aqui que se tira com o "−".
    dentro,
  );
  const filtrosAtivos = [busca.trim(), clube, status].filter(Boolean).length;
  const timeCompleto =
    !modoReserva &&
    vagas !== null &&
    escalados.length === Object.values(vagas).reduce((total, n) => total + n, 0);

  function chip(valor: Posicao | null, texto: string) {
    const ativo = valor === posicao;
    return (
      <button
        key={texto}
        type="button"
        aria-pressed={ativo}
        className={`${CHIP} px-3 ${ativo ? CHIP_ATIVO : CHIP_INATIVO}`}
        onClick={() => onPosicao(valor)}
      >
        {texto}
      </button>
    );
  }

  return (
    <div className="@container flex flex-col gap-4">
      {formato === 'cards' && (
        <>
          <ContagemFechamento status={montagem.status} aberto={aberto} fechaEm={montagem.fechaEm} />
          <p className={`font-bold tabular-nums ${saldo < 0 ? 'text-danger' : 'text-success'}`}>
            Saldo {formatarCartoletas(saldo)}
          </p>
        </>
      )}

      <div role="group" aria-label="Filtrar por posição" className="flex flex-wrap gap-2">
        {chip(null, 'Todos')}
        {POSICOES.filter((p) => vagas?.[p] || p === posicao).map((p) =>
          chip(p, `${p} ${escalados.filter((a) => a.posicao === p).length}/${vagas?.[p] ?? 0}`),
        )}
      </div>
      {/* Recolhido no celular, para a lista aparecer sem rolar. */}
      <details open={formato === 'tabela'}>
        <summary className="flex min-h-touch cursor-pointer items-center gap-2 text-sm font-semibold text-text">
          <SlidersHorizontal size={18} aria-hidden="true" />
          Filtros e ordenação{filtrosAtivos > 0 && ` (${filtrosAtivos})`}
        </summary>
        <div className="grid grid-cols-2 gap-2">
          <Campo
            label="Buscar"
            type="search"
            placeholder="Nome"
            value={busca}
            onChange={(e) => setBusca(e.target.value)}
          />
          <Selecao
            label="Ordenar por"
            value={ordem}
            onChange={(e) => setOrdem(e.target.value as Ordem)}
          >
            {ORDENS.map(({ valor, texto }) => (
              <option key={valor} value={valor}>
                {texto}
              </option>
            ))}
          </Selecao>
          <Selecao label="Clube" value={clube} onChange={(e) => setClube(e.target.value)}>
            <option value="">Todos</option>
            {clubes.map(([id, nome]) => (
              <option key={id} value={id}>
                {nome}
              </option>
            ))}
          </Selecao>
          <Selecao
            label="Status"
            value={status}
            onChange={(e) => setStatus(e.target.value as StatusAtleta | '')}
          >
            <option value="">Todos</option>
            {STATUS.map(([valor, texto]) => (
              <option key={valor} value={valor}>
                {texto}
              </option>
            ))}
          </Selecao>
        </div>
      </details>

      <p className="text-xs text-text-muted">
        {!aberto
          ? 'Mercado fechado: não dá para mudar o time agora.'
          : modoReserva && posicao
            ? `Escolha o reserva de ${posicao}: até o preço do titular mais barato da posição.${reservaAtual ? ` Hoje: ${reservaAtual.apelido}.` : ''}`
            : voltaAoCampo && posicao
              ? `Escolha um ${posicao} para o espaço vazio: você volta ao campo ao escalar.`
              : timeCompleto
                ? 'Seu time está completo. Toque num jogador do campo para trocar.'
                : 'Toque em + para escalar.'}
      </p>

      {consulta.isError && !atletas ? (
        <ErroCarregar
          mensagem="Não foi possível carregar o mercado."
          onTentar={() => void consulta.refetch()}
        />
      ) : !atletas ? (
        <Esqueleto alturas={['h-24', 'h-24', 'h-24', 'h-24']} />
      ) : lista.length === 0 ? (
        <p className="rounded-lg border border-dashed border-border bg-surface p-5 text-sm text-text-muted">
          {atletas.length === 0
            ? 'O mercado desta rodada ainda não tem atletas.'
            : ocultos > 0
              ? 'Nenhum atleta que você possa escalar com esses filtros.'
              : 'Nenhum atleta com esses filtros.'}
        </p>
      ) : (
        <Lista
          key={[posicao, clube, status, ordem, busca, soEscalaveis].join('|')}
          atletas={lista}
          formato={formato}
          item={(atleta) => {
            const estaDentro = dentro(atleta);
            const motivo = bloqueio(atleta);
            return {
              dentro: estaDentro,
              motivo: motivo && {
                detalhe: motivo.mensagem,
                texto: textoBloqueio(motivo.codigo, motivo.mensagem, atleta),
              },
              acao: aberto && (
                <BotaoAtleta
                  atleta={atleta}
                  dentro={estaDentro}
                  bloqueado={motivo !== null}
                  reserva={modoReserva}
                  onClick={() =>
                    estaDentro
                      ? modoReserva
                        ? montagem.removerReserva(atleta.id)
                        : montagem.remover(atleta.id)
                      : onEscalar(atleta)
                  }
                />
              ),
            };
          }}
        />
      )}

      {aberto && atletas && (soEscalaveis ? ocultos > 0 : true) && (
        <p className="flex flex-wrap items-center gap-x-2 text-sm text-text-muted">
          {soEscalaveis &&
            `${ocultos} ${ocultos === 1 ? 'atleta que você não pode escalar agora está oculto' : 'atletas que você não pode escalar agora estão ocultos'}.`}
          <button
            type="button"
            className="min-h-touch font-semibold text-primary underline-offset-2 hover:underline"
            onClick={() => setSoEscalaveis(!soEscalaveis)}
          >
            {soEscalaveis ? 'Mostrar todos' : 'Mostrar só quem posso escalar'}
          </button>
        </p>
      )}
    </div>
  );

  /** Versão curta do erro do backend, para caber no card. */
  function textoBloqueio(codigo: string, mensagem: string, atleta: AtletaMercado): string {
    switch (codigo) {
      case 'ESQUEMA_POSICAO':
      case 'TECNICO_UNICO':
        return vagas?.[atleta.posicao]
          ? `Posição completa no ${esquema}`
          : `O ${esquema} não tem ${atleta.posicao}`;
      case 'PATRIMONIO_INSUFICIENTE':
        return `Faltam ${formatarCartoletas(somar([atleta.preco, -saldo]))}`;
      default:
        return mensagem;
    }
  }
}

interface Item {
  dentro: boolean;
  motivo: { texto: string; detalhe: string } | null;
  acao: ReactNode;
}

interface ListaProps {
  atletas: AtletaMercado[];
  formato: 'cards' | 'tabela';
  item: (atleta: AtletaMercado) => Item;
}

function Lista({ atletas, formato, item }: ListaProps) {
  const [limite, setLimite] = useState(POR_VEZ);
  const visiveis = atletas.slice(0, limite);
  const faltam = atletas.length - visiveis.length;
  return (
    <>
      {formato === 'cards' ? (
        <ul className="flex flex-col gap-3">
          {visiveis.map((atleta) => (
            <CardAtleta key={atleta.id} atleta={atleta} {...item(atleta)} />
          ))}
        </ul>
      ) : (
        <table className="w-full table-fixed rounded-lg border border-border bg-surface text-sm shadow-sm">
          <thead className="text-left text-xs text-text-muted">
            <tr>
              <th scope="col" className="p-2 font-semibold">
                Atleta
              </th>
              <th scope="col" className="w-14 py-2 text-right font-semibold">
                C$
              </th>
              <th scope="col" className="hidden w-12 py-2 text-right font-semibold @sm:table-cell">
                Méd.
              </th>
              <th scope="col" className="hidden w-12 py-2 text-right font-semibold @sm:table-cell">
                Últ.
              </th>
              <th scope="col" className="w-14">
                <span className="sr-only">Escalar</span>
              </th>
            </tr>
          </thead>
          <tbody className="divide-y divide-border">
            {visiveis.map((atleta) => (
              <LinhaAtleta key={atleta.id} atleta={atleta} {...item(atleta)} />
            ))}
          </tbody>
        </table>
      )}
      {faltam > 0 && (
        <button
          type="button"
          className={BOTAO_SECUNDARIO}
          onClick={() => setLimite(limite + POR_VEZ)}
        >
          Mostrar mais ({faltam})
        </button>
      )}
    </>
  );
}

interface BotaoAtletaProps {
  atleta: AtletaMercado;
  dentro: boolean;
  bloqueado: boolean;
  /** Põe no banco (ou tira dele) em vez de escalar. */
  reserva?: boolean;
  onClick: () => void;
}

function BotaoAtleta({ atleta, dentro, bloqueado, reserva = false, onClick }: BotaoAtletaProps) {
  const Icone = dentro ? Minus : Plus;
  const acao = reserva
    ? dentro
      ? `Tirar ${atleta.apelido} do banco`
      : `Pôr ${atleta.apelido} no banco`
    : `${dentro ? 'Tirar' : 'Escalar'} ${atleta.apelido}`;
  return (
    <button
      type="button"
      aria-label={acao}
      aria-describedby={`motivo-${atleta.id}`}
      disabled={bloqueado}
      className={`flex size-11 shrink-0 items-center justify-center rounded-full disabled:opacity-50 ${
        dentro ? 'bg-surface-2 text-danger' : 'bg-primary text-on-primary'
      }`}
      onClick={onClick}
    >
      <Icone size={22} aria-hidden="true" />
    </button>
  );
}

/** Por que não dá para escalar ou, se dá, o aviso de quem deve ficar fora do jogo. */
function Motivo({ atleta, dentro, motivo }: { atleta: AtletaMercado } & Omit<Item, 'acao'>) {
  const aviso = !dentro && indisponivel(atleta.status);
  return (
    <p
      id={`motivo-${atleta.id}`}
      title={motivo?.detalhe}
      className={`text-xs ${motivo ? 'text-danger' : 'text-warning'}`}
    >
      {motivo?.texto ?? (aviso ? 'Indisponível: pontua 0 se não jogar' : null)}
    </p>
  );
}

function Variacao({ valor }: { valor: number }) {
  if (valor === 0) return <span className="text-text-muted">{formatarVariacao(0)}</span>;
  return (
    <span className={valor > 0 ? 'text-success' : 'text-danger'}>
      {valor > 0 ? '▲' : '▼'} {formatarVariacao(valor)}
    </span>
  );
}

function resumo({ clube, posicao, confronto }: AtletaMercado): string {
  const jogo = confronto
    ? ` · vs ${confronto.adversario.abreviacao} (${confronto.mandante ? 'casa' : 'fora'})`
    : '';
  return `${clube?.abreviacao ?? '–'} · ${posicao}${jogo}`;
}

function CardAtleta({ atleta, dentro, motivo, acao }: { atleta: AtletaMercado } & Item) {
  return (
    <li
      className={`flex items-center gap-3 rounded-lg bg-surface p-3 shadow-sm ${
        dentro ? 'border-2 border-primary' : 'border border-border'
      }`}
    >
      <AvatarIniciais nome={atleta.apelido} className="size-11" />
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <div className="flex items-center gap-2">
          <span className="truncate font-bold text-text">{atleta.apelido}</span>
          <span className="shrink-0">
            <StatusBadge status={atleta.status} />
          </span>
        </div>
        <p className="truncate text-xs text-text-muted">{resumo(atleta)}</p>
        <p className="flex flex-wrap gap-x-3 text-sm tabular-nums">
          <strong className={motivo?.texto.startsWith('Faltam') ? 'text-danger' : 'text-text'}>
            {formatarCartoletas(atleta.preco)}
          </strong>
          <Variacao valor={atleta.variacao} />
          <span className="text-text-muted">méd {formatarPontos(atleta.media)}</span>
          <span className="text-text-muted">últ {formatarPontos(atleta.ultimaPontuacao)}</span>
        </p>
        <Motivo atleta={atleta} dentro={dentro} motivo={motivo} />
      </div>
      {acao}
    </li>
  );
}

function LinhaAtleta({ atleta, dentro, motivo, acao }: { atleta: AtletaMercado } & Item) {
  return (
    <tr className={dentro ? 'bg-surface-2' : ''}>
      <td className="p-2">
        <p className="truncate font-bold text-text">{atleta.apelido}</p>
        <p className="truncate text-xs text-text-muted">{resumo(atleta)}</p>
        {/* Na coluna estreita, a média e a última pontuação vêm para cá. */}
        <p className="text-xs text-text-muted tabular-nums @sm:hidden">
          méd {formatarPontos(atleta.media)} · últ {formatarPontos(atleta.ultimaPontuacao)}
        </p>
        <StatusBadge status={atleta.status} />
        <Motivo atleta={atleta} dentro={dentro} motivo={motivo} />
      </td>
      <td className="text-right tabular-nums">
        <strong className="text-text">{formatarPontos(atleta.preco)}</strong>
        <span className="block text-xs">
          <Variacao valor={atleta.variacao} />
        </span>
      </td>
      <td className="hidden text-right text-text-muted tabular-nums @sm:table-cell">
        {formatarPontos(atleta.media)}
      </td>
      <td className="hidden text-right text-text-muted tabular-nums @sm:table-cell">
        {formatarPontos(atleta.ultimaPontuacao)}
      </td>
      <td className="pl-2">{acao}</td>
    </tr>
  );
}
