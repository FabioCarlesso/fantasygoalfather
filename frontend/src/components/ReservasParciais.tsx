import type { TimeParcial } from '../api/parciais';
import { AtletasParciais } from './AtletasParciais';

/** Banco de reservas na parcial (#55) e quem já entrou no lugar de quem. */
export function ReservasParciais({ time }: { time: TimeParcial }) {
  const { reservas = [], substituicoes = [], atletas } = time;
  if (reservas.length === 0) return null;
  const apelido = (id: number) =>
    [...atletas, ...reservas].find((a) => a.id === id)?.apelido ?? 'atleta';
  return (
    <section aria-label="Banco de reservas" className="flex flex-col gap-2">
      <h2 className="font-bold">Banco de reservas</h2>
      {substituicoes.length > 0 ? (
        <ul className="flex flex-col gap-1 text-sm font-semibold text-success">
          {substituicoes.map(({ saiu, entrou, luxo }) => (
            <li key={entrou}>
              {luxo
                ? `${apelido(entrou)} (reserva de luxo) fez mais pontos e entrou no lugar de ${apelido(saiu)}`
                : `${apelido(entrou)} entrou no lugar de ${apelido(saiu)}`}
            </li>
          ))}
        </ul>
      ) : (
        <p className="text-xs text-text-muted">
          O reserva entra no lugar do titular da posição que não entrar em campo, se fizer mais
          pontos.
        </p>
      )}
      <AtletasParciais atletas={reservas} />
    </section>
  );
}
