import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { ApiError, mensagemDeErro } from '../api/client';
import { conviteQuery, entrarPeloConvite, LIGAS_KEY } from '../api/ligas';
import { limparConvitePendente } from '../auth/convitePendente';
import { EstadoSessao } from '../auth/RequireAuth';
import { Aviso, BOTAO_PRIMARIO } from '../components/Form';
import { PageHeader } from '../components/PageHeader';

/** Tela do link de convite da liga (/liga/convite/:token). */
export function ConviteLigaPage() {
  const { token = '' } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const convite = useQuery(conviteQuery(token));
  const entrar = useMutation({
    mutationFn: () => entrarPeloConvite(token),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: LIGAS_KEY });
      await navigate('/liga', { replace: true });
    },
  });

  // Chegou à tela logado: o convite guardado antes do login já cumpriu o papel.
  useEffect(limparConvitePendente, []);

  if (convite.isPending) return <EstadoSessao />;
  if (convite.error instanceof ApiError && convite.error.status === 404) {
    return (
      <>
        <PageHeader title="Convite inválido">
          Este convite não vale mais. Peça um novo link ao administrador da liga.
        </PageHeader>
        <Link to="/" className={`${BOTAO_PRIMARIO} max-w-sm`}>
          Ir para o início
        </Link>
      </>
    );
  }
  if (convite.isError) return <EstadoSessao erro onRetry={() => void convite.refetch()} />;

  const { nome, membros, jaSouMembro, vagas } = convite.data;
  // Mata-mata (#29): as vagas são de quem aceitar primeiro.
  const cheia = !jaSouMembro && vagas != null && membros >= vagas;
  return (
    <>
      <PageHeader title="Convite para a liga">
        {jaSouMembro
          ? `Você já está na liga ${nome}.`
          : vagas != null
            ? `Você foi convidado para o mata-mata ${nome}: ${membros} de ${vagas} vagas preenchidas. Entra quem aceitar primeiro.`
            : `Você foi convidado para a liga ${nome}, com ${membros} ${membros === 1 ? 'participante' : 'participantes'}.`}
      </PageHeader>
      <div className="flex max-w-sm flex-col gap-4">
        {entrar.isError && (
          <Aviso tipo="erro">
            {mensagemDeErro(entrar.error, 'Não foi possível entrar na liga. Tente de novo.')}
          </Aviso>
        )}
        {cheia && <Aviso tipo="erro">As vagas já foram preenchidas.</Aviso>}
        {jaSouMembro ? (
          <Link to="/liga" className={BOTAO_PRIMARIO}>
            Ver a liga
          </Link>
        ) : cheia ? null : (
          <button
            type="button"
            className={BOTAO_PRIMARIO}
            disabled={entrar.isPending}
            onClick={() => entrar.mutate()}
          >
            {entrar.isPending ? 'Entrando…' : 'Entrar na liga'}
          </button>
        )}
      </div>
    </>
  );
}
