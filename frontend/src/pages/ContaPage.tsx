import { useMutation } from '@tanstack/react-query';
import { ShieldCheck } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { mensagemDeErro } from '../api/client';
import { trocarSenha } from '../api/conta';
import { TAMANHO_MINIMO_SENHA, validarNovaSenha } from '../auth/senha';
import { useMe } from '../auth/useMe';
import { Card } from '../components/Card';
import { Aviso, BOTAO_PRIMARIO, BOTAO_SECUNDARIO, Campo } from '../components/Form';
import { PageHeader } from '../components/PageHeader';

/** Dados do usuário logado, troca de senha e atalho para a administração. */
export function ContaPage() {
  const { data: usuario, refetch } = useMe();
  const [senhaAtual, setSenhaAtual] = useState('');
  const [novaSenha, setNovaSenha] = useState('');
  const [confirmacao, setConfirmacao] = useState('');
  const [erroLocal, setErroLocal] = useState<string | null>(null);
  const salvar = useMutation({
    mutationFn: () => trocarSenha(usuario?.temSenha ? senhaAtual : null, novaSenha),
    onSuccess: () => {
      setSenhaAtual('');
      setNovaSenha('');
      setConfirmacao('');
      void refetch();
    },
  });

  if (!usuario) return null;

  function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    const problema = validarNovaSenha(novaSenha, confirmacao);
    setErroLocal(problema);
    if (!problema) salvar.mutate();
  }

  const erro =
    erroLocal ??
    (salvar.isError ? mensagemDeErro(salvar.error, 'Não foi possível salvar a senha.') : null);

  return (
    <>
      <PageHeader title="Minha conta" />
      <div className="flex max-w-xl flex-col gap-4">
        <Card title="Seus dados">
          <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-2 text-sm">
            <dt className="text-text-muted">Nome</dt>
            <dd className="font-semibold text-text">{usuario.nome}</dd>
            <dt className="text-text-muted">Usuário</dt>
            <dd className="text-text">{usuario.login ?? '—'}</dd>
            <dt className="text-text-muted">E-mail</dt>
            <dd className="break-all text-text">{usuario.email ?? '—'}</dd>
          </dl>
          <p className="mt-3 text-xs text-text-muted">
            Para mudar nome, usuário ou e-mail, fale com o administrador da liga.
          </p>
        </Card>

        <Card title={usuario.temSenha ? 'Trocar senha' : 'Criar senha'}>
          <form onSubmit={enviar} className="flex flex-col gap-4" noValidate>
            {!usuario.temSenha && (
              <p className="text-sm text-text-muted">
                Você entra pelo Google. Crie uma senha para entrar também com usuário e senha.
              </p>
            )}
            {erro && <Aviso tipo="erro">{erro}</Aviso>}
            {salvar.isSuccess && !erro && <Aviso tipo="sucesso">Senha salva.</Aviso>}
            <input
              type="text"
              name="usuario"
              autoComplete="username"
              value={usuario.login ?? usuario.email ?? ''}
              readOnly
              hidden
            />
            {usuario.temSenha && (
              <Campo
                label="Senha atual"
                type="password"
                autoComplete="current-password"
                value={senhaAtual}
                onChange={(e) => setSenhaAtual(e.target.value)}
              />
            )}
            <Campo
              label="Nova senha"
              type="password"
              autoComplete="new-password"
              dica={`Pelo menos ${TAMANHO_MINIMO_SENHA} caracteres.`}
              value={novaSenha}
              onChange={(e) => setNovaSenha(e.target.value)}
            />
            <Campo
              label="Confirme a nova senha"
              type="password"
              autoComplete="new-password"
              value={confirmacao}
              onChange={(e) => setConfirmacao(e.target.value)}
            />
            <button type="submit" className={BOTAO_PRIMARIO} disabled={salvar.isPending}>
              {salvar.isPending ? 'Salvando…' : 'Salvar senha'}
            </button>
          </form>
        </Card>

        {usuario.papel === 'ADMIN' && (
          <Link to="/admin" className={BOTAO_SECUNDARIO}>
            <ShieldCheck size={20} aria-hidden="true" />
            Administração
          </Link>
        )}
      </div>
    </>
  );
}
