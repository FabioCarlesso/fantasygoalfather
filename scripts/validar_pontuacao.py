#!/usr/bin/env python3
"""
Valida a pontuação calculada com a API-Football contra a oficial do Cartola numa temporada passada (#20).

Para cada rodada pedida:
  1. lê a tabela da temporada e as estatísticas das partidas do cache (arquivos JSON em data/api-football/<temporada>/
     ou o dump da tabela api_resposta do backend, cache_api_resposta.sql); só consulta a API se --max-requisicoes > 0;
  2. converte as estatísticas em scouts como o backend (ConversorScouts: FT vira FD/FF, GC dos eventos só quando o
     placar indica gol contra, SG pela posição do catálogo e minutos, cartão no banco conta);
  3. calcula os pontos com os pesos de docs/REGRAS.md (lidos da própria tabela do documento);
  4. pareia cada jogador com o atleta do Cartola (dados públicos do repositório caRtola, scouts acumulados na
     temporada, convertidos para a rodada) por nome normalizado + clube (+ posição);
  5. compara por atleta × rodada: erro médio, maior desvio, erro por posição e por scout, e testa mapeamentos
     alternativos (ex.: DS = desarmes + interceptações).

Saída: docs/VALIDACAO-PONTUACAO.md (só o trecho entre os marcadores "gerado" é reescrito; a análise escrita à mão
fica) e o detalhe por atleta em data/validacao-pontuacao/<temporada>/detalhe.csv (fora do git).

Uso:
    python3 scripts/validar_pontuacao.py --baixar-cartola              # só cache; baixa os CSVs do caRtola
    python3 scripts/validar_pontuacao.py --rodadas 1 38 --max-requisicoes 25

Sem --max-requisicoes (padrão 0) não usa a rede nem a chave. Com ele, busca as partidas que faltam na ordem das
rodadas pedidas, 7 s entre chamadas, e para ao atingir o orçamento: rodar de novo continua de onde parou.
Partidas fora da janela do Cartola (adiadas: ninguém do clube pontuou na rodada) nunca são buscadas.
Só a biblioteca padrão do Python (3.8+).
"""
import argparse
import collections
import csv
import difflib
import json
import math
import os
import re
import sys
import unicodedata
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from spike_api_football import Cliente, carregar_chave, para_scouts, _dig  # noqa: E402

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LIGA_SERIE_A = 71
URL_CARTOLA = ("https://raw.githubusercontent.com/henriquepgomide/caRtola/master/data/01_raw/{temporada}/"
               "rodada-{rodada}.csv")
MARCA_INICIO = "<!-- inicio:gerado por scripts/validar_pontuacao.py -->"
MARCA_FIM = "<!-- fim:gerado -->"

SCOUTS = ["G", "A", "FT", "FD", "FF", "FS", "PS", "DS", "SG", "DE", "DP", "GS", "CA", "CV", "GC", "PP", "PC", "FC",
          "I"]
POSICAO_CARTOLA = {"1": "GOL", "2": "LAT", "3": "ZAG", "4": "MEI", "5": "ATA", "6": "TEC"}
ORDEM_POSICOES = ["GOL", "LAT", "ZAG", "MEI", "ATA"]
# Pesos do Cartola 2024, obtidos por mínimos quadrados sobre as 11.116 linhas atleta × rodada de 2024 (reproduzem
# pontos_num em 100% delas). Diferem dos de 2026 (docs/REGRAS.md) só em DS (1,2) e DE (1,0). Servem só para
# conferir a conversão acumulado → rodada; a comparação usa os pesos de docs/REGRAS.md nos dois lados.
PESOS_CARTOLA_2024 = {"G": 8, "A": 5, "FT": 3, "FD": 1.2, "FF": 0.8, "FS": 0.5, "PS": 1, "DS": 1.2, "SG": 5, "DE": 1.0,
                      "DP": 7, "GS": -1, "CA": -1, "CV": -3, "GC": -3, "PP": -4, "PC": -1, "FC": -0.3, "I": -0.1}
# Nome do clube no Cartola (normalizado) → nome na API-Football (normalizado), quando diferem.
ALIAS_CLUBES = {
    "athletico pr": "atletico paranaense", "atletico go": "atletico goianiense", "atletico mg": "atletico mg",
    "bragantino": "rb bragantino", "vasco": "vasco da gama", "fortaleza": "fortaleza ec",
}
PARTICULAS = {"da", "de", "do", "das", "dos", "e", "jr", "junior", "filho", "neto"}


# ---------------------------------------------------------------------------------------------------------------
# Pesos

def ler_pesos(caminho):
    """Pesos da tabela "Pontuação dos scouts" de docs/REGRAS.md: {scout: pontos}."""
    pesos = {}
    dentro = False
    with open(caminho, encoding="utf-8") as f:
        linhas = f.readlines()
    for linha in linhas:
        if linha.startswith("## "):
            dentro = "Pontuação dos scouts" in linha
            continue
        m = re.match(r"\|\s*([A-Z]{1,2})\s*\|[^|]*\|\s*([+\-−]?\d+(?:,\d+)?)\s*\|", linha) if dentro else None
        if m:
            pesos[m.group(1)] = float(m.group(2).replace("−", "-").replace(",", "."))
    faltando = set(SCOUTS) - set(pesos)
    if faltando:
        sys.exit("Pesos ausentes em {}: {}".format(caminho, sorted(faltando)))
    return pesos


