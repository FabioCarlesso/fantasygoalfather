#!/usr/bin/env python3
"""
Spike da API-Football (#6): valida a cobertura da Série A e salva respostas reais como fixtures de teste.

Pré-requisito: API_FOOTBALL_KEY no ambiente ou no arquivo .env da raiz do repositório.
    A chave fica em dashboard.api-football.com → Profile → My Access ("API-Key").

Uso:
    python3 scripts/spike_api_football.py                 # temporada 2024, 3 partidas da rodada 1
    python3 scripts/spike_api_football.py --temporada 2024 --partidas 5

Gasta poucas requisições (~3 + 2 por partida) do limite diário (100 no plano grátis). Tudo fica em cache em
disco: rodar de novo não consome cota (use --sem-cache para forçar). Para sozinho se a cota restante cair à reserva.
Saída: data/api-football/<temporada>/ (fora do git) e um resumo com o mapeamento de scouts por partida.
"""
import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = "https://v3.football.api-sports.io"
LIGA_SERIE_A = 71
RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def carregar_chave():
    chave = os.environ.get("API_FOOTBALL_KEY")
    env = os.path.join(RAIZ, ".env")
    if not chave and os.path.exists(env):
        for linha in open(env, encoding="utf-8"):
            if linha.strip().startswith("API_FOOTBALL_KEY="):
                chave = linha.split("=", 1)[1].strip().strip('"').strip("'")
    if not chave:
        sys.exit("API_FOOTBALL_KEY não encontrada. Copie .env.example para .env e preencha a chave "
                 "(dashboard.api-football.com → Profile → My Access).")
    return chave


class Cliente:
    """Cliente com cache em disco: uma resposta já salva nunca é pedida de novo (economiza a cota diária).

    Respostas com erro não são cacheadas. Antes de cada chamada real, confere a cota restante
    (header x-ratelimit-requests-remaining) e para se ficar abaixo da reserva.
    """

    def __init__(self, chave, saida, usar_cache=True, reserva=10, intervalo=7.0):
        self.chave = chave
        self.saida = saida
        self.usar_cache = usar_cache
        self.reserva = reserva
        self.requisicoes = 0
        self.do_cache = 0
        self.restantes = None
        self.restantes_minuto = None
        self.ultima = 0.0
        self.intervalo = intervalo  # plano grátis: ~10 req/min; 7 s entre chamadas evita o 429

    def get(self, caminho, nome_arquivo, cache=True, **params):
        arquivo = os.path.join(self.saida, nome_arquivo)
        if cache and self.usar_cache and os.path.exists(arquivo):
            self.do_cache += 1
            with open(arquivo, encoding="utf-8") as f:
                return json.load(f)
        if self.restantes is not None and self.restantes <= self.reserva:
            sys.exit("Parando: restam {} requisições hoje (reserva de {}).".format(self.restantes, self.reserva))
        # Limite por minuto do plano (header X-RateLimit-Remaining): espera a janela virar em vez de levar 429.
        if self.restantes_minuto is not None and self.restantes_minuto <= 1:
            espera = max(0.0, 61 - (time.time() - self.ultima))
            print("  … limite por minuto atingido, aguardando {:.0f}s".format(espera))
            time.sleep(espera)
        falta = self.intervalo - (time.time() - self.ultima)
        if self.ultima and falta > 0:
            time.sleep(falta)
        url = "{}/{}?{}".format(BASE, caminho, urllib.parse.urlencode(params))
        req = urllib.request.Request(url, headers={"x-apisports-key": self.chave})
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                dados = json.load(resp)
                restantes = resp.headers.get("x-ratelimit-requests-remaining")
                if restantes is not None and restantes.isdigit():
                    self.restantes = int(restantes)
                por_minuto = resp.headers.get("X-RateLimit-Remaining")
                if por_minuto is not None and por_minuto.isdigit():
                    self.restantes_minuto = int(por_minuto)
                self.ultima = time.time()
        except urllib.error.HTTPError as e:
            if e.code == 429:
                sys.exit("HTTP 429 (limite por minuto) em {}. Aguarde 1 min e rode de novo: o cache preserva o que já veio.".format(caminho))
            sys.exit("HTTP {} em {}: {}".format(e.code, caminho, e.read()[:300]))
        self.requisicoes += 1
        self.ultima = time.time()
        if dados.get("errors"):
            print("  ⚠️  {} → errors: {} (não cacheado)".format(caminho, dados["errors"]))
            return dados
        os.makedirs(self.saida, exist_ok=True)
        with open(arquivo, "w", encoding="utf-8") as f:
            json.dump(dados, f, ensure_ascii=False, indent=1)
        return dados


POSICAO_DA_LETRA = {"G": "GOL", "D": "ZAG", "M": "MEI", "F": "ATA"}  # igual a ApiFootballProvider.posicao


