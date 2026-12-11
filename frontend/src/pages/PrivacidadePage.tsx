import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { PageHeader } from '../components/PageHeader';

function Secao({ titulo, children }: { titulo: string; children: ReactNode }) {
  return (
    <section className="flex flex-col gap-2">
      <h2 className="text-lg font-semibold text-text">{titulo}</h2>
      {children}
    </section>
  );
}

/** Política de privacidade: pública, exigida pelo Google para o login com Google. */
export function PrivacidadePage() {
  return (
    <article className="flex flex-col gap-5 text-text-muted">
      <PageHeader title="Política de privacidade">
        O Goalfather é um fantasy game de futebol feito para um grupo fechado de amigos, a liga da
        Garela. Ninguém se cadastra sozinho: o administrador da liga cria a conta de cada
        participante.
      </PageHeader>

      <Secao titulo="O que guardamos">
        <ul className="flex list-disc flex-col gap-1 pl-5">
          <li>Nome, usuário e, se você informar, e-mail.</li>
          <li>Senha, só em formato criptografado (hash), nunca o texto da senha.</li>
          <li>
            Se você entrar com o Google: o e-mail, para conferir se você está cadastrado, e a foto
            do perfil. Não temos acesso a Gmail, Drive, contatos nem a nenhum outro dado da sua
            conta.
          </li>
          <li>O que você faz no jogo: time, escalações, pontos e participação nas ligas.</li>
          <li>Ações do administrador, num registro de auditoria.</li>
          <li>Um cookie de sessão, só para manter você conectado.</li>
        </ul>
      </Secao>

      <Secao titulo="Para que usamos">
        <p>
          Só para fazer o jogo funcionar: identificar você, mostrar seu time e montar os rankings da
          liga. Os outros participantes veem o nome do seu time, seus pontos e, depois que o mercado
          fecha, sua escalação. Não há anúncios, não vendemos dados e não os compartilhamos com
          ninguém.
        </p>
      </Secao>

      <Secao titulo="Onde ficam">
        <p>
          No banco de dados do app, hospedado no Railway. Dados de jogos e atletas vêm de fontes
          públicas de futebol; nenhum dado seu é enviado a elas.
        </p>
      </Secao>

      <Secao titulo="Seus direitos">
        <p>
          Você pode pedir ao administrador da liga, a qualquer momento, para ver, corrigir ou apagar
          seus dados. Se pedir a exclusão, a conta é desativada e os dados pessoais são apagados.
        </p>
      </Secao>

      <p className="text-sm">Última atualização: 11 de dezembro de 2026.</p>
      <Link to="/login" className="font-semibold text-primary underline">
        Voltar para o login
      </Link>
    </article>
  );
}