def pontos(scouts, pesos):
    return round(sum(pesos[k] * v for k, v in scouts.items() if k in pesos), 2)


# ---------------------------------------------------------------------------------------------------------------
# Cache da API-Football

def _desescapar_copy(s):
    """Desfaz o escape do formato texto do COPY do PostgreSQL."""
    especiais = {"n": "\n", "t": "\t", "r": "\r", "b": "\b", "f": "\f", "v": "\v"}
    saida, i = [], 0
    while i < len(s):
        if s[i] == "\\" and i + 1 < len(s):
            saida.append(especiais.get(s[i + 1], s[i + 1]))
            i += 2
        else:
            saida.append(s[i])
            i += 1
    return "".join(saida)


def ler_dump(caminho):
    """Linhas de api_resposta num dump do pg_dump (COPY): {(endpoint, parametros): corpo}."""
    respostas = {}
    if not os.path.exists(caminho):
        return respostas
    colunas = None
    with open(caminho, encoding="utf-8") as f:
        for linha in f:
            if colunas is None:
                m = re.match(r"COPY public\.api_resposta \(([^)]*)\) FROM stdin;", linha)
                if m:
                    colunas = [c.strip() for c in m.group(1).split(",")]
                continue
            if linha.startswith("\\."):
                break
            valores = dict(zip(colunas, linha.rstrip("\n").split("\t")))
            corpo = json.loads(_desescapar_copy(valores["corpo"]))
            respostas[(valores["endpoint"], valores["parametros"])] = corpo
    return respostas


class Fonte:
    """Lê do cache (JSON do script > dump do backend) e, dentro do orçamento, da API (gravando no cache JSON)."""

    def __init__(self, pasta, dump, max_requisicoes, reserva, intervalo):
        self.pasta = pasta
        self.dump = ler_dump(dump)
        self.max = max_requisicoes
        self.reserva = reserva
        self.intervalo = intervalo
        self.cliente = None

    @property
    def gastas(self):
        return self.cliente.requisicoes if self.cliente else 0

    def restantes(self):
        return self.max - self.gastas

    def em_cache(self, endpoint, parametros, arquivo):
        caminho = os.path.join(self.pasta, arquivo)
        if os.path.exists(caminho):
            with open(caminho, encoding="utf-8") as f:
                return json.load(f)
        return self.dump.get((endpoint, parametros))

    def buscar(self, endpoint, arquivo, **params):
        if self.restantes() <= 0:
            return None
        if self.cliente is None:
            self.cliente = Cliente(carregar_chave(), self.pasta, reserva=self.reserva, intervalo=self.intervalo)
        print("  API {} {} ({}/{})".format(endpoint, params, self.gastas + 1, self.max))
        dados = self.cliente.get(endpoint, arquivo, **params)
        return None if dados.get("errors") else dados


def tabela_da_temporada(fonte, temporada):
    corpo = fonte.em_cache("fixtures", "league={}&season={}".format(LIGA_SERIE_A, temporada),
                           "fixtures_{}.json".format(temporada))
    if corpo is None:
        corpo = fonte.buscar("fixtures", "fixtures_{}.json".format(temporada), league=LIGA_SERIE_A, season=temporada)
    if corpo is None:
        sys.exit("Tabela da temporada {} fora do cache e sem orçamento para buscar.".format(temporada))
    por_rodada = collections.defaultdict(list)
    for p in corpo["response"]:
        m = re.search(r"(\d+)$", p["league"]["round"])
        if m:
            por_rodada[int(m.group(1))].append(p)
    return por_rodada


# ---------------------------------------------------------------------------------------------------------------
# Conversão (espelha ingestao.scouts.ConversorScouts)

def precisa_de_eventos(jogadores, gols_por_clube):
    for time_ in jogadores["response"]:
        placar = gols_por_clube.get(str(time_["team"]["id"]))
        gols = sum(_dig(j["statistics"][0], ("goals", "total")) or 0 for j in time_["players"])
        if placar is not None and placar > gols:
            return True
    return False


def gols_contra(eventos):
    gc = collections.Counter()
    for e in (eventos or {}).get("response", []):
        if (e.get("type") or "").lower() == "goal" and (e.get("detail") or "").lower() == "own goal":
            if _dig(e, ("player", "id")):
                gc[str(e["player"]["id"])] += 1
    return gc


def converter_partida(jogadores, eventos, gols_por_clube, posicao_catalogo=None, minutos_minimos_sg=1):
    """Lista de dicts por jogador listado: id, nome, clube, posicao_api, minutos, entrou, scouts, est."""
    gc = gols_contra(eventos)
    posicao_catalogo = posicao_catalogo or {}
    saida = []
    for time_ in jogadores["response"]:
        clube = str(time_["team"]["id"])
        adversario = [c for c in gols_por_clube if c != clube]
        sofridos = gols_por_clube[adversario[0]] if len(gols_por_clube) == 2 and adversario else None
        for item in time_["players"]:
            pid = _dig(item, ("player", "id"))
            if not pid:
                continue
            pid = str(pid)
            est = item["statistics"][0]
            letra = _dig(est, ("games", "position"))
            sc = para_scouts(est, sofridos, letra, posicao_catalogo.get(pid), minutos_minimos_sg)
            if gc.get(pid):
                sc["GC"] = gc[pid]
            minutos = _dig(est, ("games", "minutes"))
            saida.append({"id": pid, "nome": item["player"]["name"], "clube": clube, "posicao_api": letra,
                          "minutos": minutos, "entrou": bool(minutos and minutos > 0), "scouts": sc, "est": est})
    return saida


