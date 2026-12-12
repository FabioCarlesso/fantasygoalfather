import { afterEach, describe, expect, it } from 'vitest';
import { posicaoPopover } from './posicaoPopover';

const janela = { largura: window.innerWidth, altura: window.innerHeight };

function telaDe(largura: number, altura: number) {
  Object.assign(window, { innerWidth: largura, innerHeight: altura });
}

/** Jogador de 80 × 60 px com o topo em `top`. */
const jogador = (top: number, left = 500) => new DOMRect(left, top, 80, 60);

describe('posicaoPopover', () => {
  afterEach(() => telaDe(janela.largura, janela.altura));

  it('abre abaixo do jogador quando cabe', () => {
    telaDe(1366, 900);
    expect(posicaoPopover(jogador(100), 270)).toEqual({ left: 396, top: 168, maxHeight: 884 });
  });

  it('abre acima do jogador quando não cabe abaixo', () => {
    telaDe(1366, 900);
    expect(posicaoPopover(jogador(700), 270)).toMatchObject({ top: 700 - 8 - 270 });
  });

  it('em janela baixa, fica inteiro dentro da tela, mesmo cobrindo o jogador', () => {
    // 585 px de altura: nem abaixo (até 563) nem acima (a partir de 247) cabem 270 px.
    telaDe(1366, 585);
    const { top } = posicaoPopover(jogador(255), 270) as { top: number };
    expect(top).toBeGreaterThanOrEqual(8);
    expect(top + 270).toBeLessThanOrEqual(585 - 8);
  });

  it('popover mais alto que a janela: começa na margem e rola por dentro', () => {
    telaDe(1366, 200);
    expect(posicaoPopover(jogador(50), 270)).toMatchObject({ top: 8, maxHeight: 184 });
  });

  it('não sai pelas laterais', () => {
    telaDe(1366, 900);
    expect(posicaoPopover(jogador(100, 0), 270)).toMatchObject({ left: 8 });
    expect(posicaoPopover(jogador(100, 1330), 270)).toMatchObject({ left: 1366 - 288 - 8 });
  });
});
