import type { AtletaPartida, LinhaScouts } from '../../api/admin';

/** O que o ADMIN mudou na linha de um atleta e ainda não salvou (valores como estão nos campos). */
export interface Edicao {
  jogou?: boolean;
  minutos?: string;
  scouts: Record<string, string>;
}

const numero = (texto: string) => Math.max(0, Math.trunc(Number(texto) || 0));

export function jogou(atleta: AtletaPartida, edicao?: Edicao): boolean {
  return edicao?.jogou ?? atleta.entrouEmCampo ?? false;
}

export function minutos(atleta: AtletaPartida, edicao?: Edicao): string {
  return edicao?.minutos ?? atleta.minutos?.toString() ?? '';
}

/** Valor do campo do scout: vazio quando é 0, para a grade ficar legível. */
export function quantidade(atleta: AtletaPartida, codigo: string, edicao?: Edicao): string {
  return edicao?.scouts[codigo] ?? (atleta.scouts[codigo] ? String(atleta.scouts[codigo]) : '');
}

/**
 * Só o que mudou em relação ao gravado (o que vai para o backend vira manual e deixa de vir da API). Nulo se nada
 * mudou. Para quem ainda não tem participação, "jogou" vai sempre: o padrão do backend seria `true`.
 */
export function linhaAlterada(atleta: AtletaPartida, edicao: Edicao): LinhaScouts | null {
  const linha: LinhaScouts = { atletaId: atleta.id, scouts: {} };
  for (const [codigo, valor] of Object.entries(edicao.scouts)) {
    if (numero(valor) !== (atleta.scouts[codigo] ?? 0)) linha.scouts[codigo] = numero(valor);
  }
  if (edicao.minutos?.trim() && numero(edicao.minutos) !== atleta.minutos) {
    linha.minutos = numero(edicao.minutos);
  }
  if (jogou(atleta, edicao) !== (atleta.entrouEmCampo ?? false)) {
    linha.entrouEmCampo = jogou(atleta, edicao);
  }
  const mudou =
    Object.keys(linha.scouts).length > 0 ||
    linha.minutos !== undefined ||
    linha.entrouEmCampo !== undefined;
  if (!mudou) return null;
  if (atleta.entrouEmCampo === null) linha.entrouEmCampo = jogou(atleta, edicao);
  return linha;
}