def estatisticas_incompletas(jogadores, gols_por_clube):
    """Times cujo goleiro (soma de goals.conceded de quem jogou como G) não sofreu o placar do adversário: sinal
    de que a API devolveu a partida com estatísticas faltando (nos dados de 2024, vêm também sem cartões)."""
    times = []
    for time_ in jogadores["response"]:
        clube = str(time_["team"]["id"])
        adversario = [c for c in gols_por_clube if c != clube]
        if not adversario:
            continue
        sofridos = sum(_dig(j["statistics"][0], ("goals", "conceded")) or 0 for j in time_["players"]
                       if _dig(j["statistics"][0], ("games", "position")) == "G"
                       and _dig(j["statistics"][0], ("games", "minutes")))
        if sofridos != gols_por_clube[adversario[0]]:
            times.append(time_["team"]["name"])
    return times


# ---------------------------------------------------------------------------------------------------------------
# Cartola

def baixar_cartola(pasta, temporada):
    os.makedirs(pasta, exist_ok=True)
    for r in range(1, 39):
        destino = os.path.join(pasta, "rodada-{}.csv".format(r))
        if os.path.exists(destino):
            continue
        url = URL_CARTOLA.format(temporada=temporada, rodada=r)
        print("  baixando", url)
        with urllib.request.urlopen(url, timeout=60) as resp:
            conteudo = resp.read()
        with open(destino, "wb") as f:
            f.write(conteudo)


def carregar_cartola(pasta, ate_rodada):
    """Scouts por rodada de cada atleta: {rodada: [atleta]}. Os CSVs do caRtola trazem scouts ACUMULADOS na
    temporada; o da rodada é a diferença para o último acumulado visto do mesmo atleta."""
    por_rodada = {}
    acumulado = {}
    conferidos = reproduzidos = 0
    for r in range(1, ate_rodada + 1):
        caminho = os.path.join(pasta, "rodada-{}.csv".format(r))
        if not os.path.exists(caminho):
            sys.exit("Falta {} (use --baixar-cartola).".format(caminho))
        atletas = []
        with open(caminho, encoding="utf-8", newline="") as f:
            for linha in csv.DictReader(f):
                aid = linha["atletas.atleta_id"]
                total = {k: float(linha[k]) if linha.get(k) else 0.0 for k in SCOUTS}
                anterior = acumulado.get(aid, {})
                sc = {k: int(round(total[k] - anterior.get(k, 0.0))) for k in SCOUTS}
                sc = {k: v for k, v in sc.items() if v}
                acumulado[aid] = total
                posicao = POSICAO_CARTOLA.get(linha["atletas.posicao_id"])
                entrou = linha["atletas.entrou_em_campo"] == "True"
                if posicao == "TEC" or not (entrou or sc):
                    continue
                oficial = float(linha["atletas.pontos_num"] or 0)
                conferidos += 1
                reproduzidos += abs(pontos(sc, PESOS_CARTOLA_2024) - oficial) < 0.011
                atletas.append({"id": aid, "apelido": linha["atletas.apelido"], "nome": linha["atletas.nome"],
                                "clube": linha["atletas.clube.id.full.name"], "posicao": posicao,
                                "entrou": entrou, "scouts": sc, "oficial": oficial})
        por_rodada[r] = atletas
    return por_rodada, (reproduzidos, conferidos)


# ---------------------------------------------------------------------------------------------------------------
# Pareamento

def normalizar(texto):
    texto = unicodedata.normalize("NFKD", texto or "").encode("ascii", "ignore").decode()
    return re.sub(r"[^a-z0-9]+", " ", texto.lower()).strip()


def similaridade(nome_api, apelido, nome):
    """0–100: quão provável é que o nome da API seja o atleta do Cartola (apelido e nome completo)."""
    a, ap, nc = normalizar(nome_api), normalizar(apelido), normalizar(nome)
    if not a:
        return 0
    if a in (ap, nc):
        return 100
    tokens_api = [t for t in a.split() if t not in PARTICULAS]
    inteiros = [t for t in tokens_api if len(t) > 1]
    iniciais = [t for t in tokens_api if len(t) == 1]
    alvo = set(ap.split()) | set(nc.split())
    nota = 0.0
    if inteiros:
        presentes = sum(1 for t in inteiros if t in alvo)
        nota = 85.0 * presentes / len(inteiros)
        if iniciais and presentes:
            nota += 10 if all(any(x.startswith(i) for x in alvo) for i in iniciais) else -20
    seq = max(difflib.SequenceMatcher(None, a, ap).ratio(), difflib.SequenceMatcher(None, a, nc).ratio())
    return max(nota, 80.0 * seq)


COMPATIVEIS = {"G": {"GOL"}, "D": {"ZAG", "LAT"}, "M": {"MEI", "LAT"}, "F": {"ATA", "MEI"}}


