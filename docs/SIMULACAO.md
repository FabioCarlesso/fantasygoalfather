# Temporada simulada (teste do jogo inteiro)

`scripts/simular_temporada.py` monta na temporada atual (2027) uma simulação com dados reais do Cartola 2026, sem a
API-Football. Por padrão, as rodadas 1 a 3 do app são as rodadas 28 a 30 de 2026. Precisa de `data/cartola/2026`
(ver [scripts/README.md](../scripts/README.md#backup)). O script só gera SQL em `data/simulacao/`; nada é executado.

## O que a simulação faz

- Cria um schema `simulacao` no banco, com tudo o que foi criado, para poder desfazer.
- **Tira do mercado os atletas que vieram da API-Football** (ficam sem clube) e os devolve no `99-remover.sql`.
- Recusa-se a rodar se a temporada atual já tem rodadas, se o 1º jogo já passou ou se já foi semeada.
- Cria as partidas com `resultado_manual`: o app não pergunta o status à API-Football (o plano gratuito recusa a
  temporada simulada). **As parciais só existem depois do `rodada-N.sql`**: sem ele, todos ficam com 0 e a rodada
  não consolida. Numa simulação semeada antes disso, rode uma vez o `resultado-manual.sql`
  (`python3 scripts/simular_temporada.py resultado-manual`), senão o log recebe um erro da API a cada 15 min.

Durante a simulação, a sincronização diária precisa ficar desligada (`API_FOOTBALL_SYNC_CRON=-` no `backend`): ela
devolveria o clube aos atletas da API, e o mercado ficaria com atletas duplicados. Pelo mesmo motivo, não use
`POST /api/admin/sincronizacao`. Não rode `precos-iniciais`: os preços já vêm prontos.

## Passo a passo

Os comandos usam `SQL`, o modo de abrir o `psql` do banco:

```bash
# local (docker compose)
SQL="docker exec -i fantasygoalfather-postgres psql -U fantasy -d fantasy -v ON_ERROR_STOP=1"
```

**Em produção** (usado em 11/12/2026), sem expor o banco: no Railway, *Postgres → Console*, envie o arquivo pelo
painel *Files* (vai para a pasta do terminal, ex. `/tmp`) e rode
`psql -U postgres -d railway -v ON_ERROR_STOP=1 -f /tmp/<arquivo>.sql`. Confira antes com `sha256sum`. Os arquivos
somem quando o container reinicia: envie cada um na hora de usar.

1. Opcional: backup do banco ([OPERACAO.md](OPERACAO.md#5-backup-diário-do-postgres)). Antes do lançamento, sem dados
   do grupo, não é preciso: o `99-remover.sql` desfaz tudo.
2. `API_FOOTBALL_SYNC_CRON=-` no `backend` e esperar o redeploy.
3. Gerar e semear. O intervalo padrão entre rodadas é de 24 h:
   ```bash
   python3 scripts/simular_temporada.py gerar --inicio 2026-12-12T20:00
   $SQL < data/simulacao/01-semear.sql
   ```
4. Cada pessoa monta o time. O mercado fecha sozinho 1 min antes do 1º jogo.
5. Com o mercado fechado, lançar placares e scouts da rodada:
   ```bash
   $SQL < data/simulacao/rodada-1.sql
   ```
   Em até 15 min o app consolida e abre a rodada seguinte. Para ver as parciais antes disso, rode a apuração logo
   depois do arquivo (*Administração → Rodada e scouts*).
6. `$SQL < data/simulacao/conferir-1.sql` compara com o Cartola: `diferentes` deve ser 0.
7. Repetir 4 a 6 nas outras rodadas. **Lance cada rodada antes do 1º jogo da seguinte**; se não der tempo, remarque
   (da última rodada para a primeira):
   ```bash
   python3 scripts/simular_temporada.py remarcar --rodada 2 --inicio 2026-12-14T20:00
   $SQL < data/simulacao/remarcar-2.sql
   ```
8. **Desfazer:** `$SQL < data/simulacao/99-remover.sql` e remover `API_FOOTBALL_SYNC_CRON`. Contas, ligas e nomes dos
   times ficam; escalações, pontos e resultados da simulação somem.
