import type { StatusAtleta } from '../api/mercado';
import { POSICOES, type Posicao } from '../api/regras';
import type { ErroEscalacao } from '../api/times';

/*
 * Espelho do ValidadorEscalacao do backend (docs/REGRAS.md §1 e §2): mesmos códigos, mesmas mensagens e
 * mesma ordem. Serve para avisar antes de salvar; quem decide é o backend. Mudou lá, mude aqui.
 */

export const TECNICO: Posicao = 'TEC';

/** Pedido de escalação. `vagas` é nulo se o esquema não existe. */
export interface Pedido {
  esquema: string;
  vagas: Record<Posicao, number> | null;
  /** Na ordem de escalação: numa posição com gente demais, sobram os últimos. */
  atletaIds: number[];
  capitaoId: number | null;
  /** Reservas por posição (#55); ausente = sem reservas. */
  reservaIds?: number[];
}

/** O que o validador precisa saber de cada atleta. `preco` é nulo se ele não tem preço na rodada. */
export interface Candidato {
  id: number;
  apelido: string;
  posicao: Posicao;
  temClube: boolean;
  status: StatusAtleta;
  preco: number | null;
}

export interface Resultado {
  /** Impedem salvar. */
  erros: ErroEscalacao[];
  avisos: ErroEscalacao[];
  custo: number;
}

/** Contundido, suspenso ou nulo: pontua 0 se não jogar. */
export function indisponivel(status: StatusAtleta): boolean {
  return status === 'CONTUNDIDO' || status === 'SUSPENSO' || status === 'NULO';
}

/** Soma valores com 2 casas em centavos, sem o erro de ponto flutuante. */
export function somar(valores: number[]): number {
  return valores.reduce((total, valor) => total + Math.round(valor * 100), 0) / 100;
}