def parear(jogadores_api, atletas_cartola, minimo=55):
    """Pareamento guloso pela maior similaridade (nome + posição) dentro do mesmo clube e rodada."""
    candidatos = []
    for i, j in enumerate(jogadores_api):
        for k, c in enumerate(atletas_cartola):
            nota = similaridade(j["nome"], c["apelido"], c["nome"])
            letra = (j["posicao_api"] or "").upper()
            if letra in COMPATIVEIS:
                nota += 5 if c["posicao"] in COMPATIVEIS[letra] else -10
            if (letra == "G") != (c["posicao"] == "GOL"):
                nota -= 30
            candidatos.append((nota, i, k))
    candidatos.sort(reverse=True)
    usados_api, usados_cartola, pares = set(), set(), []
    for nota, i, k in candidatos:
        if nota < minimo or i in usados_api or k in usados_cartola:
            continue
        usados_api.add(i)
        usados_cartola.add(k)
        pares.append((jogadores_api[i], atletas_cartola[k], nota))
    sobra_api = [j for i, j in enumerate(jogadores_api) if i not in usados_api]
    sobra_cartola = [c for k, c in enumerate(atletas_cartola) if k not in usados_cartola]
    return pares, sobra_api, sobra_cartola


# ---------------------------------------------------------------------------------------------------------------
# Coleta

def coletar(args, pesos):
    fonte = Fonte(args.cache_api, args.dump, args.max_requisicoes, args.reserva, args.intervalo)
    tabela = tabela_da_temporada(fonte, args.temporada)
    cartola, conferencia = carregar_cartola(args.cartola, max(args.rodadas))
    ids_clube_api = {}
    for p in (p for ps in tabela.values() for p in ps):
        for lado in ("home", "away"):
            ids_clube_api[normalizar(p["teams"][lado]["name"])] = str(p["teams"][lado]["id"])

    def clube_api(nome_cartola):
        n = normalizar(nome_cartola)
        return ids_clube_api.get(ALIAS_CLUBES.get(n, n))

    linhas, sobras_api, sobras_cartola, partidas = [], [], [], []
    for r in args.rodadas:
        por_clube = collections.defaultdict(list)
        for c in cartola[r]:
            idc = clube_api(c["clube"])
            if idc is None:
                sys.exit("Clube do Cartola sem correspondência na API: {}".format(c["clube"]))
            por_clube[idc].append(c)
        for p in sorted(tabela.get(r, []), key=lambda x: x["fixture"]["id"]):
            fid = p["fixture"]["id"]
            casa, fora = str(p["teams"]["home"]["id"]), str(p["teams"]["away"]["id"])
            rotulo = "{} {}x{} {}".format(p["teams"]["home"]["name"], p["goals"]["home"], p["goals"]["away"],
                                          p["teams"]["away"]["name"])
            info = {"rodada": r, "fixture": fid, "jogo": rotulo, "data": p["fixture"]["date"][:10], "situacao": ""}
            partidas.append(info)
            if _dig(p, ("fixture", "status", "short")) not in ("FT", "AET", "PEN"):
                info["situacao"] = "não encerrada"
                continue
            if not por_clube.get(casa) and not por_clube.get(fora):
                info["situacao"] = "sem atletas no Cartola (partida fora da rodada)"
                continue
            gols = {casa: p["goals"]["home"], fora: p["goals"]["away"]}
            arq = "fixture_{}_players.json".format(fid)
            jog = fonte.em_cache("fixtures/players", "fixture={}".format(fid), arq)
            if jog is None:
                # Uma partida custa 1 chamada, ou 2 com eventos: só começa se couber inteira.
                jog = fonte.buscar("fixtures/players", arq, fixture=fid) if fonte.restantes() >= 2 else None
                if jog is None:
                    info["situacao"] = "sem cache (orçamento)"
                    continue
            eventos = None
            if precisa_de_eventos(jog, gols):
                arq_ev = "fixture_{}_events.json".format(fid)
                eventos = fonte.em_cache("fixtures/events", "fixture={}".format(fid), arq_ev)
                if eventos is None:
                    eventos = fonte.buscar("fixtures/events", arq_ev, fixture=fid)
                if eventos is None:
                    info["situacao"] = "sem eventos (GC ausente)"
                    continue
            # 1ª passada sem catálogo só para parear; depois converte com a posição do Cartola (o "catálogo").
            convertidos = [j for j in converter_partida(jog, eventos, gols)
                           if j["entrou"] or j["scouts"]]
            info["situacao"] = "comparada"
            info["incompleta"] = estatisticas_incompletas(jog, gols)
            for clube in (casa, fora):
                pares, s_api, s_cartola = parear([j for j in convertidos if j["clube"] == clube],
                                                 por_clube.get(clube, []))
                catalogo = {j["id"]: c["posicao"] for j, c, _ in pares}
                finais = {j["id"]: j for j in converter_partida(jog, eventos, gols, catalogo, args.minutos_minimos_sg)}
                for j, c, nota in pares:
                    j = finais[j["id"]]
                    linhas.append({"rodada": r, "fixture": fid, "jogo": rotulo, "clube": c["clube"],
                                   "posicao": c["posicao"], "cartola": c, "api": j, "nota": nota,
                                   "incompleta": info["incompleta"],
                                   "pts_api": pontos(j["scouts"], pesos), "pts_cartola": pontos(c["scouts"], pesos)})
                for j in s_api:
                    sobras_api.append(dict(j, rodada=r, jogo=rotulo, pts=pontos(j["scouts"], pesos)))
                for c in s_cartola:
                    sobras_cartola.append(dict(c, rodada=r, jogo=rotulo, pts=pontos(c["scouts"], pesos)))
    return {"linhas": linhas, "sobras_api": sobras_api, "sobras_cartola": sobras_cartola, "partidas": partidas,
            "requisicoes": fonte.gastas, "conferencia": conferencia}


