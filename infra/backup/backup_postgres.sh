#!/usr/bin/env bash
# Backup diário do Postgres (#12): pg_dump em formato custom (comprimido), envio para um storage
# compatível com S3 (Cloudflare R2, Backblaze B2, AWS S3, MinIO) e retenção de N dias.
#
# Roda como serviço cron no Railway (ver infra/backup/Dockerfile e docs/OPERACAO.md) ou na mão:
#
#   DATABASE_URL=postgresql://fantasy:fantasy@localhost:5432/fantasy BACKUP_SOMENTE_LOCAL=1 \
#     infra/backup/backup_postgres.sh
#
# Variáveis:
#   DATABASE_URL            conexão com o banco (o Postgres do Railway expõe DATABASE_URL). Sem ela,
#                           o pg_dump usa PGHOST, PGPORT, PGDATABASE, PGUSER e PGPASSWORD.
#   BACKUP_S3_BUCKET        bucket de destino (obrigatório, exceto com BACKUP_SOMENTE_LOCAL=1)
#   BACKUP_S3_PREFIXO       pasta dentro do bucket (padrão: postgres)
#   BACKUP_S3_ENDPOINT      endpoint S3 (R2: https://<conta>.r2.cloudflarestorage.com); vazio = AWS
#   AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY, AWS_DEFAULT_REGION (R2: auto)
#   BACKUP_RETENCAO_DIAS    apaga do bucket os backups com mais dias que isso (padrão: 14)
#   BACKUP_DIR              pasta local do arquivo (padrão: /tmp/backup)
#   BACKUP_SOMENTE_LOCAL    1 = só gera o arquivo local, sem enviar nem apagar nada
#   APP_ALERTAS_WEBHOOK_URL webhook do Discord para avisar quando o backup falha (opcional)
#   APP_ALERTAS_PREFIXO     prefixo do alerta (padrão: goalfather)
set -Eeuo pipefail

PREFIXO="${BACKUP_S3_PREFIXO:-postgres}"
PREFIXO="${PREFIXO%/}"
RETENCAO_DIAS="${BACKUP_RETENCAO_DIAS:-14}"
DIR="${BACKUP_DIR:-/tmp/backup}"
NOME="fantasy-$(date -u +%Y-%m-%dT%H%M%SZ).dump"
ARQUIVO="$DIR/$NOME"

log() { printf '%s backup: %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"; }

alertar() {
  local mensagem="[${APP_ALERTAS_PREFIXO:-goalfather}] $1"
  log "ALERTA: $mensagem"
  if [[ -n "${APP_ALERTAS_WEBHOOK_URL:-}" ]]; then
    # JSON mínimo do webhook do Discord; aspas e barras da mensagem são escapadas.
    local escapada=${mensagem//\\/\\\\}
    escapada=${escapada//\"/\\\"}
    curl -fsS -m 10 -H 'Content-Type: application/json' \
      -d "{\"content\":\"$escapada\"}" "$APP_ALERTAS_WEBHOOK_URL" >/dev/null \
      || log "não foi possível enviar o alerta"
  fi
}

falhou() {
  alertar "Falha no backup do Postgres (linha $1). Veja os logs do serviço de backup."
  exit 1
}
trap 'falhou $LINENO' ERR

aws_s3() {
  if [[ -n "${BACKUP_S3_ENDPOINT:-}" ]]; then
    aws --endpoint-url "$BACKUP_S3_ENDPOINT" "$@"
  else
    aws "$@"
  fi
}

mkdir -p "$DIR"

log "gerando $ARQUIVO"
if [[ -n "${DATABASE_URL:-}" ]]; then
  pg_dump --format=custom --compress=6 --no-owner --no-acl --dbname="$DATABASE_URL" --file="$ARQUIVO"
else
  pg_dump --format=custom --compress=6 --no-owner --no-acl --file="$ARQUIVO"
fi
# Confere que o arquivo é um dump válido e legível antes de enviar.
INDICE=$(pg_restore --list "$ARQUIVO")
TABELAS=$(grep -c ' TABLE DATA ' <<<"$INDICE" || true)
TAMANHO=$(du -h "$ARQUIVO" | cut -f1)
log "dump ok: $TAMANHO, $TABELAS tabelas com dados"

if [[ "${BACKUP_SOMENTE_LOCAL:-0}" == "1" ]]; then
  log "BACKUP_SOMENTE_LOCAL=1: arquivo mantido em $ARQUIVO, nada enviado"
  exit 0
fi

: "${BACKUP_S3_BUCKET:?defina BACKUP_S3_BUCKET (ou BACKUP_SOMENTE_LOCAL=1)}"
DESTINO="s3://$BACKUP_S3_BUCKET/$PREFIXO"

log "enviando para $DESTINO/$NOME"
aws_s3 s3 cp --only-show-errors "$ARQUIVO" "$DESTINO/$NOME"
rm -f "$ARQUIVO"

# Retenção: a data vem do nome do arquivo (fantasy-AAAA-MM-DDTHHMMSSZ.dump), que não depende do relógio
# do storage. Nunca apaga o backup que acabou de subir.
LIMITE=$(date -u -d "@$(( $(date -u +%s) - RETENCAO_DIAS * 86400 ))" +%Y-%m-%d)
log "apagando backups anteriores a $LIMITE (retenção de $RETENCAO_DIAS dias)"
LISTA=$(aws_s3 s3 ls "$DESTINO/")
APAGADOS=0
while read -r _ _ _ objeto; do
  [[ "$objeto" =~ ^fantasy-([0-9]{4}-[0-9]{2}-[0-9]{2})T[0-9]{6}Z\.dump$ ]] || continue
  if [[ "${BASH_REMATCH[1]}" < "$LIMITE" && "$objeto" != "$NOME" ]]; then
    aws_s3 s3 rm --only-show-errors "$DESTINO/$objeto"
    log "apagado $objeto"
    APAGADOS=$((APAGADOS + 1))
  fi
done <<<"$LISTA"

log "concluído: $NOME enviado, $APAGADOS backup(s) antigo(s) apagado(s)"
