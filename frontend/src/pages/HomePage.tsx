import { Shirt, Store, Trophy } from 'lucide-react';
import { Link } from 'react-router';
import { HealthBadge } from '../components/HealthBadge';
import { PageHeader } from '../components/PageHeader';
import { PrazoMercado } from '../components/PrazoMercado';

const ATALHOS = [
  { to: '/mercado', label: 'Mercado', texto: 'Compre e venda jogadores', Icon: Store },
  { to: '/escalacao', label: 'Escalação', texto: 'Monte o time da rodada', Icon: Shirt },
  { to: '/liga', label: 'Liga', texto: 'Classificação e parciais', Icon: Trophy },
];

export function HomePage() {
  return (
    <>
      <PageHeader title="Bem-vindo ao Goalfather">
        O fantasy do Brasileirão da Garela. Escale seu time, acompanhe as parciais e dispute a liga
        com os amigos.
      </PageHeader>
      <PrazoMercado />
      <div className="mt-4">
        <HealthBadge />
      </div>
      <ul className="mt-5 grid gap-3 sm:grid-cols-3">
        {ATALHOS.map(({ to, label, texto, Icon }) => (
          <li key={to}>
            <Link
              to={to}
              className="flex min-h-touch items-center gap-3 rounded-lg border border-border bg-surface p-4 shadow-sm transition-shadow hover:shadow-md"
            >
              <span className="flex size-10 shrink-0 items-center justify-center rounded-md bg-primary text-on-primary">
                <Icon size={20} aria-hidden="true" />
              </span>
              <span>
                <span className="block font-semibold text-text">{label}</span>
                <span className="block text-sm text-text-muted">{texto}</span>
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </>
  );
}