# ---------------------------------------------------------------------------------------------------------------
# Métricas

def resumo(diffs):
    n = len(diffs)
    if not n:
        return {"n": 0, "mae": 0, "vies": 0, "rmse": 0}
    return {"n": n, "mae": sum(abs(d) for d in diffs) / n, "vies": sum(diffs) / n,
            "rmse": math.sqrt(sum(d * d for d in diffs) / n)}


def f2(x):
    return "{:+.2f}".format(x).replace(".", ",")


def f2s(x):
    return "{:.2f}".format(x).replace(".", ",")


def pct(a, b):
    return "{:.0f}%".format(100.0 * a / b) if b else "—"


def est(j, *ks):
    return _dig(j["api"]["est"], ks) or 0


def cart(j, *ks):
    return sum(j["cartola"]["scouts"].get(k, 0) for k in ks)


# Mapeamentos alternativos testados: (rótulo, scouts do Cartola somados, expressão na API, filtro de posição).
CANDIDATOS = [
    ("DS", "DS", ("DS",), lambda j: est(j, "tackles", "total"), None, True),
    ("DS", "desarmes + interceptações", ("DS",),
     lambda j: est(j, "tackles", "total") + est(j, "tackles", "interceptions"), None, False),
    ("DS", "desarmes + bloqueios", ("DS",), lambda j: est(j, "tackles", "total") + est(j, "tackles", "blocks"), None,
     False),
    ("DS", "desarmes + interceptações + bloqueios", ("DS",),
     lambda j: est(j, "tackles", "total") + est(j, "tackles", "interceptions") + est(j, "tackles", "blocks"), None,
     False),
    ("DS", "duelos ganhos", ("DS",), lambda j: est(j, "duels", "won"), None, False),
    ("FS", "FS", ("FS",), lambda j: est(j, "fouls", "drawn"), None, True),
    ("FC", "FC", ("FC",), lambda j: est(j, "fouls", "committed"), None, True),
    ("Final.", "chutes no gol (G+FD+FT)", ("G", "FD", "FT"), lambda j: est(j, "shots", "on"), None, True),
    ("Final.", "chutes no gol (G+FD)", ("G", "FD"), lambda j: est(j, "shots", "on"), None, False),
    ("Final.", "chutes totais (G+FD+FT+FF)", ("G", "FD", "FT", "FF"), lambda j: est(j, "shots", "total"), None, True),
    ("FD", "FD + FT = chutes no gol − gols", ("FD", "FT"),
     lambda j: max(est(j, "shots", "on") - est(j, "goals", "total"), 0), None, True),
    ("FF", "FF = chutes − chutes no gol", ("FF",), lambda j: max(est(j, "shots", "total") - est(j, "shots", "on"), 0),
     None, True),
    ("DE", "DE = defesas", ("DE",), lambda j: est(j, "goals", "saves"), "GOL", True),
    ("GS", "GS = gols sofridos", ("GS",), lambda j: est(j, "goals", "conceded"), "GOL", True),
    ("A", "A", ("A",), lambda j: est(j, "goals", "assists"), None, True),
    ("I", "I", ("I",), lambda j: est(j, "offsides"), None, True),
    ("CA", "CA", ("CA",), lambda j: est(j, "cards", "yellow"), None, True),
    ("CA", "CA sem os 2 amarelos do vermelho por 2º amarelo", ("CA",),
     lambda j: est(j, "cards", "yellow") - (2 if est(j, "cards", "red") and est(j, "cards", "yellow") >= 2 else 0),
     None, False),
    ("CV", "CV", ("CV",), lambda j: est(j, "cards", "red"), None, True),
]


def avaliar_candidato(linhas, cartola_ks, expr, posicao):
    sel = [j for j in linhas if posicao is None or j["posicao"] == posicao]
    difs = [expr(j) - cart(j, *cartola_ks) for j in sel]
    n = len(difs)
    if not n:
        return None
    total_api = sum(expr(j) for j in sel)
    total_cartola = sum(cart(j, *cartola_ks) for j in sel)
    return {"n": n, "mae": sum(abs(d) for d in difs) / n, "vies": sum(difs) / n,
            "exato": sum(1 for d in difs if d == 0), "api": total_api, "cartola": total_cartola}


# ---------------------------------------------------------------------------------------------------------------
# Relatório

def tabela_md(cabecalho, linhas):
    out = ["| " + " | ".join(cabecalho) + " |", "|" + "|".join("---" for _ in cabecalho) + "|"]
    out += ["| " + " | ".join(str(c) for c in linha) + " |" for linha in linhas]
    return out


