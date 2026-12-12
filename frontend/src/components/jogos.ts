import type { Partida } from '../api/mercado';
import { formatarDia } from '../lib/tempo';

/** Jogos agrupados pelo dia (horário de Brasília), na ordem; sem data marcada vão para o fim. */
export function jogosPorDia(partidas: Partida[]): { dia: string; jogos: Partida[] }[] {
  const ordenadas = [...partidas].sort((a, b) => {
    if (a.dataHora === b.dataHora) return a.id - b.id;
    if (a.dataHora === null) return 1;
    if (b.dataHora === null) return -1;
    return Date.parse(a.dataHora) - Date.parse(b.dataHora);
  });
  const grupos: { dia: string; jogos: Partida[] }[] = [];
  for (const jogo of ordenadas) {
    const dia = jogo.dataHora ? formatarDia(jogo.dataHora) : 'Sem data definida';
    const ultimo = grupos.at(-1);
    if (ultimo?.dia === dia) ultimo.jogos.push(jogo);
    else grupos.push({ dia, jogos: [jogo] });
  }
  return grupos;
}
