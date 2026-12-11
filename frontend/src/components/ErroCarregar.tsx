import { BOTAO_SECUNDARIO } from './Form';

interface ErroCarregarProps {
  mensagem: string;
  onTentar: () => void;
}

/** Falha ao carregar dados, com "Tentar de novo". */
export function ErroCarregar({ mensagem, onTentar }: ErroCarregarProps) {
  return (
    <div
      role="alert"
      className="flex flex-col gap-3 rounded-lg border border-danger bg-surface p-4 text-sm text-text shadow-sm"
    >
      <p>{mensagem}</p>
      <button type="button" className={BOTAO_SECUNDARIO} onClick={onTentar}>
        Tentar de novo
      </button>
    </div>
  );
}
