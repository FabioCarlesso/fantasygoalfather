#!/usr/bin/env python3
"""
Monta uma temporada simulada na temporada atual do app com o arquivo do Cartola 2026, para testar o jogo inteiro sem
a API-Football: mercado, escalação, parciais, consolidação, preços e ranking.

Só gera arquivos SQL em data/simulacao/ (fora do git); não conecta em banco nenhum:

  01-semear.sql      clubes, atletas, preços, rodadas e partidas (sem placar, no futuro)
  rodada-N.sql       placares e scouts da rodada N: rodar depois que o mercado dela fechar
  conferir-N.sql     só leitura: pontos do app x pontos oficiais do Cartola na rodada N
  99-remover.sql     apaga a simulação e devolve o catálogo como estava

Uso:
    python3 scripts/simular_temporada.py gerar --inicio 2026-12-12T20:00
    python3 scripts/simular_temporada.py remarcar --rodada 2 --inicio 2026-12-13T21:00

Cada arquivo é uma transação só, com travas: se algo não estiver como esperado, nada é gravado. Horários sem fuso são
de Brasília. Passo a passo: docs/SIMULACAO.md. Só a biblioteca padrão do Python (3.8+).
"""
import argparse
import csv
import datetime as dt
import json
import os
import sys

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BRASILIA = dt.timezone(dt.timedelta(hours=-3))
SCOUTS = ["G", "A", "FT", "FD", "FF", "FS", "PS", "DS", "SG", "DE", "DP", "GS", "CA", "CV", "GC", "PP", "PC", "FC",
          "I"]
TECNICO = "6"
# Abreviação no Cartola → nome no app e nomes (minúsculos) do mesmo clube na API-Football, para não duplicar.
CLUBES = {
    "BAH": ("Bahia", ["bahia"]), "BOT": ("Botafogo", ["botafogo"]),
    "CAM": ("Atlético-MG", ["atletico-mg", "atletico mineiro"]),
    "CAP": ("Athletico-PR", ["atletico paranaense", "athletico paranaense"]),
    "CFC": ("Coritiba", ["coritiba"]), "CHA": ("Chapecoense", ["chapecoense", "chapecoense-sc"]),
    "COR": ("Corinthians", ["corinthians"]), "CRU": ("Cruzeiro", ["cruzeiro"]),
    "FLA": ("Flamengo", ["flamengo"]), "FLU": ("Fluminense", ["fluminense"]),
    "GRE": ("Grêmio", ["gremio"]), "INT": ("Internacional", ["internacional"]),
    "MIR": ("Mirassol", ["mirassol"]), "PAL": ("Palmeiras", ["palmeiras"]),
    "RBB": ("Bragantino", ["rb bragantino", "bragantino"]), "REM": ("Remo", ["remo"]),
    "SAN": ("Santos", ["santos"]), "SAO": ("São Paulo", ["sao paulo"]),
    "VAS": ("Vasco", ["vasco da gama", "vasco"]), "VIT": ("Vitória", ["vitoria"]),
}


def q(valor):
    """Literal SQL."""
    if valor is None:
        return "NULL"
    if isinstance(valor, bool):
        return "TRUE" if valor else "FALSE"
    if isinstance(valor, (int, float)):
        return repr(valor)
    return "'" + str(valor).replace("'", "''") + "'"


def valores(linhas):
    return ",\n".join("(" + ", ".join(q(v) for v in linha) + ")" for linha in linhas)


def horario(texto):
    h = dt.datetime.fromisoformat(texto)
    return h if h.tzinfo else h.replace(tzinfo=BRASILIA)


