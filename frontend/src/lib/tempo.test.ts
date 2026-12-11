import { describe, expect, it } from 'vitest';
import { formatarDataHora, formatarRestante, urgencia } from './tempo';

const MIN = 60_000;

describe('tempo', () => {
  it('formata o tempo restante', () => {
    expect(formatarRestante((28 * 60 + 12) * MIN)).toBe('1d 04h 12m');
    expect(formatarRestante(90_000)).toBe('00h 01m 30s');
    expect(formatarRestante(-5)).toBe('00h 00m 00s');
  });

  it('mostra a data no horário de Brasília', () => {
    expect(formatarDataHora('2027-01-27T22:29:00Z')).toBe('27/01 às 19:29');
  });

  it('fica urgente perto do fim', () => {
    expect([180, 119, 14].map((m) => urgencia(m * MIN))).toEqual(['normal', 'aviso', 'perigo']);
  });
});
