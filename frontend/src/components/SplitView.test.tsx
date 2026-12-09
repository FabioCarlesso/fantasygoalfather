import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockViewport } from '../test/viewport';
import { Card } from './Card';
import { SplitView } from './SplitView';

function renderSplit() {
  return render(
    <SplitView
      primaryLabel="Campo"
      secondaryLabel="Mercado"
      primary={<Card title="Campo">campo</Card>}
      secondary={<Card title="Mercado">mercado</Card>}
    />,
  );
}

describe('SplitView', () => {
  it('usa uma coluna no celular, com a principal antes da secundária', () => {
    mockViewport(390);
    const { container } = renderSplit();
    const grid = container.firstElementChild;
    expect(grid).toHaveAttribute('data-columns', '1');
    const regioes = screen.getAllByRole('region');
    expect(regioes.map((r) => r.getAttribute('aria-label'))).toEqual(['Campo', 'Mercado']);
  });

  it('usa duas colunas na web', () => {
    mockViewport(1366);
    const { container } = renderSplit();
    expect(container.firstElementChild).toHaveAttribute('data-columns', '2');
    expect(container.firstElementChild).toHaveClass('grid-cols-2');
  });

  it('acompanha o redimensionamento', () => {
    const viewport = mockViewport(390);
    const { container } = renderSplit();
    viewport.resize(900);
    expect(container.firstElementChild).toHaveAttribute('data-columns', '2');
  });
});

describe('Card', () => {
  it('renderiza título como h2 e aceita outro elemento', () => {
    render(
      <Card as="article" title="Resumo" aria-label="Resumo do time">
        conteúdo
      </Card>,
    );
    const card = screen.getByRole('article', { name: 'Resumo do time' });
    expect(card).toHaveTextContent('conteúdo');
    expect(screen.getByRole('heading', { level: 2, name: 'Resumo' })).toBeInTheDocument();
  });
});
