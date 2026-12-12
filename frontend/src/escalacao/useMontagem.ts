import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useMemo } from 'react';
import { ApiError, mensagemDeErro } from '../api/client';
import { atletasMercadoQuery, statusMercadoQuery, type AtletaMercado } from '../api/mercado';
import { regrasQuery } from '../api/regras';
import {
  meuTimeQuery,
  minhaEscalacaoQuery,
  salvarEscalacao,
  semTime,
  type ErroEscalacao,
} from '../api/times';
import {
  adicionar,
  adicionarReserva,
  alternarCapitao,
  atletaDoMercado,
  atualizar,
  candidato,
  esquemaInicial,
  limpar,
  rascunhoDaEscalacao,
  remover,
  removerReserva,
  alternarLuxo,
  saidas,
  trocarEsquema,
  type Rascunho,
} from './rascunho';
import { useMercado } from './useMercado';
import { useRascunho } from './useRascunho';
import { bloqueioParaEscalar, bloqueioParaReserva, somar, validar } from './validador';

/** `erros` do 422 da escalação. */
function errosDoServidor(erro: unknown): ErroEscalacao[] {
  if (!(erro instanceof ApiError) || erro.status !== 422) return [];
  return Array.isArray(erro.corpo?.erros) ? (erro.corpo.erros as ErroEscalacao[]) : [];
}

