import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import {
  ADMIN_KEY,
  creditosQuery,
  criarCredito,
  estornarCredito,
  type CreditoPatrimonio,
  type SituacaoCredito,
} from '../../api/admin';
import { mensagemDeErro } from '../../api/client';
import { Card } from '../../components/Card';
import { DialogoConfirmacao } from '../../components/DialogoConfirmacao';
import { Aviso, BOTAO_PRIMARIO, BOTAO_SECUNDARIO, Campo } from '../../components/Form';
import { PageHeader } from '../../components/PageHeader';
import { formatarCartoletas } from '../../lib/formato';
import { EstadoConsulta, Etiqueta, Voltar } from './comum';
import { dataHora } from './textos';

const SITUACAO: Record<SituacaoCredito, { texto: string; classe: string }> = {
  VALE: { texto: 'Valendo', classe: 'border-success text-success' },
  ESTORNADO: { texto: 'Estornado', classe: 'border-border text-text-muted' },
  CONSOLIDADO: { texto: 'Consolidado', classe: 'border-primary text-primary' },
};

/** "10", "10,5" ou "10.50" → 10.5; inválido (zero, negativo, mais de 2 casas) → null. */
function lerValor(texto: string): number | null {
  const limpo = texto.trim().replace(',', '.');
  if (!/^\d{1,6}(\.\d{1,2})?$/.test(limpo)) return null;
  const valor = Number(limpo);
  return valor > 0 ? valor : null;
}

