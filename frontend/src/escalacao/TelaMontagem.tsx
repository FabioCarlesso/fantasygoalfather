import { useLocation, useNavigate, useSearchParams } from 'react-router';
import type { AtletaMercado } from '../api/mercado';
import { POSICOES, type Posicao } from '../api/regras';
import { ErroCarregar } from '../components/ErroCarregar';
import { Esqueleto } from '../components/Esqueleto';
import { SplitView } from '../components/SplitView';
import { useIsWeb } from '../layout/useMediaQuery';
import { CriarTimeForm } from './CriarTimeForm';
import { PainelEscalacao } from './PainelEscalacao';
import { PainelMercado } from './PainelMercado';
import { useMontagem, type Montagem } from './useMontagem';

/** Estado da navegação de quem tocou numa vaga: ao escalar, volta ao campo. */
interface EstadoNavegacao {
  voltaAoCampo?: boolean;
}

interface TelaMontagemProps {
  /** O que o celular mostra. Na web, campo e mercado ficam sempre lado a lado. */
  foco: 'campo' | 'mercado';
}

/** Conteúdo de /escalacao e /mercado. */
export function TelaMontagem({ foco }: TelaMontagemProps) {
  const montagem = useMontagem();
  switch (montagem.estado) {
    case 'sem-time':
      return <CriarTimeForm />;
    case 'erro':
      return (
        <ErroCarregar
          mensagem="Não foi possível carregar o seu time."
          onTentar={montagem.tentarDeNovo}
        />
      );
    case 'carregando':
      return <Esqueleto alturas={['h-6', 'h-16', 'h-96']} />;
    case 'pronto':
      return <Conteudo montagem={montagem} foco={foco} />;
  }
}

function Conteudo({ montagem, foco }: { montagem: Montagem } & TelaMontagemProps) {
  const isWeb = useIsWeb();
  const navigate = useNavigate();
  const estado = useLocation().state as EstadoNavegacao | null;
  const [parametros, setParametros] = useSearchParams();

  const filtro = parametros.get('posicao');
  const posicao = POSICOES.find((p) => p === filtro) ?? null;
  // Escolhendo o reserva de uma posição (#55): o mercado põe no banco em vez de escalar.
  const modoReserva = posicao !== null && parametros.get('reserva') === '1';
  const voltaAoCampo = !isWeb && estado?.voltaAoCampo === true;

  function filtrarPosicao(nova: Posicao | null) {
    setParametros(nova ? { posicao: nova } : {}, {
      replace: true,
      state: estado,
      preventScrollReset: true,
    });
  }

  function abrirReserva(vaga: Posicao) {
    if (isWeb) {
      setParametros({ posicao: vaga, reserva: '1' }, { replace: true, preventScrollReset: true });
    } else {
      const state: EstadoNavegacao = { voltaAoCampo: true };
      void navigate(`/mercado?posicao=${vaga}&reserva=1`, { state });
    }
  }

  function abrirVaga(vaga: Posicao) {
    if (isWeb) {
      filtrarPosicao(vaga);
    } else {
      const state: EstadoNavegacao = { voltaAoCampo: true };
      void navigate(`/mercado?posicao=${vaga}`, { state });
    }
  }

  function escalar(atleta: AtletaMercado) {
    if (modoReserva) {
      montagem.escalarReserva(atleta);
      if (isWeb) filtrarPosicao(null);
    } else {
      montagem.escalar(atleta);
    }
    if (voltaAoCampo) void navigate(-1);
  }

  const campo = <PainelEscalacao montagem={montagem} onVaga={abrirVaga} onReserva={abrirReserva} />;
  const mercado = (
    <PainelMercado
      montagem={montagem}
      posicao={posicao}
      onPosicao={filtrarPosicao}
      onEscalar={escalar}
      modoReserva={modoReserva}
      voltaAoCampo={voltaAoCampo}
      formato={isWeb ? 'tabela' : 'cards'}
    />
  );

  if (isWeb) {
    return (
      <SplitView
        primary={campo}
        secondary={mercado}
        primaryLabel="Meu time"
        secondaryLabel="Mercado"
      />
    );
  }
  return foco === 'campo' ? campo : mercado;
}
