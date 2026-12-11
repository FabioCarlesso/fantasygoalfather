import { Activity, Crown, LogIn, Shield, TrendingUp, Trophy, Users } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link, ScrollRestoration } from 'react-router';
import { URL_LOGIN_GOOGLE } from '../api/conta';
import { useOpcoesLogin } from '../auth/useMe';
import { BOTAO_PRIMARIO, BOTAO_SECUNDARIO } from '../components/Form';
import { Logo } from '../components/Logo';
import { ThemeToggle } from '../components/ThemeToggle';

const PASSOS = [
  {
    titulo: 'Monte o time',
    texto: 'Você começa com C$ 100 para escolher 11 jogadores e um técnico, num dos 7 esquemas.',
  },
  {
    titulo: 'Escale até o mercado fechar',
    texto:
      'Troque quem quiser, escolha o capitão e os reservas. Não mexeu? Vale a escalação anterior.',
  },
  {
    titulo: 'Pontue com os scouts reais',
    texto: 'Gol, assistência, desarme, defesa, cartão: cada lance do Brasileirão vira ponto.',
  },
  {
    titulo: 'Dispute a liga',
    texto: 'Ranking da rodada e da temporada, com o mito da rodada e a resenha garantida.',
  },
];

const DESTAQUES: { icone: ReactNode; titulo: string; texto: string; ancora?: string }[] = [
  {
    icone: <Activity size={22} aria-hidden="true" />,
    titulo: 'Parciais ao vivo',
    texto: 'Acompanhe os pontos do seu time e dos rivais enquanto a bola rola.',
  },
  {
    icone: <TrendingUp size={22} aria-hidden="true" />,
    titulo: 'Valorização',
    texto: 'Jogador que vai bem sobe de preço e aumenta o seu patrimônio.',
  },
  {
    icone: <Trophy size={22} aria-hidden="true" />,
    titulo: 'Liga do grupo',
    texto: 'Só a Garela: ranking geral, da rodada e quem mitou ou flopou.',
  },
  {
    icone: <Users size={22} aria-hidden="true" />,
    titulo: 'Regras do grupo',
    texto: 'As regras são decididas pela turma, não por uma empresa.',
    ancora: '#regras',
  },
];

const REGRAS = [
  'Capitão vale ×1,5. Se ele não entrar em campo, quem entra no lugar dele herda a braçadeira.',
  'Até um reserva por posição: entra se o titular não jogar e o reserva fizer mais pontos.',
  'Reserva de luxo: entra no lugar do pior titular da posição se pontuar mais que ele.',
  'Pode escalar atleta contundido ou suspenso, mas se ele não jogar, pontua 0.',
  'Três amarelos ou um vermelho: suspenso na rodada seguinte.',
];

function Secao({ id, titulo, children }: { id?: string; titulo: string; children: ReactNode }) {
  return (
    <section id={id} aria-labelledby={`${id ?? titulo}-titulo`} className="flex flex-col gap-4">
      <h2 id={`${id ?? titulo}-titulo`} className="font-display text-3xl tracking-wide text-text">
        {titulo}
      </h2>
      {children}
    </section>
  );
}

function Entrar({ google }: { google: boolean }) {
  return (
    <div className="flex flex-col gap-3 sm:flex-row">
      <Link to="/login" className={`${BOTAO_PRIMARIO} sm:min-w-40`}>
        <LogIn size={20} aria-hidden="true" />
        Entrar
      </Link>
      {google && (
        <a href={URL_LOGIN_GOOGLE} className={`${BOTAO_SECUNDARIO} sm:min-w-40`}>
          Entrar com Google
        </a>
      )}
    </div>
  );
}

/**
 * Apresentação pública do Goalfather: o que é, como funciona e como entrar. Aparece em `/` para
 * quem não está logado (o RequireAuth decide) e em `/sobre` para qualquer um.
 */
