import {
  Activity,
  CalendarClock,
  ChevronRight,
  Coins,
  HeartPulse,
  ScrollText,
  Trophy,
  Users,
  type LucideIcon,
} from 'lucide-react';
import { Link } from 'react-router';
import { PageHeader } from '../components/PageHeader';

const ITENS: { para: string; icone: LucideIcon; titulo: string; texto: string }[] = [
  {
    para: '/admin/rodada',
    icone: CalendarClock,
    titulo: 'Rodada e scouts',
    texto: 'Abrir e fechar o mercado, lançar scouts e placares, consolidar e reprocessar',
  },
  {
    para: '/admin/atletas',
    icone: HeartPulse,
    titulo: 'Status dos atletas',
    texto: 'Corrigir provável, dúvida, suspenso e contundido',
  },
  {
    para: '/admin/patrimonio',
    icone: Coins,
    titulo: 'Patrimônio',
    texto: 'Dar cartoletas extras a todos os times (patrocínio) e estornar',
  },
  {
    para: '/admin/usuarios',
    icone: Users,
    titulo: 'Participantes',
    texto: 'Cadastrar, liberar o acesso e desativar contas',
  },
  {
    para: '/liga/gestao',
    icone: Trophy,
    titulo: 'Liga',
    texto: 'Criar a liga, gerar o convite e gerenciar os membros',
  },
  {
    para: '/admin/saude',
    icone: Activity,
    titulo: 'Saúde do sistema',
    texto: 'Últimas execuções, cota da API-Football e erros',
  },
  {
    para: '/admin/auditoria',
    icone: ScrollText,
    titulo: 'Auditoria',
    texto: 'Quem fez o quê no painel, e quando',
  },
];

/** Menu do painel do ADMIN. */
export function AdminPage() {
  return (
    <>
      <PageHeader title="Administração">Área restrita ao administrador da liga.</PageHeader>
      <nav aria-label="Painel" className="flex max-w-2xl flex-col gap-4">
        {ITENS.map(({ para, icone: Icone, titulo, texto }) => (
          <Link
            key={para}
            to={para}
            className="flex min-h-touch items-center gap-3 rounded-lg border border-border bg-surface p-4 shadow-sm transition-shadow hover:shadow-md"
          >
            <Icone size={24} aria-hidden="true" className="shrink-0 text-primary" />
            <span className="flex min-w-0 flex-1 flex-col">
              <span className="font-semibold text-text">{titulo}</span>
              <span className="text-sm text-text-muted">{texto}</span>
            </span>
            <ChevronRight size={20} aria-hidden="true" className="shrink-0 text-text-muted" />
          </Link>
        ))}
      </nav>
    </>
  );
}
