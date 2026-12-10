#!/usr/bin/env bash
# Restaura um backup gerado por backup_postgres.sh (#12). Ver docs/OPERACAO.md.
#
#   infra/backup/restaurar_postgres.sh <origem> <url-do-banco-destino>
#
# <origem>: arquivo .dump local, s3://bucket/postgres/fantasy-....dump ou "ultimo" (o backup mais recente
#           em s3://$BACKUP_S3_BUCKET/$BACKUP_S3_PREFIXO). Para o S3, use as mesmas variáveis do backup
#           (BACKUP_S3_ENDPOINT, AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY, AWS_DEFAULT_REGION).
# <url-do-banco-destino>: postgresql://usuario:senha@host:porta/banco. O banco precisa existir.
#           ATENÇÃO: os objetos do backup que já existem no destino são APAGADOS e recriados (--clean).
#
# Exemplo (ensaio num banco local descartável):
#   docker run -d --name restauro -e POSTGRES_PASSWORD=x -p 55432:5432 postgres:17
#   infra/backup/restaurar_postgres.sh ./fantasy-2027-01-27T060000Z.dump postgresql://postgres:x@localhost:55432/postgres
set -Eeuo pipefail

if [[ $# -ne 2 ]]; then
  sed -n '2,17p' "$0"
  exit 2
fi
ORIGEM="$1"
DESTINO="$2"

log() { printf '%s restauro: %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"; }

aws_s3() {
  if [[ -n "${BACKUP_S3_ENDPOINT:-}" ]]; then
    aws --endpoint-url "$BACKUP_S3_ENDPOINT" "$@"
  else
    aws "$@"
  fi
}

TEMP=$(mktemp -d)
trap 'rm -rf "$TEMP"' EXIT

if [[ "$ORIGEM" == "ultimo" ]]; then
  : "${BACKUP_S3_BUCKET:?defina BACKUP_S3_BUCKET para usar \"ultimo\"}"
  PASTA="s3://$BACKUP_S3_BUCKET/${BACKUP_S3_PREFIXO:-postgres}"
  PASTA="${PASTA%/}"
  NOME=$(aws_s3 s3 ls "$PASTA/" | awk '{print $4}' | grep -E '^fantasy-.*\.dump$' | sort | tail -n 1)
  [[ -n "$NOME" ]] || { log "nenhum backup em $PASTA/"; exit 1; }
  ORIGEM="$PASTA/$NOME"
fi

if [[ "$ORIGEM" == s3://* ]]; then
  log "baixando $ORIGEM"
  aws_s3 s3 cp --only-show-errors "$ORIGEM" "$TEMP/backup.dump"
  ARQUIVO="$TEMP/backup.dump"
else
  ARQUIVO="$ORIGEM"
fi

# Esconde a senha da URL no log.
log "restaurando $(basename "$ORIGEM") em $(sed -E 's#(://[^:/@]+):[^@]*@#\1:***@#' <<<"$DESTINO")"
pg_restore --clean --if-exists --no-owner --no-acl --exit-on-error --dbname="$DESTINO" "$ARQUIVO"
log "concluído"
