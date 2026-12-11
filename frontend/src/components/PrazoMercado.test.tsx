import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { escalacaoCom, rotasDoJogo, STATUS_FECHADO, TIME_COMPLETO } from '../test/jogo';
import { mockLogado, renderRoute } from '../test/render';

describe('PrazoMercado (na Início)', () => {
  it('mostra o prazo e leva à escalação', async () => {
    mockLogado('USER', rotasDoJogo());
    renderRoute('/');
    expect(await screen.findByText('Rodada 1 · Brasileirão 2027')).toBeInTheDocument();
    expect(screen.getByRole('timer')).toHaveTextContent('Fecha em 1d 04h 1');
    expect(screen.getByRole('timer')).toHaveTextContent('27/01 às 19:29');
    expect(screen.getByRole('link', { name: 'Montar meu time' })).toHaveAttribute(
      'href',
      '/escalacao',
    );
  });

  it('com o mercado fechado, mostra o time', async () => {
    mockLogado(
      'USER',
      rotasDoJogo({ status: STATUS_FECHADO, escalacao: escalacaoCom(TIME_COMPLETO, 9) }),
    );
    renderRoute('/');
    expect(await screen.findByRole('heading', { name: 'Mercado fechado' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ver meu time' })).toBeInTheDocument();
  });
});
