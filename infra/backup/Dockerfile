# syntax=docker/dockerfile:1
# Serviço cron de backup do Postgres no Railway (#12). Ver docs/OPERACAO.md.
# pg_dump 17 lê servidores Postgres 17 e anteriores.
FROM postgres:17-alpine
RUN apk add --no-cache bash aws-cli curl coreutils
WORKDIR /backup
COPY backup_postgres.sh restaurar_postgres.sh ./
RUN chmod +x backup_postgres.sh restaurar_postgres.sh
USER postgres
# Executa uma vez e termina: o Railway agenda pelo "Cron Schedule" do serviço.
ENTRYPOINT ["/backup/backup_postgres.sh"]