def gerar_relatorio(args, dados, pesos):
    linhas = dados["linhas"]
    partidas = dados["partidas"]
    comparadas = [p for p in partidas if p["situacao"] == "comparada"]
    rodadas_cob = sorted({p["rodada"] for p in comparadas})
    md = [MARCA_INICIO, "",
          "_Gerado por `python3 scripts/validar_pontuacao.py {}`._".format(" ".join(args.argv_relatorio)), ""]

    md += ["## Amostra", ""]
    md += ["- Temporada **{}**, rodadas pedidas: {}.".format(args.temporada, ", ".join(map(str, args.rodadas))),
           "- Partidas comparadas: **{}** (rodadas {}).".format(len(comparadas), ", ".join(map(str, rodadas_cob)) or "—"),
           "- Atleta × rodada pareados: **{}**. Sem par: {} da API e {} do Cartola (lista no fim).".format(
               len(linhas), len(dados["sobras_api"]), len(dados["sobras_cartola"])),
           "- Requisições reais à API nesta execução: {}.".format(dados["requisicoes"]),
           "- Conferência do lado do Cartola: os scouts por rodada (diferença dos acumulados) × pesos do Cartola "
           "2024 reproduzem `pontos_num` em **{} de {}** linhas das rodadas 1–{}.".format(
               dados["conferencia"][0], dados["conferencia"][1], max(args.rodadas)), ""]
    situacoes = collections.Counter(p["situacao"] for p in partidas if p["situacao"] != "comparada")
    if situacoes:
        md += ["Partidas não comparadas: " + "; ".join("{} {}".format(v, k) for k, v in sorted(situacoes.items()))
               + ".", ""]
        sem_cache = sorted({p["rodada"] for p in partidas if p["situacao"].startswith("sem cache")})
        if sem_cache:
            md += ["Rodadas com partidas ainda sem cache: {}.".format(", ".join(map(str, sem_cache))), ""]
        outras = [p for p in partidas if p["situacao"] not in ("comparada", "sem cache (orçamento)")]
        if outras:
            md += tabela_md(["Rodada", "Partida", "Data", "Situação"],
                            [(p["rodada"], p["jogo"], p["data"], p["situacao"]) for p in outras]) + [""]

    md += ["## Erro geral", "",
           "Os dois lados usam os **pesos de docs/REGRAS.md** (2026): a diferença medida é só a da fonte de dados "
           "(API-Football × scouts oficiais do Cartola). Diferença = API − Cartola.", ""]
    def linha_geral(rotulo, sel, pts_api):
        d = [pts_api(j) - j["pts_cartola"] for j in sel]
        r = resumo(d)
        n = max(len(d), 1)
        return (rotulo, r["n"], f2s(r["mae"]), f2(r["vies"]), f2s(r["rmse"]), pct(sum(1 for x in d if abs(x) < 0.011), n),
                pct(sum(1 for x in d if abs(x) <= 1), n), pct(sum(1 for x in d if abs(x) <= 3), n),
                f2s(sum(j["pts_cartola"] for j in sel) / n), f2s(sum(pts_api(j) for j in sel) / n))

    def com_ds_do_cartola(j):
        sc = dict(j["api"]["scouts"])
        sc["DS"] = j["cartola"]["scouts"].get("DS", 0)
        return pontos(sc, pesos)

    completas = [j for j in linhas if not j["incompleta"]]
    md += tabela_md(["Recorte", "Atletas", "Erro médio absoluto", "Viés médio", "RMSE", "Iguais", "Até ±1 pt",
                     "Até ±3 pts", "Média Cartola", "Média API"],
                    [linha_geral("Todas as partidas", linhas, lambda j: j["pts_api"]),
                     linha_geral("Sem partidas incompletas", completas, lambda j: j["pts_api"]),
                     linha_geral("Sem incompletas e com o DS do Cartola (só para medir o peso do DS)", completas,
                                 com_ds_do_cartola)]) + [""]
    incompletas = [p for p in partidas if p.get("incompleta")]
    md += ["**Partidas incompletas** (gols sofridos pelo goleiro na API ≠ placar do adversário): {} de {}.".format(
        len(incompletas), len(comparadas)) + (" " + "; ".join("r{} {} ({})".format(
            p["rodada"], p["jogo"], ", ".join(p["incompleta"])) for p in incompletas) + "." if incompletas else ""), ""]

    md += ["## Erro por posição", ""]
    lin = []
    for pos in ORDEM_POSICOES:
        sel = [j for j in linhas if j["posicao"] == pos]
        r = resumo([j["pts_api"] - j["pts_cartola"] for j in sel])
        if r["n"]:
            pior = max(sel, key=lambda j: abs(j["pts_api"] - j["pts_cartola"]))
            lin.append((pos, r["n"], f2s(r["mae"]), f2(r["vies"]),
                        f2s(sum(j["pts_cartola"] for j in sel) / r["n"]), f2s(sum(j["pts_api"] for j in sel) / r["n"]),
                        "{} ({}, r{})".format(f2(pior["pts_api"] - pior["pts_cartola"]), pior["cartola"]["apelido"],
                                              pior["rodada"])))
    md += tabela_md(["Posição", "Atletas", "Erro médio abs.", "Viés", "Média Cartola", "Média API", "Maior desvio"],
                    lin) + [""]

    md += ["## Erro por scout", "",
           "Contagem somada na amostra, diferença média por atleta (API − Cartola), % de atletas com a contagem "
           "igual e quanto o scout contribui para o viés de pontos (peso × diferença média). A soma da coluna "
           "\"Viés em pts\" é o viés médio geral.", ""]
    lin = []
    for k in SCOUTS:
        api = sum(j["api"]["scouts"].get(k, 0) for j in linhas)
        car = sum(j["cartola"]["scouts"].get(k, 0) for j in linhas)
        if not api and not car:
            continue
        difs = [j["api"]["scouts"].get(k, 0) - j["cartola"]["scouts"].get(k, 0) for j in linhas]
        n = len(difs)
        lin.append((k, api, car, f2(sum(difs) / n), f2s(sum(abs(d) for d in difs) / n),
                    pct(sum(1 for d in difs if d == 0), n), f2(pesos[k] * sum(difs) / n),
                    f2s(abs(pesos[k]) * sum(abs(d) for d in difs) / n)))
    lin.sort(key=lambda x: -float(x[7].replace(",", ".")))
    md += tabela_md(["Scout", "API", "Cartola", "Dif. média", "Dif. abs. média", "Contagem igual",
                     "Viés em pts", "Erro abs. em pts"], lin) + [""]

    md += ["### Erro por scout e posição (viés em pts por atleta)", ""]
    lin = []
    for pos in ORDEM_POSICOES:
        sel = [j for j in linhas if j["posicao"] == pos]
        if not sel:
            continue
        lin.append([pos] + [f2(pesos[k] * sum(j["api"]["scouts"].get(k, 0) - j["cartola"]["scouts"].get(k, 0)
                                               for j in sel) / len(sel)) for k in
                            ("DS", "FS", "FC", "FD", "FF", "FT", "SG", "DE", "GS", "CA", "A", "G")])
    md += tabela_md(["Posição", "DS", "FS", "FC", "FD", "FF", "FT", "SG", "DE", "GS", "CA", "A", "G"], lin) + [""]

    md += ["## Mapeamentos alternativos", "",
           "Cada linha compara uma expressão das estatísticas da API com a soma dos scouts do Cartola indicada. "
           "✓ = mapeamento atual (docs/API-FOOTBALL.md).", ""]
    lin = []
    for grupo, rotulo, ks, expr, pos, atual in CANDIDATOS:
        r = avaliar_candidato(linhas, ks, expr, pos)
        if r:
            lin.append((grupo, rotulo + (" ✓" if atual else ""), "+".join(ks), pos or "todas", r["api"], r["cartola"],
                        f2(r["vies"]), f2s(r["mae"]), pct(r["exato"], r["n"])))
    md += tabela_md(["Scout", "Expressão na API", "Cartola", "Posições", "Total API", "Total Cartola", "Dif. média",
                     "Dif. abs. média", "Igual"], lin) + [""]

    # SG: divergências com os minutos.
    sg = [j for j in linhas if j["api"]["scouts"].get("SG", 0) != j["cartola"]["scouts"].get("SG", 0)]
    objetivos = ("G", "A", "CA", "CV", "GS", "GC", "PP", "PS", "PC", "DP")
    div = [j for j in linhas if any(j["api"]["scouts"].get(k, 0) != j["cartola"]["scouts"].get(k, 0)
                                    for k in objetivos)]
    md += ["## Scouts objetivos divergentes", "",
           "Atletas com diferença em {} (scouts que não dependem de interpretação).".format(", ".join(objetivos)), ""]
    md += (tabela_md(["Rodada", "Partida", "Atleta", "Posição", "Minutos (API)", "Incompleta", "API", "Cartola"],
                     [(j["rodada"], j["jogo"], j["cartola"]["apelido"], j["posicao"], j["api"]["minutos"],
                       "sim" if j["incompleta"] else "", _fmt_scouts(j["api"]["scouts"], objetivos),
                       _fmt_scouts(j["cartola"]["scouts"], objetivos)) for j in div]) if div else ["Nenhum."]) + [""]

    md += ["## SG divergente", "",
           "SG na API é calculado pelo placar, posição do Cartola (GOL/LAT/ZAG) e minutos ≥ {}.".format(
               args.minutos_minimos_sg), ""]
    if sg:
        md += tabela_md(["Rodada", "Partida", "Atleta", "Posição", "Minutos (API)", "SG API", "SG Cartola"],
                        [(j["rodada"], j["jogo"], j["cartola"]["apelido"], j["posicao"], j["api"]["minutos"],
                          j["api"]["scouts"].get("SG", 0), j["cartola"]["scouts"].get("SG", 0)) for j in sg]) + [""]
    else:
        md += ["Nenhuma.", ""]

    md += ["## Maiores desvios", ""]
    top = sorted(linhas, key=lambda j: -abs(j["pts_api"] - j["pts_cartola"]))[:15]

    def dif_scouts(j):
        ks = sorted(set(j["api"]["scouts"]) | set(j["cartola"]["scouts"]), key=SCOUTS.index)
        return " ".join("{}{:+d}".format(k, j["api"]["scouts"].get(k, 0) - j["cartola"]["scouts"].get(k, 0))
                        for k in ks if j["api"]["scouts"].get(k, 0) != j["cartola"]["scouts"].get(k, 0))

    md += tabela_md(["Rodada", "Atleta", "Posição", "Partida", "Cartola", "API", "Dif.", "Scouts (API − Cartola)"],
                    [(j["rodada"], j["cartola"]["apelido"], j["posicao"], j["jogo"], f2s(j["pts_cartola"]),
                      f2s(j["pts_api"]), f2(j["pts_api"] - j["pts_cartola"]), dif_scouts(j)) for j in top]) + [""]

    md += ["## Sem par", "",
           "Jogadores que entraram em campo (ou levaram cartão no banco) numa partida comparada e não foram "
           "pareados pelo nome + clube + posição.", ""]
    lin = [("API", s["rodada"], s["jogo"], s["nome"], s.get("posicao_api") or "", s.get("minutos") or "",
            f2s(s["pts"])) for s in dados["sobras_api"]]
    lin += [("Cartola", s["rodada"], s["jogo"], "{} ({})".format(s["apelido"], s["nome"]), s["posicao"],
             "entrou" if s["entrou"] else "banco", f2s(s["pts"])) for s in dados["sobras_cartola"]]
    md += (tabela_md(["Fonte", "Rodada", "Partida", "Nome", "Posição", "Minutos", "Pontos"], lin) if lin
           else ["Nenhum."]) + [""]
    md += [MARCA_FIM]
    return "\n".join(md)


