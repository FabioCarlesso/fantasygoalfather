import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import { mensagemDeErro } from '../api/client';
import { meuTimeQuery, salvarTime } from '../api/times';
import { Card } from '../components/Card';
import { Aviso, BOTAO_PRIMARIO, Campo } from '../components/Form';

// Limites do SalvarTimeRequest do backend.
const NOME_MIN = 3;
const NOME_MAX = 40;
const ESCUDO_MAX = 500;

/** Primeiro acesso: o participante dá nome ao time antes de escalar. */
export function CriarTimeForm() {
  const queryClient = useQueryClient();
  const [nome, setNome] = useState('');
  const [escudo, setEscudo] = useState('');
  const [erroLocal, setErroLocal] = useState<string | null>(null);
  const criar = useMutation({
    mutationFn: () => salvarTime({ nome: nome.trim(), escudo: escudo.trim() || null }),
    onSuccess: (time) => queryClient.setQueryData(meuTimeQuery.queryKey, time),
  });

  function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    const problema =
      nome.trim().length < NOME_MIN
        ? `O nome do time precisa ter pelo menos ${NOME_MIN} caracteres.`
        : null;
    setErroLocal(problema);
    if (!problema) criar.mutate();
  }

  // O 409 (NOME_EM_USO) traz a mensagem pronta no `detail`.
  const erro =
    erroLocal ??
    (criar.isError ? mensagemDeErro(criar.error, 'Não foi possível criar o time.') : null);

  return (
    <Card title="Crie seu time" className="max-w-xl">
      <form onSubmit={enviar} className="flex flex-col gap-4" noValidate>
        <p className="text-sm text-text-muted">
          Dê um nome ao seu time para começar a escalar. Ele precisa ser único na liga.
        </p>
        {erro && <Aviso tipo="erro">{erro}</Aviso>}
        <Campo
          label="Nome do time"
          value={nome}
          maxLength={NOME_MAX}
          autoComplete="off"
          onChange={(e) => setNome(e.target.value)}
        />
        <Campo
          label="Escudo (opcional)"
          dica="Link de uma imagem sua. Por enquanto o app mostra as iniciais do time."
          type="url"
          inputMode="url"
          value={escudo}
          maxLength={ESCUDO_MAX}
          autoComplete="off"
          onChange={(e) => setEscudo(e.target.value)}
        />
        <button type="submit" className={BOTAO_PRIMARIO} disabled={criar.isPending}>
          {criar.isPending ? 'Criando…' : 'Criar time'}
        </button>
      </form>
    </Card>
  );
}
