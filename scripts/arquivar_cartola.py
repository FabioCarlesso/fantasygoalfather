#!/usr/bin/env python3
"""
Arquiva a API pública do Cartola FC (api.cartola.globo.com) antes do desligamento.

Salva o JSON bruto de cada endpoint (para não perder nada) e gera CSVs prontos
para análise/importação no fantasy próprio.

Uso:
    python3 scripts/arquivar_cartola.py                       # temporada atual completa
    python3 scripts/arquivar_cartola.py --times 50062955 123  # + histórico dos times dos amigos
    python3 scripts/arquivar_cartola.py --buscar-time "Nome do Time"   # descobre o time_id
    python3 scripts/arquivar_cartola.py --imagens             # + escudos e fotos

É retomável: arquivos já baixados são pulados (use --forcar para baixar de novo).
Somente biblioteca padrão; requer Python 3.8+.
"""
import argparse
import csv
import hashlib
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone

API = "https://api.cartola.globo.com"
USER_AGENT = "Mozilla/5.0 (arquivo-pessoal-cartola)"

# Endpoints globais (sem parâmetro de rodada)
ENDPOINTS_GLOBAIS = [
    "mercado/status",
    "atletas/mercado",
    "clubes",
    "posicoes",
    "esquemas",
    "rodadas",
    "partidas",
    "pos-rodada/destaques",
    "patrocinadores",
    "rankings",
    "videos",
]

# Endpoints por rodada
ENDPOINTS_POR_RODADA = [
    "atletas/pontuados/{r}",
    "partidas/{r}",
]

ORDEM_SCOUTS = ["G", "A", "FT", "FD", "FF", "FS", "PS", "DS", "SG", "DE", "DP",
                "GS", "CA", "CV", "GC", "PP", "PC", "FC", "I", "V"]


class Arquivador:
    def __init__(self, saida, delay, forcar, tentativas=4):
        self.saida = saida
        self.delay = delay
        self.forcar = forcar
        self.tentativas = tentativas
        self.manifesto = {}
        self.erros = []
        caminho_manifesto = os.path.join(saida, "manifesto.json")
        if os.path.exists(caminho_manifesto):
            with open(caminho_manifesto, encoding="utf-8") as f:
                self.manifesto = json.load(f).get("arquivos", {})

    # ---------------------------------------------------------------- HTTP
    def _get(self, url):
        """Retorna (status, bytes). Faz retry com backoff em erro de rede/5xx/429."""
        ultimo_erro = None
        for tentativa in range(1, self.tentativas + 1):
            req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT,
                                                       "Accept": "application/json"})
            try:
                with urllib.request.urlopen(req, timeout=30) as resp:
                    return resp.status, resp.read()
            except urllib.error.HTTPError as e:
                corpo = e.read() if hasattr(e, "read") else b""
                if e.code in (429, 500, 502, 503, 504) and tentativa < self.tentativas:
                    ultimo_erro = e
                else:
                    return e.code, corpo
            except (urllib.error.URLError, TimeoutError, ConnectionError) as e:
                ultimo_erro = e
            espera = self.delay * (2 ** tentativa)
            print("    retry {}/{} em {:.1f}s ({})".format(tentativa, self.tentativas, espera, ultimo_erro))
            time.sleep(espera)
        return None, str(ultimo_erro).encode()

    # ------------------------------------------------------------- arquivos
    def _registrar(self, relativo, url, status, conteudo):
        self.manifesto[relativo] = {
            "url": url,
            "status": status,
            "bytes": len(conteudo),
            "sha256": hashlib.sha256(conteudo).hexdigest(),
            "baixado_em": datetime.now(timezone.utc).isoformat(),
        }

    def baixar_json(self, endpoint, relativo=None):
        """Baixa um endpoint da API e salva em <saida>/api/<endpoint>.json. Retorna o JSON (ou None)."""
        relativo = relativo or os.path.join("api", endpoint.replace("?", "_").replace("=", "-") + ".json")
        destino = os.path.join(self.saida, relativo)
        if not self.forcar and os.path.exists(destino):
            with open(destino, encoding="utf-8") as f:
                return json.load(f)
        url = "{}/{}".format(API, endpoint)
        status, conteudo = self._get(url)
        time.sleep(self.delay)
        if status == 204 or (status == 200 and not conteudo.strip()):
            print("  [vazio] {}".format(endpoint))
            self._registrar(relativo, url, status, b"")
            return None
        if status != 200:
            print("  [ERRO {}] {}".format(status, endpoint))
            self.erros.append({"endpoint": endpoint, "status": status,
                               "resposta": conteudo[:300].decode("utf-8", "replace")})
            return None
        try:
            dados = json.loads(conteudo)
        except ValueError:
            self.erros.append({"endpoint": endpoint, "status": status, "resposta": "JSON inválido"})
            return None
        os.makedirs(os.path.dirname(destino), exist_ok=True)
        with open(destino, "w", encoding="utf-8") as f:
            json.dump(dados, f, ensure_ascii=False, indent=1)
        self._registrar(relativo, url, status, conteudo)
        print("  [ok] {}".format(endpoint))
        return dados

    def baixar_binario(self, url, relativo):
        destino = os.path.join(self.saida, relativo)
        if not url or (not self.forcar and os.path.exists(destino)):
            return
        status, conteudo = self._get(url)
        time.sleep(self.delay / 2)
        if status != 200 or not conteudo:
            self.erros.append({"endpoint": url, "status": status})
            return
        os.makedirs(os.path.dirname(destino), exist_ok=True)
        with open(destino, "wb") as f:
            f.write(conteudo)
        self._registrar(relativo, url, status, conteudo)

    def salvar_manifesto(self, extra):
        dados = dict(extra)
        dados["gerado_em"] = datetime.now(timezone.utc).isoformat()
        dados["erros"] = self.erros
        dados["arquivos"] = self.manifesto
        with open(os.path.join(self.saida, "manifesto.json"), "w", encoding="utf-8") as f:
            json.dump(dados, f, ensure_ascii=False, indent=1)