export function ApresentacaoPage() {
  const { data: opcoes } = useOpcoesLogin();
  const google = opcoes?.google ?? false;

  return (
    <div className="flex min-h-dvh flex-col items-center px-4 pt-[max(var(--space-4),env(safe-area-inset-top))] pb-[max(var(--space-6),env(safe-area-inset-bottom))]">
      <header className="flex w-full max-w-3xl items-center justify-between gap-3">
        <Link to="/sobre" className="flex items-center gap-2" aria-label="Goalfather">
          <Logo className="size-9" />
          <span className="hidden font-display text-2xl tracking-wide text-primary sm:inline">
            Goalfather
          </span>
        </Link>
        <div className="flex items-center gap-1">
          <ThemeToggle />
          <Link
            to="/login"
            className="flex min-h-touch items-center px-3 font-semibold text-primary underline-offset-4 hover:underline"
          >
            Entrar
          </Link>
        </div>
      </header>

      <main className="flex w-full max-w-3xl flex-1 flex-col gap-12 py-10">
        <section aria-labelledby="hero-titulo" className="flex flex-col items-start gap-5">
          <Logo className="size-20" />
          <h1 id="hero-titulo" className="flex flex-col leading-none">
            <span className="font-display text-5xl tracking-wide text-text sm:text-6xl">
              Goalfather
            </span>
            <span className="mt-2 text-xl font-semibold text-accent">O fantasy da Garela</span>
          </h1>
          <p className="max-w-prose text-lg text-text-muted">
            O Cartola acabou, a resenha não. O Goalfather é o fantasy do Brasileirão feito para o
            nosso grupo: monte o time, escale a cada rodada e dispute a liga da Garela na temporada
            2027.
          </p>
          <Entrar google={google} />
          <p className="text-sm text-text-muted">
            O acesso é por convite: o administrador da liga cria a sua conta e manda o link.
          </p>
        </section>

        <Secao titulo="Como funciona">
          <ol className="grid gap-3 sm:grid-cols-2">
            {PASSOS.map((passo, i) => (
              <li
                key={passo.titulo}
                className="flex gap-3 rounded-lg border border-border bg-surface p-4 shadow-sm"
              >
                <span
                  aria-hidden="true"
                  className="flex size-9 shrink-0 items-center justify-center rounded-full bg-primary font-display text-xl text-on-primary"
                >
                  {i + 1}
                </span>
                <span className="flex flex-col gap-1">
                  <span className="font-semibold text-text">{passo.titulo}</span>
                  <span className="text-sm text-text-muted">{passo.texto}</span>
                </span>
              </li>
            ))}
          </ol>
        </Secao>

        <Secao titulo="Destaques">
          <ul className="grid gap-3 sm:grid-cols-2">
            {DESTAQUES.map((destaque) => (
              <li
                key={destaque.titulo}
                className="flex flex-col gap-2 rounded-lg border border-border bg-surface p-4 shadow-sm"
              >
                <span className="flex items-center gap-2 font-semibold text-text">
                  <span className="text-primary">{destaque.icone}</span>
                  {destaque.titulo}
                </span>
                <span className="text-sm text-text-muted">{destaque.texto}</span>
                {destaque.ancora && (
                  <a
                    href={destaque.ancora}
                    className="text-sm font-semibold text-primary underline"
                  >
                    Ver o resumo das regras
                  </a>
                )}
              </li>
            ))}
          </ul>
        </Secao>

        <Secao id="regras" titulo="Regras em resumo">
          <ul className="flex flex-col gap-2 rounded-lg border border-border bg-surface p-4 shadow-sm">
            {REGRAS.map((regra) => (
              <li key={regra} className="flex gap-2 text-text-muted">
                <Crown size={18} aria-hidden="true" className="mt-0.5 shrink-0 text-accent" />
                {regra}
              </li>
            ))}
          </ul>
          <p className="text-sm text-text-muted">
            A pontuação dos scouts é a mesma do Cartola 2026. Mudança de regra é votada pelo grupo.
          </p>
        </Secao>

        <section
          aria-labelledby="cta-titulo"
          className="flex flex-col gap-4 rounded-lg border border-border bg-surface-2 p-5"
        >
          <h2 id="cta-titulo" className="flex items-center gap-2 text-xl font-semibold text-text">
            <Shield size={22} aria-hidden="true" className="text-primary" />
            Já recebeu o convite?
          </h2>
          <p className="text-text-muted">
            Entre com o usuário e a senha que você criou pelo link do administrador
            {google ? ', ou com o Google, se o seu e-mail estiver cadastrado' : ''}.
          </p>
          <Entrar google={google} />
        </section>
      </main>

      <footer className="flex w-full max-w-3xl flex-col gap-2 border-t border-border pt-4 text-sm text-text-muted sm:flex-row sm:justify-between">
        <span>Dúvidas ou acesso: fale com o administrador da liga da Garela.</span>
        <Link to="/privacidade" className="underline">
          Política de privacidade
        </Link>
      </footer>
      <ScrollRestoration />
    </div>
  );
}