def para_scouts(est, gols_sofridos_time, posicao, posicao_catalogo=None, minutos_minimos_sg=1):
    """Converte as estatísticas de um jogador (fixtures/players) nos scouts do Cartola. Ver docs/API-FOOTBALL.md.

    `posicao` é a letra da API (G/D/M/F). `posicao_catalogo` (GOL/LAT/ZAG/MEI/ATA), quando conhecida, decide o SG
    e o goleiro, como no ConversorScouts do backend. GC não sai daqui: vem de fixtures/events.
    """
    g = lambda *ks: _dig(est, ks) or 0
    gols = g("goals", "total")
    chutes, no_gol = g("shots", "total"), g("shots", "on")
    sc = {
        "G": gols, "A": g("goals", "assists"),
        "FD": max(no_gol - gols, 0), "FF": max(chutes - no_gol, 0),
        "DS": g("tackles", "total"), "FS": g("fouls", "drawn"), "FC": g("fouls", "committed"),
        "CA": g("cards", "yellow"), "CV": g("cards", "red"), "I": g("offsides"),
        "PS": g("penalty", "won"), "PC": g("penalty", "commited"), "PP": g("penalty", "missed"),
    }
    pos = posicao_catalogo or POSICAO_DA_LETRA.get((posicao or "").upper())
    if pos == "GOL" or posicao == "G":
        sc.update({"DE": g("goals", "saves"), "GS": g("goals", "conceded"), "DP": g("penalty", "saved")})
    minutos = g("games", "minutes")
    if pos in ("GOL", "LAT", "ZAG") and minutos >= max(1, minutos_minimos_sg) and gols_sofridos_time == 0:
        sc["SG"] = 1
    return {k: v for k, v in sc.items() if v}


def _dig(d, ks):
    for k in ks:
        if not isinstance(d, dict):
            return None
        d = d.get(k)
    return d


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--temporada", type=int, default=2024)
    ap.add_argument("--partidas", type=int, default=3)
    ap.add_argument("--sem-cache", action="store_true", help="ignora o cache em disco e consulta a API de novo")
    ap.add_argument("--reserva", type=int, default=10, help="para se a cota restante do dia cair a este valor (padrão 10)")
    ap.add_argument("--intervalo", type=float, default=7.0, help="segundos entre chamadas reais (limite por minuto; padrão 7)")
    args = ap.parse_args()

    saida = os.path.join(RAIZ, "data", "api-football", str(args.temporada))
    api = Cliente(carregar_chave(), saida, usar_cache=not args.sem_cache, reserva=args.reserva, intervalo=args.intervalo)

    status = api.get("status", "status.json", cache=False)["response"]
    if isinstance(status, dict):
        print("Conta: plano {} | requisições hoje {}/{}".format(
            _dig(status, ("subscription", "plan")), _dig(status, ("requests", "current")),
            _dig(status, ("requests", "limit_day"))))

    liga = api.get("leagues", "liga_71.json", id=LIGA_SERIE_A)["response"]
    temporadas = {s["year"]: s.get("coverage", {}) for s in (liga[0]["seasons"] if liga else [])}
    cob = temporadas.get(args.temporada)
    print("Série A {}: {}".format(args.temporada, "cobertura " + json.dumps(_dig(cob, ("fixtures",)) or {}) +
                                  " players=" + str(cob.get("players")) if cob else "temporada não listada"))

    jogos = api.get("fixtures", "fixtures_rodada1.json", league=LIGA_SERIE_A, season=args.temporada,
                    round="Regular Season - 1")
    if jogos.get("errors"):
        sys.exit("Sem acesso a esta temporada no plano atual: {}".format(jogos["errors"]))
    partidas = [p for p in jogos["response"] if _dig(p, ("fixture", "status", "short")) == "FT"][:args.partidas]
    print("Rodada 1: {} partidas, analisando {}".format(len(jogos["response"]), len(partidas)))

    for p in partidas:
        fid = p["fixture"]["id"]
        casa, fora = p["teams"]["home"], p["teams"]["away"]
        gols = {casa["id"]: p["goals"]["away"], fora["id"]: p["goals"]["home"]}  # gols sofridos por time
        print("\n#{} {} {} x {} {}".format(fid, casa["name"], p["goals"]["home"], p["goals"]["away"], fora["name"]))
        jog = api.get("fixtures/players", "fixture_{}_players.json".format(fid), fixture=fid)["response"]
        ev = api.get("fixtures/events", "fixture_{}_events.json".format(fid), fixture=fid)["response"]
        gc = [e for e in ev if e.get("type") == "Goal" and e.get("detail") == "Own Goal"]
        for time_ in jog:
            for j in time_["players"]:
                est = j["statistics"][0]
                if not _dig(est, ("games", "minutes")):
                    continue
                sc = para_scouts(est, gols[time_["team"]["id"]], _dig(est, ("games", "position")))
                print("  {:<24} {:>2}' {}".format(j["player"]["name"][:24], est["games"]["minutes"],
                                                 " ".join("{}{}".format(k, v) for k, v in sc.items())))
        if gc:
            print("  gols contra (GC):", [e["player"]["name"] for e in gc])

    print("\nRequisições à API: {} | do cache: {} | restantes hoje: {}. Respostas em {}".format(
        api.requisicoes, api.do_cache, api.restantes if api.restantes is not None else "?", os.path.relpath(saida, RAIZ)))


if __name__ == "__main__":
    main()