# ------------------------------------------------------------------ CSVs
def escrever_csv(caminho, cabecalho, linhas):
    os.makedirs(os.path.dirname(caminho), exist_ok=True)
    with open(caminho, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(cabecalho)
        w.writerows(linhas)
    print("  [csv] {} ({} linhas)".format(os.path.relpath(caminho), len(linhas)))


def gerar_csvs(saida, pontuados_por_rodada, partidas_por_rodada, mercado, clubes, times_hist):
    pasta = os.path.join(saida, "csv")

    # Todos os scouts que aparecem nos dados, na ordem do Cartola + eventuais novos
    vistos = set()
    for dados in pontuados_por_rodada.values():
        for a in (dados or {}).get("atletas", {}).values():
            vistos.update((a.get("scout") or {}).keys())
    scouts = [s for s in ORDEM_SCOUTS if s in vistos] + sorted(vistos - set(ORDEM_SCOUTS))

    linhas = []
    for rodada in sorted(pontuados_por_rodada):
        for atleta_id, a in ((pontuados_por_rodada[rodada] or {}).get("atletas") or {}).items():
            sc = a.get("scout") or {}
            linhas.append([rodada, atleta_id, a.get("apelido"), a.get("clube_id"), a.get("posicao_id"),
                           a.get("pontuacao"), a.get("entrou_em_campo")] + [sc.get(s, 0) for s in scouts])
    escrever_csv(os.path.join(pasta, "scouts_por_rodada.csv"),
                 ["rodada", "atleta_id", "apelido", "clube_id", "posicao_id", "pontuacao",
                  "entrou_em_campo"] + scouts, linhas)

    linhas = []
    for rodada in sorted(partidas_por_rodada):
        for p in (partidas_por_rodada[rodada] or {}).get("partidas", []):
            linhas.append([rodada, p.get("partida_id"), p.get("partida_data"), p.get("local"),
                           p.get("clube_casa_id"), p.get("placar_oficial_mandante"),
                           p.get("placar_oficial_visitante"), p.get("clube_visitante_id"), p.get("valida")])
    escrever_csv(os.path.join(pasta, "partidas.csv"),
                 ["rodada", "partida_id", "data", "local", "clube_casa_id", "gols_casa",
                  "gols_visitante", "clube_visitante_id", "valida"], linhas)

    if clubes:
        linhas = [[c.get("id"), c.get("nome"), c.get("abreviacao"), c.get("nome_fantasia"),
                   (c.get("escudos") or {}).get("60x60")] for c in clubes.values()]
        escrever_csv(os.path.join(pasta, "clubes.csv"),
                     ["clube_id", "nome", "abreviacao", "nome_fantasia", "escudo_60x60"], linhas)

    if mercado:
        sc_mercado = sorted({k for a in mercado.get("atletas", []) for k in (a.get("scout") or {})},
                            key=lambda s: (ORDEM_SCOUTS.index(s) if s in ORDEM_SCOUTS else 99, s))
        linhas = []
        for a in mercado.get("atletas", []):
            sc = a.get("scout") or {}
            linhas.append([a.get("atleta_id"), a.get("apelido"), a.get("nome"), a.get("clube_id"),
                           a.get("posicao_id"), a.get("status_id"), a.get("preco_num"), a.get("media_num"),
                           a.get("variacao_num"), a.get("pontos_num"), a.get("jogos_num")]
                          + [sc.get(s, 0) for s in sc_mercado])
        escrever_csv(os.path.join(pasta, "atletas_fim_temporada.csv"),
                     ["atleta_id", "apelido", "nome", "clube_id", "posicao_id", "status_id", "preco",
                      "media", "variacao", "pontos_ultima_rodada", "jogos"]
                     + ["total_" + s for s in sc_mercado], linhas)

    if times_hist:
        linhas_times, linhas_escalacoes = [], []
        for time_id, rodadas in sorted(times_hist.items()):
            for rodada, d in sorted(rodadas.items()):
                if not d:
                    continue
                t = d.get("time") or {}
                linhas_times.append([time_id, t.get("nome"), t.get("nome_cartola"), rodada, d.get("pontos"),
                                     d.get("pontos_campeonato"), d.get("patrimonio"), d.get("valor_time"),
                                     d.get("variacao_patrimonio"), d.get("esquema_id"), d.get("capitao_id")])
                for a in d.get("atletas") or []:
                    linhas_escalacoes.append([time_id, rodada, a.get("atleta_id"), a.get("apelido"),
                                              a.get("posicao_id"), a.get("clube_id"), a.get("preco_num"),
                                              a.get("pontos_num"), a.get("atleta_id") == d.get("capitao_id")])
        escrever_csv(os.path.join(pasta, "times_por_rodada.csv"),
                     ["time_id", "nome_time", "cartoleiro", "rodada", "pontos", "pontos_campeonato",
                      "patrimonio", "valor_time", "variacao_patrimonio", "esquema_id", "capitao_id"],
                     linhas_times)
        escrever_csv(os.path.join(pasta, "escalacoes.csv"),
                     ["time_id", "rodada", "atleta_id", "apelido", "posicao_id", "clube_id", "preco",
                      "pontos", "capitao"], linhas_escalacoes)


# ------------------------------------------------------------------ main
def buscar_times(arq, termos):
    for termo in termos:
        q = urllib.parse.quote(termo)
        dados = arq.baixar_json("times?q=" + q, os.path.join("api", "busca_times", q + ".json")) or []
        print('\nResultados para "{}":'.format(termo))
        for t in dados:
            print("  time_id={:<12} {}  (cartoleiro: {})".format(t.get("time_id"), t.get("nome"), t.get("nome_cartola")))


def main():
    p = argparse.ArgumentParser(description="Arquiva a API pública do Cartola FC.")
    p.add_argument("--saida", default=None, help="pasta de saída (padrão: data/cartola/<temporada>)")
    p.add_argument("--rodadas", default=None, help="ex.: 1-38 ou 5,6,7 (padrão: 1 até a rodada atual)")
    p.add_argument("--times", nargs="*", default=[], help="time_id dos times a arquivar (histórico por rodada)")
    p.add_argument("--buscar-time", nargs="*", default=[], help="busca times por nome e mostra o time_id")
    p.add_argument("--imagens", action="store_true", help="baixa escudos dos clubes, fotos de atletas e escudos dos times")
    p.add_argument("--delay", type=float, default=0.5, help="pausa entre requisições em segundos (padrão 0.5)")
    p.add_argument("--forcar", action="store_true", help="baixa de novo mesmo se o arquivo já existir")
    args = p.parse_args()

    # Descobre a temporada antes de definir a pasta
    tmp = Arquivador(os.path.join("data", "cartola", "_tmp"), args.delay, True)
    status_code, corpo = tmp._get(API + "/mercado/status")
    if status_code != 200:
        print("A API não respondeu (status {}). Ela pode ter sido desligada.".format(status_code))
        sys.exit(1)
    status = json.loads(corpo)
    temporada = status.get("temporada")
    rodada_atual = status.get("rodada_atual") or 38
    saida = args.saida or os.path.join("data", "cartola", str(temporada))
    os.makedirs(saida, exist_ok=True)
    print("Temporada {} | rodada atual {} | game_over={} | saída: {}".format(
        temporada, rodada_atual, status.get("game_over"), saida))

    arq = Arquivador(saida, args.delay, args.forcar)

    if args.buscar_time:
        buscar_times(arq, args.buscar_time)
        arq.salvar_manifesto({"temporada": temporada})
        return

    if args.rodadas:
        rodadas = []
        for parte in args.rodadas.split(","):
            if "-" in parte:
                a, b = parte.split("-")
                rodadas.extend(range(int(a), int(b) + 1))
            else:
                rodadas.append(int(parte))
    else:
        rodadas = list(range(1, rodada_atual + 1))

    print("\n== Endpoints globais")
    globais = {e: arq.baixar_json(e) for e in ENDPOINTS_GLOBAIS}

    print("\n== Endpoints por rodada ({} rodadas)".format(len(rodadas)))
    pontuados, partidas = {}, {}
    for r in rodadas:
        pontuados[r] = arq.baixar_json(ENDPOINTS_POR_RODADA[0].format(r=r))
        partidas[r] = arq.baixar_json(ENDPOINTS_POR_RODADA[1].format(r=r))

    times_hist = {}
    if args.times:
        print("\n== Times ({})".format(len(args.times)))
        for time_id in args.times:
            times_hist[time_id] = {}
            arq.baixar_json("time/id/{}".format(time_id))
            for r in rodadas:
                times_hist[time_id][r] = arq.baixar_json("time/id/{}/{}".format(time_id, r))

    if args.imagens:
        print("\n== Imagens")
        for c in (globais.get("clubes") or {}).values():
            for tam, url in (c.get("escudos") or {}).items():
                arq.baixar_binario(url, os.path.join("imagens", "clubes", "{}_{}.png".format(c.get("id"), tam)))
        for a in (globais.get("atletas/mercado") or {}).get("atletas", []):
            if a.get("foto"):
                url = a["foto"].replace("FORMATO", "220x220")
                arq.baixar_binario(url, os.path.join("imagens", "atletas", "{}.png".format(a["atleta_id"])))
        for time_id in args.times:
            d = times_hist.get(time_id, {}).get(rodadas[-1]) or {}
            url = (d.get("time") or {}).get("url_escudo_png")
            arq.baixar_binario(url, os.path.join("imagens", "times", "{}.png".format(time_id)))
        print("  imagens concluídas")

    print("\n== CSVs")
    gerar_csvs(saida, pontuados, partidas, globais.get("atletas/mercado"), globais.get("clubes"), times_hist)

    arq.salvar_manifesto({"temporada": temporada, "rodadas": rodadas, "times": args.times,
                          "status_mercado": status})
    print("\nConcluído. {} arquivos no manifesto, {} erros.".format(len(arq.manifesto), len(arq.erros)))
    if arq.erros:
        print("Veja os erros em {}/manifesto.json".format(saida))


if __name__ == "__main__":
    main()