export function validar(
  pedido: Pedido,
  atletas: ReadonlyMap<number, Candidato>,
  patrimonio: number,
  bloquearIndisponivel: boolean,
  reservasLigadas = true,
): Resultado {
  const erros: ErroEscalacao[] = [];
  const avisos: ErroEscalacao[] = [];
  const erro = (
    codigo: string,
    vaga: Posicao | null,
    atletaId: number | null,
    mensagem: string,
  ): void => {
    erros.push({ codigo, vaga, atletaId, mensagem });
  };

  if (!pedido.vagas) {
    erro('ESQUEMA_INVALIDO', null, null, `Esquema ${pedido.esquema} não existe`);
  }

  // Repetidos e inexistentes; daqui em diante cada atleta conta uma vez.
  const distintos = new Set<number>();
  for (const id of pedido.atletaIds) {
    const atleta = atletas.get(id);
    if (distintos.has(id)) {
      const nome = atleta?.apelido ?? `Atleta ${id}`;
      erro('ATLETA_REPETIDO', atleta?.posicao ?? null, id, `${nome} foi escalado mais de uma vez`);
    }
    distintos.add(id);
  }
  const escalados: Candidato[] = [];
  for (const id of distintos) {
    const atleta = atletas.get(id);
    if (atleta) escalados.push(atleta);
    else erro('ATLETA_INEXISTENTE', null, id, `Atleta ${id} não existe`);
  }

  for (const { id, apelido, posicao, temClube, status, preco } of escalados) {
    if (!temClube) {
      erro('ATLETA_SEM_CLUBE', posicao, id, `${apelido} está sem clube na Série A`);
    }
    if (preco === null) {
      erro('ATLETA_SEM_PRECO', posicao, id, `${apelido} não está à venda no mercado da rodada`);
    }
    if (indisponivel(status)) {
      const situacao = `${apelido} está ${status.toLowerCase()}`;
      if (bloquearIndisponivel) {
        erro('ATLETA_INDISPONIVEL', posicao, id, `${situacao} e não pode ser escalado`);
      } else {
        avisos.push({
          codigo: 'ATLETA_INDISPONIVEL',
          vaga: posicao,
          atletaId: id,
          mensagem: `${situacao}: pontua 0 se não jogar`,
        });
      }
    }
  }

  if (pedido.vagas) {
    for (const posicao of POSICOES) {
      const esperado = pedido.vagas[posicao] ?? 0;
      const naPosicao = escalados.filter((a) => a.posicao === posicao);
      const tecnico = posicao === TECNICO;
      const codigo = tecnico ? 'TECNICO_UNICO' : 'ESQUEMA_POSICAO';
      const regra = tecnico
        ? 'A escalação deve ter exatamente 1 técnico'
        : `O esquema ${pedido.esquema} tem ${esperado} vaga(s) de ${posicao}`;
      for (const excedente of naPosicao.slice(esperado)) {
        erro(codigo, posicao, excedente.id, `${regra}; ${excedente.apelido} sobra`);
      }
      const faltam = esperado - naPosicao.length;
      if (faltam > 0) {
        erro(codigo, posicao, null, tecnico ? regra : `${regra}; falta(m) ${faltam}`);
      }
    }
  }

  const { capitaoId } = pedido;
  if (capitaoId === null) {
    erro('CAPITAO_AUSENTE', null, null, 'Escolha o capitão');
  } else if (!distintos.has(capitaoId)) {
    erro(
      'CAPITAO_FORA_DO_TIME',
      atletas.get(capitaoId)?.posicao ?? null,
      capitaoId,
      'O capitão precisa ser um dos titulares escalados',
    );
  } else if (atletas.get(capitaoId)?.posicao === TECNICO) {
    erro('CAPITAO_TECNICO', TECNICO, capitaoId, 'O técnico não pode ser capitão');
  }

  validarReservas(
    pedido,
    distintos,
    escalados,
    atletas,
    reservasLigadas,
    bloquearIndisponivel,
    erros,
    avisos,
  );

  const custo = somar(escalados.map((a) => a.preco ?? 0));
  if (custo > patrimonio) {
    erro(
      'PATRIMONIO_INSUFICIENTE',
      null,
      null,
      `O time custa C$ ${custo.toFixed(2)} e o patrimônio é C$ ${patrimonio.toFixed(2)}`,
    );
  }
  return { erros, avisos, custo };
}