/** Créditos de patrimônio (ADMIN, #64): o mesmo valor para todos os times, com motivo e estorno. */
export function PatrimonioAdminPage() {
  const queryClient = useQueryClient();
  const consulta = useQuery(creditosQuery);
  const [valor, setValor] = useState('');
  const [motivo, setMotivo] = useState('');
  const [confirmando, setConfirmando] = useState<'criar' | CreditoPatrimonio | null>(null);
  const [resultado, setResultado] = useState<{ tipo: 'sucesso' | 'erro'; texto: string } | null>(
    null,
  );

  const atualizar = () => {
    void queryClient.invalidateQueries({ queryKey: ADMIN_KEY });
    // O patrimônio de todos mudou, inclusive o do próprio admin.
    void queryClient.invalidateQueries({ queryKey: ['times'] });
  };
  const criacao = useMutation({
    mutationFn: ({ valor, motivo }: { valor: number; motivo: string }) =>
      criarCredito(valor, motivo),
    onSuccess: (credito) => {
      setValor('');
      setMotivo('');
      setResultado({
        tipo: 'sucesso',
        texto: `Crédito de ${formatarCartoletas(credito.valor)} dado a todos os times a partir da rodada ${credito.rodada}.`,
      });
      atualizar();
    },
    onError: (erro) =>
      setResultado({
        tipo: 'erro',
        texto: mensagemDeErro(erro, 'Não foi possível dar o crédito.'),
      }),
  });
  const estorno = useMutation({
    mutationFn: (credito: CreditoPatrimonio) => estornarCredito(credito.id),
    onSuccess: (credito) => {
      setResultado({
        tipo: 'sucesso',
        texto: `Crédito de ${formatarCartoletas(credito.valor)} (${credito.motivo}) estornado.`,
      });
      atualizar();
    },
    onError: (erro) =>
      setResultado({ tipo: 'erro', texto: mensagemDeErro(erro, 'Não foi possível estornar.') }),
  });

  const dados = consulta.data;
  const numero = lerValor(valor);
  const valido = numero !== null && motivo.trim().length > 0;
  const previa =
    dados?.rodadaDoNovo != null && numero !== null
      ? `+${formatarCartoletas(numero)} para ${dados.times} ${dados.times === 1 ? 'time' : 'times'} a partir da rodada ${dados.rodadaDoNovo}.`
      : null;

  function enviar(evento: FormEvent) {
    evento.preventDefault();
    if (valido) {
      setResultado(null);
      setConfirmando('criar');
    }
  }

  function confirmar() {
    if (confirmando === 'criar' && numero !== null) {
      criacao.mutate({ valor: numero, motivo: motivo.trim() });
    } else if (confirmando && confirmando !== 'criar') {
      estorno.mutate(confirmando);
    }
    setConfirmando(null);
  }

  return (
    <>
      <Voltar />
      <PageHeader title="Patrimônio">
        Dê cartoletas extras a todos os times de uma vez, por exemplo um patrocínio.
      </PageHeader>

      {!dados ? (
        <EstadoConsulta erro={consulta.error} onTentar={() => void consulta.refetch()} />
      ) : (
        <div className="flex max-w-2xl flex-col gap-6">
          {resultado && <Aviso tipo={resultado.tipo}>{resultado.texto}</Aviso>}

          <Card title="Novo crédito">
            {dados.rodadaDoNovo === null ? (
              <p className="text-sm text-text-muted">
                A temporada {dados.temporada} já terminou: não há rodada para um crédito valer.
              </p>
            ) : (
              <form className="flex flex-col gap-3" onSubmit={enviar} noValidate>
                <Campo
                  label="Valor (C$)"
                  inputMode="decimal"
                  placeholder="10,00"
                  value={valor}
                  onChange={(e) => setValor(e.target.value)}
                  dica="Positivo, com até 2 casas decimais. Vale igual para todos os times."
                />
                <Campo
                  label="Motivo"
                  placeholder="Patrocínio Empresa XYZ"
                  maxLength={200}
                  value={motivo}
                  onChange={(e) => setMotivo(e.target.value)}
                  dica="Os participantes veem este texto na escalação."
                />
                <p className="text-sm text-text-muted" aria-live="polite">
                  {previa ??
                    `Com o mercado aberto, vale na hora; fechado, a partir da rodada seguinte (agora: rodada ${dados.rodadaDoNovo}).`}
                </p>
                <button
                  type="submit"
                  className={`${BOTAO_PRIMARIO} self-start`}
                  disabled={!valido || criacao.isPending}
                >
                  {criacao.isPending ? 'Dando crédito…' : 'Dar crédito'}
                </button>
              </form>
            )}
          </Card>

          <Card title={`Créditos de ${dados.temporada}`}>
            {dados.creditos.length === 0 ? (
              <p className="text-sm text-text-muted">Nenhum crédito dado nesta temporada.</p>
            ) : (
              <ul aria-label="Créditos" className="flex flex-col divide-y divide-border">
                {dados.creditos.map((credito) => (
                  <li key={credito.id} className="flex flex-wrap items-center gap-3 py-3">
                    <div className="flex min-w-0 flex-1 flex-col gap-1">
                      <p className="flex flex-wrap items-center gap-2">
                        <strong className="text-text tabular-nums">
                          +{formatarCartoletas(credito.valor)}
                        </strong>
                        <span className="truncate text-text">{credito.motivo}</span>
                        <Etiqueta classe={SITUACAO[credito.situacao].classe}>
                          {SITUACAO[credito.situacao].texto}
                        </Etiqueta>
                      </p>
                      <p className="text-xs text-text-muted">
                        A partir da rodada {credito.rodada} · {credito.criadoPor ?? 'conta apagada'}{' '}
                        em {dataHora(credito.criadoEm)}
                        {credito.estornadoEm && ` · estornado em ${dataHora(credito.estornadoEm)}`}
                      </p>
                    </div>
                    {credito.situacao === 'VALE' && (
                      <button
                        type="button"
                        className={`${BOTAO_SECUNDARIO} text-danger`}
                        disabled={estorno.isPending}
                        aria-label={`Estornar ${credito.motivo}`}
                        onClick={() => {
                          setResultado(null);
                          setConfirmando(credito);
                        }}
                      >
                        Estornar
                      </button>
                    )}
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>
      )}

      {confirmando === 'criar' && numero !== null && dados && (
        <DialogoConfirmacao
          titulo="Dar crédito a todos os times?"
          confirmar="Dar crédito"
          onConfirmar={confirmar}
          onCancelar={() => setConfirmando(null)}
        >
          <p>
            <strong>+{formatarCartoletas(numero)}</strong> para {dados.times}{' '}
            {dados.times === 1 ? 'time' : 'times'} a partir da rodada {dados.rodadaDoNovo}, com o
            motivo “{motivo.trim()}”.
          </p>
          <p>Dá para estornar até a rodada {dados.rodadaDoNovo} ser consolidada.</p>
        </DialogoConfirmacao>
      )}
      {confirmando && confirmando !== 'criar' && (
        <DialogoConfirmacao
          titulo="Estornar o crédito?"
          confirmar="Estornar"
          perigo
          onConfirmar={confirmar}
          onCancelar={() => setConfirmando(null)}
        >
          <p>
            {formatarCartoletas(confirmando.valor)} ({confirmando.motivo}) sai do patrimônio de
            todos os times. Quem já escalou contando com ele pode ficar sem saldo e precisar mudar o
            time.
          </p>
        </DialogoConfirmacao>
      )}
    </>
  );
}