def _fmt_scouts(sc, chaves=SCOUTS):
    return " ".join("{}{}".format(k, sc[k]) for k in SCOUTS if k in chaves and sc.get(k)) or "—"


def gravar_relatorio(caminho, gerado):
    if os.path.exists(caminho):
        with open(caminho, encoding="utf-8") as f:
            atual = f.read()
        if MARCA_INICIO in atual and MARCA_FIM in atual:
            antes = atual.split(MARCA_INICIO)[0]
            depois = atual.split(MARCA_FIM, 1)[1]
            novo = antes + gerado + depois
        else:
            novo = atual.rstrip("\n") + "\n\n" + gerado + "\n"
    else:
        novo = "# Validação da pontuação: API-Football × Cartola\n\n" + gerado + "\n"
    with open(caminho, "w", encoding="utf-8") as f:
        f.write(novo)


def gravar_csv(caminho, dados):
    os.makedirs(os.path.dirname(caminho), exist_ok=True)
    fmt = _fmt_scouts
    with open(caminho, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["rodada", "fixture", "partida", "clube", "posicao", "atleta_cartola", "id_cartola", "jogador_api",
                    "id_api", "nota_pareamento", "minutos_api", "pontos_cartola", "pontos_api", "diferenca",
                    "pontos_oficiais_2024", "incompleta", "scouts_cartola", "scouts_api"])
        for j in dados["linhas"]:
            w.writerow([j["rodada"], j["fixture"], j["jogo"], j["clube"], j["posicao"], j["cartola"]["apelido"],
                        j["cartola"]["id"], j["api"]["nome"], j["api"]["id"], round(j["nota"]), j["api"]["minutos"],
                        j["pts_cartola"], j["pts_api"], round(j["pts_api"] - j["pts_cartola"], 2),
                        j["cartola"]["oficial"], int(bool(j["incompleta"])), fmt(j["cartola"]["scouts"]), fmt(j["api"]["scouts"])])