/** Tudo o que as telas /mercado e /escalacao precisam: dados, rascunho, validação e ações. */
export function useMontagem() {
  const queryClient = useQueryClient();
  const { consulta: consultaStatus, status, fechaEm, aberto } = useMercado();
  const consultaTime = useQuery(meuTimeQuery);
  const consultaRegras = useQuery(regrasQuery);
  const consultaEscalacao = useQuery({
    ...minhaEscalacaoQuery,
    enabled: consultaTime.data !== undefined,
  });
  const consultaAtletas = useQuery(atletasMercadoQuery(status?.rodada));

  const regras = consultaRegras.data;
  const escalacao = consultaEscalacao.data;
  const { rascunho, gravar, ler } = useRascunho(escalacao);

  // Virou a rodada ou o mercado: a escalação guardada ficou velha.
  const rodada = status?.rodada;
  const rodadaEscalacao = escalacao?.rodada;
  useEffect(() => {
    if (rodada !== undefined && rodadaEscalacao !== undefined && rodada !== rodadaEscalacao) {
      void queryClient.invalidateQueries({ queryKey: minhaEscalacaoQuery.queryKey });
    }
  }, [rodada, rodadaEscalacao, queryClient]);

  const salvamento = useMutation({
    mutationFn: (pedido: Rascunho) =>
      salvarEscalacao({
        esquema: pedido.esquema,
        atletas: pedido.atletas.map((a) => a.id),
        capitao: pedido.capitaoId,
        reservas: pedido.reservas.map((r) => r.id),
        reservaLuxo: pedido.reservaLuxo ?? null,
      }),
    onSuccess: (salva, pedido) => {
      queryClient.setQueryData(minhaEscalacaoQuery.queryKey, salva);
      // Se o participante mexeu no time enquanto salvava, a alteração continua no rascunho.
      if (ler() === pedido) gravar(null);
    },
    onError: (erro, pedido) => {
      if (erro instanceof ApiError && erro.status === 423) {
        // Fechou antes do que este aparelho sabia: trava a tela já e confirma com o servidor.
        queryClient.setQueryData(
          statusMercadoQuery.queryKey,
          (atual) => atual && { ...atual, aberto: false },
          { updatedAt: consultaStatus.dataUpdatedAt },
        );
        void queryClient.invalidateQueries({ queryKey: statusMercadoQuery.queryKey });
        void queryClient.invalidateQueries({ queryKey: minhaEscalacaoQuery.queryKey });
        return;
      }
      const atual = ler();
      const erros = errosDoServidor(erro);
      // O servidor discordou da validação daqui: preços e status podem ter mudado.
      if (erros.length) void queryClient.invalidateQueries({ queryKey: ['mercado', 'atletas'] });
      if (erros.length && (atual === null || atual === pedido)) {
        gravar({ ...pedido, errosServidor: erros });
      }
    },
  });

  const listaAtletas = consultaAtletas.data;
  const mercado = useMemo(
    () => listaAtletas && new Map(listaAtletas.map((a) => [a.id, a])),
    [listaAtletas],
  );

  // Com o mercado fechado vale só o que está salvo.
  const base = useMemo(() => {
    if (!escalacao || !regras) return null;
    if (rascunho && aberto) return rascunho;
    return rascunhoDaEscalacao(escalacao, esquemaInicial(regras.esquemas.map((e) => e.codigo)));
  }, [escalacao, regras, rascunho, aberto]);

  const consultas = [consultaTime, consultaRegras, consultaStatus, consultaEscalacao];
  if (semTime(consultaTime.error)) return { estado: 'sem-time' as const };
  if (!escalacao || !regras || !status || !base) {
    if (consultas.some((c) => c.isError)) {
      return {
        estado: 'erro' as const,
        tentarDeNovo: () => consultas.filter((c) => c.isError).forEach((c) => void c.refetch()),
      };
    }
    return { estado: 'carregando' as const };
  }

  const { patrimonio } = escalacao;
  const { bloquearIndisponivel } = regras.config;
  const reservasLigadas = regras.config.reservas;
  // `?? true`: backend anterior à reserva de luxo, durante o deploy.
  const luxoLigado = reservasLigadas && (regras.config.reservaLuxo ?? true);
  const vagas = regras.esquemas.find((e) => e.codigo === base.esquema)?.vagas ?? null;
  const escalados = aberto && mercado ? atualizar(base.atletas, mercado) : base.atletas;
  const reservas = aberto && mercado ? atualizar(base.reservas, mercado) : base.reservas;
  const candidatos = new Map([...escalados, ...reservas].map((a) => [a.id, candidato(a)]));
  const pedido = {
    esquema: base.esquema,
    vagas,
    atletaIds: escalados.map((a) => a.id),
    capitaoId: base.capitaoId,
    reservaIds: reservas.map((r) => r.id),
  };
  const resultado = validar(pedido, candidatos, patrimonio, bloquearIndisponivel, reservasLigadas);
  const custo = aberto ? resultado.custo : escalacao.custo;

  const mudar = (novo: Rascunho) => {
    if (!aberto || novo === base) return;
    salvamento.reset();
    gravar(novo);
  };

  return {
    estado: 'pronto' as const,
    aberto,
    status,
    fechaEm,
    regras,
    escalacao,
    /** Há alterações ainda não salvas. */
    alterado: aberto && rascunho !== null,
    esquema: base.esquema,
    vagas,
    escalados,
    /** Banco de reservas (#55). */
    reservas,
    reservasLigadas,
    /** Reserva de luxo (#33): um dos reservas, ou nulo. */
    reservaLuxo: luxoLigado ? (base.reservaLuxo ?? null) : null,
    luxoLigado,
    capitaoId: base.capitaoId,
    patrimonio,
    custo,
    saldo: somar([patrimonio, -custo]),
    resultado,
    errosServidor: base.errosServidor,
    atletas: consultaAtletas,
    /** Por que o atleta não pode ser escalado agora (o erro que o backend daria), ou `null`. */
    bloqueio: (atleta: AtletaMercado) =>
      bloqueioParaEscalar(
        candidato(atletaDoMercado(atleta)),
        pedido,
        candidatos,
        patrimonio,
        bloquearIndisponivel,
      ),
    /** Por que o atleta não pode ir para o banco agora, ou `null`. */
    bloqueioReserva: (atleta: AtletaMercado) =>
      bloqueioParaReserva(
        candidato(atletaDoMercado(atleta)),
        pedido,
        candidatos,
        bloquearIndisponivel,
        reservasLigadas,
      ),
    escalar: (atleta: AtletaMercado) => mudar(adicionar(base, atletaDoMercado(atleta))),
    escalarReserva: (atleta: AtletaMercado) =>
      mudar(adicionarReserva(base, atletaDoMercado(atleta))),
    removerReserva: (id: number) => mudar(removerReserva(base, id)),
    alternarLuxo: (id: number) => mudar(alternarLuxo(base, id)),
    remover: (id: number) => mudar(remover(base, id)),
    tornarCapitao: (id: number) => mudar(alternarCapitao(base, id)),
    /** O rascunho em uso: muda de identidade a cada alteração. */
    atual: base,
    /**
     * Troca o esquema. Devolve quem saiu e como desfazer (volta ao rascunho de antes, ou à escalação
     * salva), ou `null` se nada mudou.
     */
    mudarEsquema: (codigo: string) => {
      const novas = regras.esquemas.find((e) => e.codigo === codigo)?.vagas;
      if (!aberto || !novas || codigo === base.esquema) return null;
      const anterior = rascunho;
      const novo = trocarEsquema(base, codigo, novas);
      mudar(novo);
      return {
        ...saidas(base, novo),
        depois: novo,
        desfazer: () => {
          // Só se nada mudou desde a troca.
          if (ler() !== novo) return;
          salvamento.reset();
          gravar(anterior);
        },
      };
    },
    limpar: () => mudar(limpar(base)),
    salvar: () => salvamento.mutate(base),
    salvando: salvamento.isPending,
    salvo: salvamento.isSuccess,
    erroSalvar: salvamento.isError
      ? mensagemDeErro(salvamento.error, 'Não foi possível salvar o time. Tente de novo.')
      : null,
  };
}

/** Montagem com todos os dados carregados. */
export type Montagem = Extract<ReturnType<typeof useMontagem>, { estado: 'pronto' }>;
