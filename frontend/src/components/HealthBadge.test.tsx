import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { API_URL } from '../api/client';
import { mockBackendOffline, mockFetchJson, renderWithQuery } from '../test/render';
import { HealthBadge } from './HealthBadge';

describe('HealthBadge', () => {
  it('mostra "online" quando o actuator responde UP', async () => {
    const fetchMock = mockFetchJson({ status: 'UP' });
    renderWithQuery(<HealthBadge />);

    expect(await screen.findByText('Servidor online')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveAttribute('data-state', 'online');
    expect(fetchMock).toHaveBeenCalledWith(`${API_URL}/actuator/health`, expect.anything());
  });

  it('mostra "offline" quando o backend está fora do ar', async () => {
    mockBackendOffline();
    renderWithQuery(<HealthBadge />);

    expect(screen.getByText('Verificando servidor…')).toBeInTheDocument();
    expect(await screen.findByText('Servidor offline')).toBeInTheDocument();
  });

  it('mostra "offline" quando o actuator responde DOWN com 503', async () => {
    mockFetchJson({ status: 'DOWN' }, 503);
    renderWithQuery(<HealthBadge />);

    expect(await screen.findByText('Servidor offline')).toBeInTheDocument();
  });
});