def _sem_caminhos(argv):
    """Argumentos para citar no relatório, sem as pastas locais."""
    saida, pular = [], False
    for a in argv:
        if pular:
            pular = False
        elif a in ("--dados", "--relatorio"):
            pular = True
        elif not a.startswith(("--dados=", "--relatorio=")):
            saida.append(a)
    return saida


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--temporada", type=int, default=2024)
    ap.add_argument("--rodadas", type=int, nargs="+", default=list(range(1, 39)),
                    help="rodadas a comparar, na ordem de prioridade das buscas (padrão: 1 a 38)")
    ap.add_argument("--max-requisicoes", type=int, default=0,
                    help="máximo de requisições reais à API nesta execução (padrão 0: só cache, sem rede)")
    ap.add_argument("--reserva", type=int, default=30,
                    help="para se a cota restante do dia (header da API) cair a este valor (padrão 30)")
    ap.add_argument("--intervalo", type=float, default=7.0, help="segundos entre chamadas reais (padrão 7)")
    ap.add_argument("--minutos-minimos-sg", type=int, default=1, help="minutos mínimos para SG (padrão 1)")
    ap.add_argument("--dados", default=os.path.join(RAIZ, "data"), help="pasta data/ (padrão: a da raiz do repo)")
    ap.add_argument("--baixar-cartola", action="store_true", help="baixa os CSVs do caRtola que faltam")
    ap.add_argument("--relatorio", default=os.path.join(RAIZ, "docs", "VALIDACAO-PONTUACAO.md"))
    args = ap.parse_args(argv)
    args.argv_relatorio = _sem_caminhos(argv if argv is not None else sys.argv[1:])
    args.cache_api = os.path.join(args.dados, "api-football", str(args.temporada))
    args.dump = os.path.join(args.cache_api, "cache_api_resposta.sql")
    args.cartola = os.path.join(args.dados, "cartola", str(args.temporada), "caRtola-raw")
    if args.baixar_cartola:
        baixar_cartola(args.cartola, args.temporada)

    pesos = ler_pesos(os.path.join(RAIZ, "docs", "REGRAS.md"))
    dados = coletar(args, pesos)
    gravar_relatorio(args.relatorio, gerar_relatorio(args, dados, pesos))
    detalhe = os.path.join(args.dados, "validacao-pontuacao", str(args.temporada), "detalhe.csv")
    gravar_csv(detalhe, dados)
    g = resumo([j["pts_api"] - j["pts_cartola"] for j in dados["linhas"]])
    print("{} atletas × rodada | erro médio {:.2f} | viés {:+.2f} | requisições {} | relatório {} | detalhe {}".format(
        g["n"], g["mae"], g["vies"], dados["requisicoes"], os.path.relpath(args.relatorio, RAIZ), detalhe))


if __name__ == "__main__":
    main()