/** Reservas: fora do custo, até o preço do titular mais barato da posição (docs/REGRAS.md §1.1). */
function validarReservas(
  pedido: Pedido,
  titulares: ReadonlySet<number>,
  escalados: Candidato[],
  atletas: ReadonlyMap<number, Candidato>,
  ligadas: boolean,
  bloquearIndisponivel: boolean,
  erros: ErroEscalacao[],
  avisos: ErroEscalacao[],
): void {
  const reservas = pedido.reservaIds ?? [];
  if (reservas.length === 0) return;
  const erro = (codigo: string, vaga: Posicao | null, atletaId: number | null, mensagem: string) =>
    erros.push({ codigo, vaga, atletaId, mensagem });
  if (!ligadas) {
    erro('RESERVAS_DESATIVADAS', null, null, 'As reservas estão desligadas nesta temporada');
    return;
  }
  const maisBarato = new Map<Posicao, number>();
  for (const { posicao, preco } of escalados) {
    if (preco !== null) maisBarato.set(posicao, Math.min(preco, maisBarato.get(posicao) ?? preco));
  }
  const vistos = new Set<number>();
  const posicoes = new Set<Posicao>();
  for (const id of reservas) {
    const reserva = atletas.get(id);
    if (!reserva) {
      erro('ATLETA_INEXISTENTE', null, id, `Atleta ${id} não existe`);
      continue;
    }
    const { apelido, posicao, temClube, status, preco } = reserva;
    if (titulares.has(id) || vistos.has(id)) {
      erro('ATLETA_REPETIDO', posicao, id, `${apelido} foi escalado mais de uma vez`);
      continue;
    }
    vistos.add(id);
    if (posicao === TECNICO) {
      erro('RESERVA_TECNICO', posicao, id, 'O técnico não tem reserva');
      continue;
    }
    if (posicoes.has(posicao)) {
      erro(
        'RESERVA_POSICAO_REPETIDA',
        posicao,
        id,
        `Só cabe um reserva de ${posicao}; ${apelido} sobra`,
      );
      continue;
    }
    posicoes.add(posicao);
    if (pedido.vagas && !pedido.vagas[posicao]) {
      erro(
        'RESERVA_SEM_TITULAR',
        posicao,
        id,
        `O esquema ${pedido.esquema} não tem ${posicao} para ${apelido} substituir`,
      );
      continue;
    }
    if (!temClube) erro('ATLETA_SEM_CLUBE', posicao, id, `${apelido} está sem clube na Série A`);
    if (preco === null) {
      erro('ATLETA_SEM_PRECO', posicao, id, `${apelido} não está à venda no mercado da rodada`);
    } else {
      const limite = maisBarato.get(posicao);
      if (limite !== undefined && preco > limite) {
        erro(
          'RESERVA_CARO',
          posicao,
          id,
          `O reserva de ${posicao} pode custar até C$ ${limite.toFixed(2)}, o preço do titular mais barato da posição; ${apelido} custa C$ ${preco.toFixed(2)}`,
        );
      }
    }
    if (indisponivel(status)) {
      const situacao = `${apelido} está ${status.toLowerCase()}`;
      if (bloquearIndisponivel) {
        erro('ATLETA_INDISPONIVEL', posicao, id, `${situacao} e não pode ser escalado`);
      } else {
        avisos.push({
          codigo: 'ATLETA_INDISPONIVEL',
          vaga: posicao,
          atletaId: id,
          mensagem: `${situacao}: pontua 0 se não jogar`,
        });
      }
    }
  }
}

/**
 * Erro que o backend devolveria se este atleta fosse para o banco (no lugar do reserva atual da posição),
 * ou `null` se pode.
 */
export function bloqueioParaReserva(
  candidato: Candidato,
  pedido: Pedido,
  atletas: ReadonlyMap<number, Candidato>,
  bloquearIndisponivel: boolean,
  reservasLigadas: boolean,
): ErroEscalacao | null {
  const outras = (pedido.reservaIds ?? []).filter(
    (id) => atletas.get(id)?.posicao !== candidato.posicao,
  );
  const { erros } = validar(
    { ...pedido, reservaIds: [...outras, candidato.id] },
    new Map(atletas).set(candidato.id, candidato),
    Number.POSITIVE_INFINITY,
    bloquearIndisponivel,
    reservasLigadas,
  );
  return (
    erros.find((e) => e.atletaId === candidato.id) ??
    erros.find((e) => e.codigo === 'RESERVAS_DESATIVADAS') ??
    null
  );
}

/**
 * Erro que o backend devolveria se este atleta entrasse no time, ou `null` se ele pode ser escalado.
 * Sai da própria validação, então o motivo mostrado é sempre o mesmo do backend.
 */
export function bloqueioParaEscalar(
  candidato: Candidato,
  pedido: Pedido,
  atletas: ReadonlyMap<number, Candidato>,
  patrimonio: number,
  bloquearIndisponivel: boolean,
): ErroEscalacao | null {
  const { erros } = validar(
    {
      ...pedido,
      atletaIds: [...pedido.atletaIds, candidato.id],
      // Quem sai do banco para o time deixa de ser reserva.
      reservaIds: pedido.reservaIds?.filter((id) => id !== candidato.id),
    },
    new Map(atletas).set(candidato.id, candidato),
    patrimonio,
    bloquearIndisponivel,
  );
  return (
    erros.find((e) => e.atletaId === candidato.id) ??
    erros.find((e) => e.codigo === 'PATRIMONIO_INSUFICIENTE') ??
    null
  );
}