def horarios(inicio, quantos):
    """Dois jogos por horário, a cada 30 minutos."""
    return [inicio + dt.timedelta(minutes=30 * (i // 2)) for i in range(quantos)]


class Arquivo:
    """O arquivo do Cartola 2026 recortado nas rodadas pedidas."""

    def __init__(self, pasta, rodadas):
        self.rodadas = rodadas
        ler = lambda nome: list(csv.DictReader(open(os.path.join(pasta, "csv", nome), encoding="utf-8")))  # noqa: E731
        scouts, partidas = ler("scouts_por_rodada.csv"), ler("partidas.csv")
        self.fim = {a["atleta_id"]: a for a in ler("atletas_fim_temporada.csv")}
        self.escalacoes = ler("escalacoes.csv")
        self.clubes_csv = {c["clube_id"]: c for c in ler("clubes.csv")}
        self.fotos = {}
        mercado = os.path.join(pasta, "api", "atletas", "mercado.json")
        if os.path.exists(mercado):
            with open(mercado, encoding="utf-8") as f:
                for a in json.load(f)["atletas"]:
                    if a.get("foto"):
                        self.fotos[str(a["atleta_id"])] = a["foto"].replace("FORMATO", "220x220")
        self.scouts = {r: [s for s in scouts if int(s["rodada"]) == r] for r in rodadas}
        self.partidas = {r: sorted((p for p in partidas if int(p["rodada"]) == r),
                                   key=lambda p: (p["data"], int(p["partida_id"]))) for r in rodadas}
        for r in rodadas:
            if not self.partidas[r] or not self.scouts[r]:
                raise SystemExit("Rodada {} não está no arquivo".format(r))
        recentes = range(min(rodadas) - 3, min(rodadas))
        self.provaveis = {s["atleta_id"] for s in scouts if int(s["rodada"]) in recentes}

    def clubes(self):
        ids = {p[k] for ps in self.partidas.values() for p in ps for k in ("clube_casa_id", "clube_visitante_id")}
        saida = []
        for i in sorted(ids, key=int):
            abreviacao = self.clubes_csv[i]["abreviacao"]
            nome, alias = CLUBES.get(abreviacao, (abreviacao, []))
            saida.append((int(i), nome, abreviacao, self.clubes_csv[i]["escudo_60x60"], "|".join(alias)))
        return saida

    def atletas(self):
        """(cartola_id, nome, apelido, posição, clube, status, foto, preço, média, jogos)."""
        visto = {}  # primeira aparição nas rodadas: clube, posição e preço daquele momento
        for r in self.rodadas:
            for s in self.scouts[r]:
                visto.setdefault(s["atleta_id"], dict(s))
            for e in self.escalacoes:
                # Técnico demitido que alguém manteve escalado: no Cartola fez 0, aqui pontuaria pelo clube.
                if int(e["rodada"]) == r and (e["posicao_id"] != TECNICO or e["atleta_id"] in visto):
                    visto.setdefault(e["atleta_id"], dict(e)).setdefault("preco", e["preco"])
        clubes = {str(c[0]) for c in self.clubes()}
        # O app pontua todo técnico do clube: fica só quem dirigiu o clube nestas rodadas, se houver algum.
        dirigidos = {v["clube_id"] for v in visto.values() if v["posicao_id"] == TECNICO}
        saida = []
        for i in sorted(set(self.fim) | set(visto), key=int):
            fim, v = self.fim.get(i), visto.get(i)
            base = v or fim
            if base["clube_id"] not in clubes:
                continue
            if base["posicao_id"] == TECNICO and not v and base["clube_id"] in dirigidos:
                continue
            if base["posicao_id"] == TECNICO or i in self.provaveis:
                status = "PROVAVEL"
            elif fim and fim["status_id"] == "5":
                status = "CONTUNDIDO"
            else:
                status = "NULO"
            preco = float(fim["preco"]) if fim else (float(v["preco"]) if "preco" in v else None)
            saida.append((int(i), fim["nome"] if fim else v["apelido"], base["apelido"], int(base["posicao_id"]),
                          int(base["clube_id"]), status, self.fotos.get(i), preco,
                          float(fim["media"]) if fim else 0.0, int(fim["jogos"]) if fim else 0))
        return saida

    def scouts_da_rodada(self, rodada):
        """(participações, scouts) dos jogadores nas partidas válidas: ids do Cartola."""
        partida_do_clube = {}
        for p in self.partidas[rodada]:
            if p["valida"] == "True":
                for k in ("clube_casa_id", "clube_visitante_id"):
                    partida_do_clube[p[k]] = int(p["partida_id"])
        participacoes, linhas = [], []
        for s in self.scouts[rodada]:
            if s["posicao_id"] == TECNICO or s["clube_id"] not in partida_do_clube:
                continue
            atleta, partida = int(s["atleta_id"]), partida_do_clube[s["clube_id"]]
            participacoes.append((atleta, partida, int(s["clube_id"]), s["entrou_em_campo"] == "True"))
            for codigo in SCOUTS:
                quantidade = int(float(s[codigo] or 0))
                if quantidade:
                    linhas.append((atleta, partida, codigo, quantidade))
        return participacoes, linhas


ABRIR = "BEGIN;\nSET LOCAL lock_timeout = '30s';\n"
EXIGIR_SIMULACAO = """DO $$ BEGIN
  IF to_regclass('simulacao.rodada') IS NULL THEN
    RAISE EXCEPTION 'Não há simulação neste banco: nada foi feito';
  END IF;
END $$;
"""


def sql_semear(arq, inicios):
    partidas = []
    for numero, (rodada, inicio) in enumerate(zip(arq.rodadas, inicios), 1):
        for p, quando in zip(arq.partidas[rodada], horarios(inicio, len(arq.partidas[rodada]))):
            partidas.append((int(p["partida_id"]), numero, int(p["clube_casa_id"]), int(p["clube_visitante_id"]),
                             quando.isoformat(), p["valida"] == "True"))
    return ABRIR + """DO $$ BEGIN
  IF to_regnamespace('simulacao') IS NOT NULL THEN
    RAISE EXCEPTION 'A simulação já foi semeada: rode 99-remover.sql antes';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM temporada WHERE atual AND ano = 2027) THEN
    RAISE EXCEPTION 'A temporada atual não é 2027';
  END IF;
  IF EXISTS (SELECT 1 FROM rodada r JOIN temporada t ON t.id = r.temporada_id WHERE t.atual) THEN
    RAISE EXCEPTION 'A temporada atual já tem rodadas: a simulação não pode se misturar com dados reais';
  END IF;
  IF timestamptz {inicio} < now() + interval '10 minutes' THEN
    RAISE EXCEPTION 'O primeiro jogo ({inicio_texto}) já passou ou está muito perto: gere os arquivos de novo';
  END IF;
END $$;

CREATE SCHEMA simulacao;

-- Catálogo da API-Football: sai do mercado durante a simulação (o clube volta no 99-remover.sql).
CREATE TABLE simulacao.clube_anterior AS SELECT id AS atleta_id, clube_id FROM atleta WHERE clube_id IS NOT NULL;
UPDATE atleta SET clube_id = NULL WHERE clube_id IS NOT NULL;

-- Clubes: reaproveita os que já existem.
CREATE TABLE simulacao.clube (cartola_id BIGINT PRIMARY KEY, nome TEXT, abreviacao TEXT, escudo TEXT, alias TEXT,
                              clube_id BIGINT UNIQUE, criado BOOLEAN NOT NULL DEFAULT FALSE);
INSERT INTO simulacao.clube (cartola_id, nome, abreviacao, escudo, alias) VALUES
{clubes};
UPDATE simulacao.clube s SET clube_id = (
    SELECT c.id FROM clube c WHERE lower(c.nome) = lower(s.nome) OR lower(c.nome) = ANY (string_to_array(s.alias, '|'))
    ORDER BY c.id LIMIT 1);
UPDATE simulacao.clube SET criado = TRUE, clube_id = nextval(pg_get_serial_sequence('public.clube', 'id'))
WHERE clube_id IS NULL;
INSERT INTO clube (id, nome, abreviacao, escudo_url)
SELECT clube_id, nome, abreviacao, escudo FROM simulacao.clube WHERE criado;

-- Atletas e preços da rodada 1.
CREATE TABLE simulacao.atleta (cartola_id BIGINT PRIMARY KEY, nome TEXT, apelido TEXT, posicao_id INT,
                               clube_cartola_id BIGINT, status TEXT, foto TEXT, preco NUMERIC, media NUMERIC,
                               jogos INT, atleta_id BIGINT UNIQUE);
INSERT INTO simulacao.atleta (cartola_id, nome, apelido, posicao_id, clube_cartola_id, status, foto, preco, media,
                              jogos) VALUES
{atletas};
UPDATE simulacao.atleta SET atleta_id = nextval(pg_get_serial_sequence('public.atleta', 'id'));
INSERT INTO atleta (id, nome, apelido, posicao_id, clube_id, status, foto_url)
SELECT a.atleta_id, a.nome, a.apelido, a.posicao_id, c.clube_id, a.status, a.foto
FROM simulacao.atleta a JOIN simulacao.clube c ON c.cartola_id = a.clube_cartola_id;

CREATE TABLE simulacao.rodada (numero INT PRIMARY KEY, origem INT NOT NULL, rodada_id BIGINT NOT NULL);
INSERT INTO simulacao.rodada (numero, origem, rodada_id)
SELECT v.numero, v.origem, nextval(pg_get_serial_sequence('public.rodada', 'id')) FROM (VALUES
{rodadas}) v (numero, origem);
INSERT INTO rodada (id, temporada_id, numero)
SELECT s.rodada_id, t.id, s.numero FROM simulacao.rodada s CROSS JOIN temporada t WHERE t.atual;

INSERT INTO atleta_rodada (atleta_id, rodada_id, preco, media, jogos)
SELECT a.atleta_id, r.rodada_id, COALESCE(a.preco, f.preco), a.media, a.jogos
FROM simulacao.atleta a
JOIN simulacao.rodada r ON r.numero = 1
CROSS JOIN temporada t
LEFT JOIN faixa_preco_inicial f ON f.temporada_id = t.id AND f.posicao_id = a.posicao_id
WHERE t.atual;

CREATE TABLE simulacao.partida (cartola_id BIGINT PRIMARY KEY, numero INT, casa BIGINT, visitante BIGINT,
                                data_hora TIMESTAMPTZ, valida BOOLEAN, partida_id BIGINT UNIQUE);
INSERT INTO simulacao.partida (cartola_id, numero, casa, visitante, data_hora, valida) VALUES
{partidas};
UPDATE simulacao.partida SET partida_id = nextval(pg_get_serial_sequence('public.partida', 'id'));
-- resultado_manual: o resultado vem do rodada-N.sql, e o app não pergunta o status à API-Football (que recusa
-- a temporada simulada e encheria o log de erros enquanto a rodada não é lançada).
INSERT INTO partida (id, rodada_id, clube_casa_id, clube_visitante_id, data_hora, status, resultado_manual)
SELECT p.partida_id, r.rodada_id, cc.clube_id, cv.clube_id, p.data_hora,
       CASE WHEN p.valida THEN 'AGENDADA' ELSE 'ADIADA' END, TRUE
FROM simulacao.partida p
JOIN simulacao.rodada r ON r.numero = p.numero
JOIN simulacao.clube cc ON cc.cartola_id = p.casa
JOIN simulacao.clube cv ON cv.cartola_id = p.visitante;
COMMIT;

SELECT (SELECT COUNT(*) FROM simulacao.clube) AS clubes, (SELECT COUNT(*) FROM simulacao.atleta) AS atletas,
       (SELECT COUNT(*) FROM simulacao.rodada) AS rodadas, (SELECT COUNT(*) FROM simulacao.partida) AS partidas;
""".format(inicio=q(inicios[0].isoformat()), inicio_texto=inicios[0].strftime("%d/%m %H:%M"),
           clubes=valores(arq.clubes()), atletas=valores(arq.atletas()),
           rodadas=valores([(n, r) for n, r in enumerate(arq.rodadas, 1)]),
           partidas=valores(partidas))


def sql_rodada(arq, numero):
    origem = arq.rodadas[numero - 1]
    placares = [(int(p["partida_id"]), int(p["gols_casa"]), int(p["gols_visitante"]))
                for p in arq.partidas[origem] if p["valida"] == "True"]
    participacoes, scouts = arq.scouts_da_rodada(origem)
    tecnicos = [(int(s["atleta_id"]), int(s["clube_id"])) for s in arq.scouts[origem] if s["posicao_id"] == TECNICO]
    return ABRIR + EXIGIR_SIMULACAO + """DO $$
DECLARE situacao TEXT;
BEGIN
  SELECT r.status INTO situacao FROM simulacao.rodada s JOIN rodada r ON r.id = s.rodada_id
  WHERE s.numero = {numero} AND s.origem = {origem} FOR UPDATE OF r;
  IF situacao IS NULL THEN
    RAISE EXCEPTION 'Rodada {numero} (origem {origem}) não é desta simulação: arquivos gerados com outras opções?';
  ELSIF situacao NOT IN ('FECHADO', 'EM_APURACAO') THEN
    RAISE EXCEPTION 'A rodada {numero} está %: só dá para lançar com o mercado fechado e antes de consolidar', situacao;
  END IF;
END $$;

UPDATE partida p SET placar_casa = v.casa, placar_visitante = v.visitante, status = 'ENCERRADA',
                     resultado_manual = TRUE, scouts_manuais = TRUE
FROM (VALUES
{placares}) v (cartola_id, casa, visitante)
JOIN simulacao.partida s ON s.cartola_id = v.cartola_id
WHERE p.id = s.partida_id;

-- Técnicos: o app pontua todos os do clube, então só quem dirigiu o time nesta rodada fica com clube.
UPDATE atleta t SET clube_id = (SELECT c.clube_id FROM (VALUES
{tecnicos}) v (atleta, clube) JOIN simulacao.clube c ON c.cartola_id = v.clube WHERE v.atleta = s.cartola_id)
FROM simulacao.atleta s WHERE s.atleta_id = t.id AND s.posicao_id = 6
  AND EXISTS (SELECT 1 FROM (VALUES
{tecnicos}) v (atleta, clube) WHERE v.clube = s.clube_cartola_id OR v.atleta = s.cartola_id);

-- Rodar de novo regrava tudo.
DELETE FROM scout_atleta_partida WHERE partida_id IN (SELECT partida_id FROM simulacao.partida WHERE numero = {numero});
DELETE FROM participacao_partida WHERE partida_id IN (SELECT partida_id FROM simulacao.partida WHERE numero = {numero});
INSERT INTO participacao_partida (atleta_id, partida_id, clube_id, entrou_em_campo, origem)
SELECT a.atleta_id, p.partida_id, c.clube_id, v.entrou, 'MANUAL'
FROM (VALUES
{participacoes}) v (atleta, partida, clube, entrou)
JOIN simulacao.atleta a ON a.cartola_id = v.atleta
JOIN simulacao.partida p ON p.cartola_id = v.partida
JOIN simulacao.clube c ON c.cartola_id = v.clube;
INSERT INTO scout_atleta_partida (atleta_id, partida_id, codigo, quantidade, origem)
SELECT a.atleta_id, p.partida_id, v.codigo, v.quantidade, 'MANUAL'
FROM (VALUES
{scouts}) v (atleta, partida, codigo, quantidade)
JOIN simulacao.atleta a ON a.cartola_id = v.atleta
JOIN simulacao.partida p ON p.cartola_id = v.partida;
COMMIT;

SELECT COUNT(DISTINCT pp.partida_id) AS partidas, COUNT(*) AS atletas
FROM participacao_partida pp JOIN simulacao.partida p ON p.partida_id = pp.partida_id WHERE p.numero = {numero};
""".format(numero=numero, origem=origem, placares=valores(placares), participacoes=valores(participacoes),
           scouts=valores(scouts), tecnicos=valores(tecnicos))


def sql_conferir(arq, numero):
    linhas = [(int(s["atleta_id"]), s["apelido"], round(float(s["pontuacao"]), 2))
              for s in arq.scouts[arq.rodadas[numero - 1]]]
    return """-- Só leitura. "diferentes" deve ser 0.
WITH oficial (cartola_id, apelido, pontos) AS (VALUES
{linhas}),
comparado AS (
  SELECT o.*, pa.pontos AS app FROM oficial o
  LEFT JOIN simulacao.atleta a ON a.cartola_id = o.cartola_id
  LEFT JOIN pontuacao_atleta_rodada pa ON pa.atleta_id = a.atleta_id
        AND pa.rodada_id = (SELECT rodada_id FROM simulacao.rodada WHERE numero = {numero})
)
SELECT COUNT(*) AS atletas, COUNT(*) FILTER (WHERE app = pontos) AS iguais,
       COUNT(*) FILTER (WHERE app IS DISTINCT FROM pontos) AS diferentes,
       string_agg(apelido || ': app ' || COALESCE(app::text, '-') || ', Cartola ' || pontos, '; ')
           FILTER (WHERE app IS DISTINCT FROM pontos) AS quais
FROM comparado;
""".format(linhas=valores(linhas), numero=numero)


def sql_remarcar(numero, inicio):
    return ABRIR + EXIGIR_SIMULACAO + """DO $$ BEGIN
  IF timestamptz {inicio} < now() + interval '5 minutes' THEN
    RAISE EXCEPTION 'O novo horário já passou ou está muito perto';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM simulacao.rodada s JOIN rodada r ON r.id = s.rodada_id
                 WHERE s.numero = {numero} AND r.status = 'ABERTO') THEN
    RAISE EXCEPTION 'A rodada {numero} não existe ou já fechou';
  END IF;
  IF EXISTS (SELECT 1 FROM simulacao.partida WHERE numero < {numero} AND valida AND data_hora >= {inicio})
     OR EXISTS (SELECT 1 FROM simulacao.partida WHERE numero > {numero} AND valida AND data_hora <= {inicio}) THEN
    RAISE EXCEPTION 'O horário fica fora de ordem com as outras rodadas: remarque-as antes, da última para a primeira';
  END IF;
END $$;
UPDATE rodada SET fechamento_mercado = NULL
WHERE id = (SELECT rodada_id FROM simulacao.rodada WHERE numero = {numero});
UPDATE simulacao.partida s SET data_hora = timestamptz {inicio} + (s.data_hora - base.primeiro)
FROM (SELECT MIN(data_hora) AS primeiro FROM simulacao.partida WHERE numero = {numero}) base
WHERE s.numero = {numero};
UPDATE partida p SET data_hora = s.data_hora FROM simulacao.partida s
WHERE s.partida_id = p.id AND s.numero = {numero};
COMMIT;
""".format(numero=numero, inicio=q(inicio.isoformat()))


SQL_REMOVER = ABRIR + EXIGIR_SIMULACAO + """DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM rodada r JOIN temporada t ON t.id = r.temporada_id
             WHERE t.atual AND r.id NOT IN (SELECT rodada_id FROM simulacao.rodada)) THEN
    RAISE EXCEPTION 'A temporada atual tem rodadas que não são da simulação: nada foi apagado';
  END IF;
END $$;
-- Contas, ligas e times (nome) ficam; escalações, pontos e resultados da simulação saem.
DELETE FROM escalacao WHERE rodada_id IN (SELECT rodada_id FROM simulacao.rodada);
DELETE FROM time_rodada WHERE rodada_id IN (SELECT rodada_id FROM simulacao.rodada);
DELETE FROM atleta_rodada WHERE rodada_id IN (SELECT rodada_id FROM simulacao.rodada);
DELETE FROM scout_atleta_partida WHERE partida_id IN (SELECT partida_id FROM simulacao.partida);
DELETE FROM participacao_partida WHERE partida_id IN (SELECT partida_id FROM simulacao.partida);
DELETE FROM ingestao_partida WHERE partida_id IN (SELECT partida_id FROM simulacao.partida);
DELETE FROM partida WHERE id IN (SELECT partida_id FROM simulacao.partida);
DELETE FROM rodada WHERE id IN (SELECT rodada_id FROM simulacao.rodada);
UPDATE atleta_cartola_2026 SET atleta_id = NULL, vinculo = NULL
WHERE atleta_id IN (SELECT atleta_id FROM simulacao.atleta);
DELETE FROM mapeamento_externo m WHERE m.entidade = 'ATLETA'
  AND m.id_interno IN (SELECT atleta_id FROM simulacao.atleta);
DELETE FROM atleta WHERE id IN (SELECT atleta_id FROM simulacao.atleta);
UPDATE atleta a SET clube_id = s.clube_id FROM simulacao.clube_anterior s
WHERE s.atleta_id = a.id AND a.clube_id IS NULL;
DELETE FROM mapeamento_externo m WHERE m.entidade = 'CLUBE'
  AND m.id_interno IN (SELECT clube_id FROM simulacao.clube WHERE criado);
DELETE FROM clube WHERE id IN (SELECT clube_id FROM simulacao.clube WHERE criado);
DROP SCHEMA simulacao CASCADE;
COMMIT;
"""

# Para uma simulação semeada antes do resultado_manual no 01-semear.sql: o mesmo efeito no banco que já existe.
SQL_RESULTADO_MANUAL = ABRIR + EXIGIR_SIMULACAO + """UPDATE partida SET resultado_manual = TRUE
WHERE id IN (SELECT partida_id FROM simulacao.partida) AND NOT resultado_manual;
COMMIT;
"""


def gravar(pasta, nome, texto):
    os.makedirs(pasta, exist_ok=True)
    caminho = os.path.join(pasta, nome)
    with open(caminho, "w", encoding="utf-8") as f:
        f.write(texto)
    print("{} ({:.0f} KB)".format(os.path.relpath(caminho), len(texto.encode()) / 1024))


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--dados", default=os.path.join(RAIZ, "data"), help="pasta data/ (padrão: a do repositório)")
    p.add_argument("--saida", help="padrão: data/simulacao")
    sub = p.add_subparsers(dest="comando", required=True)
    g = sub.add_parser("gerar", help="gera todos os arquivos")
    g.add_argument("--rodadas", nargs="+", type=int, default=[28, 29, 30], help="rodadas de 2026 (padrão: 28 29 30)")
    g.add_argument("--inicio", required=True, help="1º jogo da rodada 1, ex.: 2026-12-12T20:00 (Brasília)")
    g.add_argument("--intervalo-horas", type=float, default=24, help="entre uma rodada e a seguinte (padrão: 24)")
    r = sub.add_parser("remarcar", help="muda o horário de uma rodada que ainda não fechou")
    r.add_argument("--rodada", type=int, required=True, help="número no app (1, 2, 3...)")
    r.add_argument("--inicio", required=True)
    sub.add_parser("resultado-manual", help="marca o resultado como manual numa simulação já semeada")
    a = p.parse_args(argv)
    saida = a.saida or os.path.join(a.dados, "simulacao")
    if a.comando == "resultado-manual":
        gravar(saida, "resultado-manual.sql", SQL_RESULTADO_MANUAL)
        return
    if a.comando == "remarcar":
        gravar(saida, "remarcar-{}.sql".format(a.rodada), sql_remarcar(a.rodada, horario(a.inicio)))
        return
    if len(set(a.rodadas)) != len(a.rodadas) or a.intervalo_horas <= 0:
        raise SystemExit("Rodadas repetidas ou intervalo inválido")
    arq = Arquivo(os.path.join(a.dados, "cartola", "2026"), a.rodadas)
    inicios = [horario(a.inicio) + dt.timedelta(hours=a.intervalo_horas * i) for i in range(len(a.rodadas))]
    gravar(saida, "01-semear.sql", sql_semear(arq, inicios))
    for n, (origem, inicio) in enumerate(zip(a.rodadas, inicios), 1):
        gravar(saida, "rodada-{}.sql".format(n), sql_rodada(arq, n))
        gravar(saida, "conferir-{}.sql".format(n), sql_conferir(arq, n))
        print("  rodada {} = rodada {} de 2026, 1º jogo {:%d/%m/%Y %H:%M}".format(n, origem, inicio))
    gravar(saida, "99-remover.sql", SQL_REMOVER)


if __name__ == "__main__":
    sys.exit(main())
