#!/usr/bin/env python3
"""
Calibra a valorização de preços (#23) com os preços e pontos por rodada de temporadas passadas do Cartola.

Para cada temporada:
  1. lê os CSVs do repositório caRtola (uma linha por atleta e rodada: preço depois da rodada, variação, pontos e
     jogos acumulados); o atleta jogou na rodada quando os jogos acumulados subiram 1;
  2. simula a temporada inteira com a nossa fórmula (docs/REGRAS.md §5, igual à do backend em
     FormulaValorizacao): todos partem do preço real de estreia e, daí em diante, só dos preços simulados;
  3. compara as variações e os preços simulados com os reais.

Escolhe k, o limiar e a referência (peso e janela da média móvel) pelo menor erro nas temporadas de treino e confere
numa temporada que não entrou na escolha. O erro, em cartoletas, é a soma de três partes:
  - distribuição: distância de Wasserstein entre as variações simuladas e as reais, média das quatro fases;
  - inflação: |preço médio simulado - real|, média das rodadas;
  - preço: |preço simulado - real| por atleta, média dos atletas e rodadas.
X (limite da variação) não entra na busca: é o percentil 99,9 de |variação real| do treino, arredondado a 0,50.

Saída: docs/VALORIZACAO.md (só o trecho entre os marcadores "gerado" é reescrito; a análise à mão fica).

Uso:
    python3 scripts/calibrar_valorizacao.py --baixar          # baixa os CSVs que faltam e gera o relatório (~4 min)
    python3 scripts/calibrar_valorizacao.py --simular         # só simula os parâmetros escolhidos, sem buscar

Só a biblioteca padrão do Python (3.8+).
"""
import argparse
import csv
import itertools
import math
import os
import sys
import urllib.request
from collections import namedtuple

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
URL_CARTOLA = ("https://raw.githubusercontent.com/henriquepgomide/caRtola/master/data/01_raw/{temporada}/"
               "rodada-{rodada}.csv")
MARCA_INICIO = "<!-- inicio:gerado por scripts/calibrar_valorizacao.py -->"
MARCA_FIM = "<!-- fim:gerado -->"
RODADAS = 38
FASES = ((1, 3), (4, 10), (11, 19), (20, 38))
QUANTIS = (0.01, 0.05, 0.25, 0.50, 0.75, 0.95, 0.99)

Parametros = namedtuple("Parametros", "k limiar rodadas_iniciais janela peso maxima minimo")
# Atleta que jogou: pontos e variação oficial. preco_real: preço depois da rodada de todos os atletas listados.
Jogo = namedtuple("Jogo", "atleta pontos variacao")
Rodada = namedtuple("Rodada", "numero jogos preco_real")
Temporada = namedtuple("Temporada", "ano estreia rodadas")

# Valores propostos (docs/REGRAS.md §5 e V13__valorizacao.sql); resultado desta calibração.
ESCOLHIDOS = Parametros(k=0.22, limiar=0.52, rodadas_iniciais=3, janela=3, peso=0.5, maxima=4.5, minimo=1.0)
GRADE_K = (0.16, 0.18, 0.20, 0.22, 0.24, 0.26, 0.28)
GRADE_LIMIAR = (0.46, 0.48, 0.50, 0.52, 0.54, 0.56, 0.58)
# (peso, janela). Peso 0: só limiar x preço a temporada toda; peso 1: só a média móvel depois da rodada 3.
GRADE_REFERENCIA = ((0.0, 3), (0.5, 3), (0.5, 5), (1.0, 3), (1.0, 5))
# Só para comparação: com 1 jogo não é média móvel (o preço só reage à diferença para o jogo anterior).
REFERENCIA_FORA = (0.5, 1)


# ---------------------------------------------------------------------------------------------------------------
# Fórmula (igual à do backend: com.fantasygoalfather.rodada.FormulaValorizacao)

def arredondar(valor):
    """Duas casas, metade para longe do zero (HALF_UP do Java)."""
    return math.copysign(math.floor(abs(valor) * 100 + 0.5 + 1e-9) / 100, valor)


def referencia(p, rodada, preco, anteriores):
    """Pontos que deixam o preço parado. `anteriores`: pontos dos jogos do atleta antes da rodada, em ordem."""
    por_preco = p.limiar * preco
    if rodada <= p.rodadas_iniciais or p.peso == 0:
        return por_preco
    ultimos = anteriores[-p.janela:]
    media = (sum(ultimos) + (p.janela - len(ultimos)) * por_preco) / p.janela
    return p.peso * media + (1 - p.peso) * por_preco


def novo_preco(p, rodada, preco, pontos, anteriores):
    variacao = p.k * (pontos - referencia(p, rodada, preco, anteriores))
    variacao = arredondar(max(-p.maxima, min(p.maxima, variacao)))
    # O piso segura a queda, mas não sobe o preço de quem já está abaixo dele.
    return round(max(min(p.minimo, preco), preco + variacao), 2)


# ---------------------------------------------------------------------------------------------------------------
# Dados

def baixar(pasta, temporada):
    os.makedirs(pasta, exist_ok=True)
    for rodada in range(1, RODADAS + 1):
        destino = os.path.join(pasta, "rodada-{}.csv".format(rodada))
        if os.path.exists(destino):
            continue
        with urllib.request.urlopen(URL_CARTOLA.format(temporada=temporada, rodada=rodada), timeout=60) as resposta:
            conteudo = resposta.read()
        with open(destino, "wb") as f:
            f.write(conteudo)


def _numero(texto):
    try:
        return float(texto)
    except (TypeError, ValueError):
        return 0.0


def ler_rodada(caminho):
    """{atleta: (preço depois da rodada, variação, pontos, jogos acumulados, entrou em campo)}"""
    linhas = {}
    with open(caminho, encoding="utf-8", newline="") as f:
        for l in csv.DictReader(f):
            linhas[int(l["atletas.atleta_id"])] = (
                _numero(l["atletas.preco_num"]), _numero(l["atletas.variacao_num"]), _numero(l["atletas.pontos_num"]),
                int(_numero(l["atletas.jogos_num"])), l.get("atletas.entrou_em_campo") == "True")
    return linhas


def montar_temporada(ano, por_rodada):
    """
    Temporada a partir das fotos do mercado depois de cada rodada ({número: ler_rodada}). Se a primeira foto não tem
    pontos, a simulação começa na segunda: a de 2023 traz os preços e os jogos da rodada 1, mas não os pontos; a de
    2025 é de antes da rodada 1.
    """
    numeros = sorted(por_rodada)
    estreia, rodadas, anterior = {}, [], {}
    antes_da_estreia = False
    if not any(a[2] for a in por_rodada[numeros[0]].values()):
        anterior = por_rodada[numeros[0]]
        antes_da_estreia = not any(a[3] for a in anterior.values())
        numeros = numeros[1:]
    for numero in numeros:
        jogos, precos = [], {}
        for atleta, (preco, variacao, pontos, acumulado, em_campo) in por_rodada[numero].items():
            estreia.setdefault(atleta, round(preco - variacao, 2))
            if numero == numeros[0] and antes_da_estreia:
                jogou = em_campo  # os jogos acumulados já somam a rodada que falta
            else:
                jogou = acumulado - (anterior[atleta][3] if atleta in anterior else 0) == 1
            if jogou:
                jogos.append(Jogo(atleta, pontos, variacao))
            precos[atleta] = preco
        rodadas.append(Rodada(numero, jogos, precos))
        anterior = por_rodada[numero]
    return Temporada(ano, estreia, rodadas)


def carregar(dados, ano):
    pasta = os.path.join(dados, "cartola", str(ano), "caRtola-raw")
    por_rodada = {}
    for rodada in range(1, RODADAS + 1):
        caminho = os.path.join(pasta, "rodada-{}.csv".format(rodada))
        if not os.path.exists(caminho):
            sys.exit("Falta {} (rode com --baixar)".format(caminho))
        por_rodada[rodada] = ler_rodada(caminho)
    return montar_temporada(ano, por_rodada)


# ---------------------------------------------------------------------------------------------------------------
# Simulação e métricas

# variacoes: [(rodada, atleta, simulada, real)] de quem jogou; precos: [(rodada, [simulados], [reais])] de todos.
Resultado = namedtuple("Resultado", "variacoes precos")


def simular(temporada, p):
    preco, historico = {}, {}
    variacoes, precos = [], []
    for rodada in temporada.rodadas:
        for atleta in rodada.preco_real:
            if atleta not in preco:
                preco[atleta] = temporada.estreia[atleta]
        for jogo in rodada.jogos:
            anteriores = historico.setdefault(jogo.atleta, [])
            antes = preco[jogo.atleta]
            depois = novo_preco(p, rodada.numero, antes, jogo.pontos, anteriores)
            variacoes.append((rodada.numero, jogo.atleta, round(depois - antes, 2), jogo.variacao))
            preco[jogo.atleta] = depois
            anteriores.append(jogo.pontos)
        precos.append((rodada.numero, [preco[a] for a in rodada.preco_real], list(rodada.preco_real.values())))
    return Resultado(variacoes, precos)


def media(xs):
    return math.fsum(xs) / len(xs)


def desvio(xs):
    m = media(xs)
    return math.sqrt(math.fsum((x - m) ** 2 for x in xs) / len(xs))


def quantil(ordenados, q):
    """Quantil com interpolação linear de uma lista já ordenada."""
    posicao = (len(ordenados) - 1) * q
    i = int(posicao)
    if i + 1 >= len(ordenados):
        return ordenados[-1]
    return ordenados[i] + (posicao - i) * (ordenados[i + 1] - ordenados[i])


def wasserstein(xs, ys):
    """Distância entre duas amostras do mesmo tamanho: média das diferenças entre os valores ordenados."""
    return media([abs(x - y) for x, y in zip(sorted(xs), sorted(ys))])


def correlacao(xs, ys):
    mx, my = media(xs), media(ys)
    cov = math.fsum((x - mx) * (y - my) for x, y in zip(xs, ys))
    var = math.fsum((x - mx) ** 2 for x in xs) * math.fsum((y - my) ** 2 for y in ys)
    return cov / math.sqrt(var) if var else 0.0


def erro(resultado):
    """Partes do erro, em C$: distribuição, inflação e preço; e o total."""
    distancias = []
    for inicio, fim in FASES:
        da_fase = [v for v in resultado.variacoes if inicio <= v[0] <= fim]
        if da_fase:
            distancias.append(wasserstein([v[2] for v in da_fase], [v[3] for v in da_fase]))
    inflacao = media([abs(media(s) - media(r)) for _, s, r in resultado.precos])
    preco = media([media([abs(a - b) for a, b in zip(s, r)]) for _, s, r in resultado.precos])
    distribuicao = media(distancias)
    return {"distribuicao": distribuicao, "inflacao": inflacao, "preco": preco,
            "total": distribuicao + inflacao + preco}


def resumo(valores):
    """Números da distribuição de variações."""
    ordenados = sorted(valores)
    return {"n": len(valores), "media": media(valores), "desvio": desvio(valores), "min": ordenados[0],
            "max": ordenados[-1], "quantis": [quantil(ordenados, q) for q in QUANTIS],
            "altas": sum(v > 0.004 for v in valores) / len(valores),
            "quedas": sum(v < -0.004 for v in valores) / len(valores)}


def limite_variacao(temporadas):
    """X: percentil 99,9 de |variação real|, arredondado a 0,50."""
    absolutas = sorted(abs(j.variacao) for t in temporadas for r in t.rodadas for j in r.jogos)
    return round(quantil(absolutas, 0.999) * 2) / 2


def minimos_quadrados(linhas, alvo):
    """Coeficientes de alvo ~ linhas (sem constante) e o R², por eliminação de Gauss nas equações normais."""
    n = len(linhas[0])
    m = [[math.fsum(l[i] * l[j] for l in linhas) for j in range(n)] +
         [math.fsum(l[i] * y for l, y in zip(linhas, alvo))] for i in range(n)]
    for i in range(n):
        pivo = max(range(i, n), key=lambda x: abs(m[x][i]))
        m[i], m[pivo] = m[pivo], m[i]
        for x in range(n):
            if x != i:
                fator = m[x][i] / m[i][i]
                m[x] = [a - fator * b for a, b in zip(m[x], m[i])]
    coefs = [m[i][n] / m[i][i] for i in range(n)]
    residuos = [y - sum(c * v for c, v in zip(coefs, l)) for l, y in zip(linhas, alvo)]
    return coefs, 1 - desvio(residuos) ** 2 / desvio(alvo) ** 2


def ajuste_real(temporadas, inicio, fim, com_anterior):
    """Ajuste da variação oficial aos pontos, ao preço de antes e (opcional) aos pontos do jogo anterior."""
    linhas, alvo = [], []
    for t in temporadas:
        ultimo = {}
        for rodada in t.rodadas:
            for j in rodada.jogos:
                antes = rodada.preco_real[j.atleta] - j.variacao
                if inicio <= rodada.numero <= fim and (not com_anterior or j.atleta in ultimo):
                    linhas.append((j.pontos, antes) + ((ultimo[j.atleta],) if com_anterior else ()))
                    alvo.append(j.variacao)
                ultimo[j.atleta] = j.pontos
    if len(linhas) < 50:
        return None
    coefs, r2 = minimos_quadrados(linhas, alvo)
    return len(linhas), coefs, r2


# ---------------------------------------------------------------------------------------------------------------
# Busca

def combinacoes(maxima):
    for k, limiar, (peso, janela) in itertools.product(GRADE_K, GRADE_LIMIAR, GRADE_REFERENCIA + (REFERENCIA_FORA,)):
        yield ESCOLHIDOS._replace(k=k, limiar=limiar, peso=peso, janela=janela, maxima=maxima)


def melhor(erros, anos, filtro=lambda p: (p.peso, p.janela) != REFERENCIA_FORA):
    """Combinação de menor erro total médio nos anos. `erros`: {parâmetros: {ano: erro()}}."""
    return min((p for p in erros if filtro(p)), key=lambda p: media([erros[p][a]["total"] for a in anos]))


def patrimonios_2026(dados, resultado):
    """
    Patrimônio no fim de 2026 dos times arquivados do grupo, com as escalações reais e C$ 100 no começo: somando as
    variações oficiais e as simuladas dos escalados. Vazio sem o arquivo.
    """
    caminho = os.path.join(dados, "cartola", "2026", "csv", "escalacoes.csv")
    if not os.path.exists(caminho):
        return []
    variacao = {(r, a): (s, o) for r, a, s, o in resultado.variacoes}
    times = {}
    with open(caminho, encoding="utf-8", newline="") as f:
        for l in csv.DictReader(f):
            simulada, oficial = variacao.get((int(l["rodada"]), int(l["atleta_id"])), (0.0, 0.0))
            total = times.setdefault(l["time_id"], [100.0, 100.0])
            total[0] += simulada
            total[1] += oficial
    return list(times.values())


# ---------------------------------------------------------------------------------------------------------------
# Relatório

def br(valor, casas=2, sinal=False):
    texto = "{:{}.{}f}".format(valor, "+" if sinal else "", casas)
    if float(texto) == 0:
        texto = texto.replace("-", "").replace("+", "")
    return texto.replace(".", ",").replace("-", "−")


def pct(valor):
    return br(valor * 100, 1) + "%"


def tabela(cabecalho, linhas):
    return ["| " + " | ".join(cabecalho) + " |", "|" + "---|" * len(cabecalho)] + [
        "| " + " | ".join(str(c) for c in l) + " |" for l in linhas] + [""]


def nome_referencia(p):
    if p.peso == 0:
        return "só limiar × preço"
    janela = "do jogo anterior" if p.janela == 1 else "da média de {} jogos".format(p.janela)
    return "{} {}{}".format(pct(p.peso).replace(",0", ""), janela, "" if p.peso == 1 else
                            " + {} do limiar × preço".format(pct(1 - p.peso).replace(",0", "")))


def _partes(e):
    return [br(e[c]) for c in ("distribuicao", "inflacao", "preco", "total")]


def gerar_relatorio(temporadas, treino, teste, dados, buscar):
    anos = sorted(temporadas)
    s = [MARCA_INICIO, "", "_Gerado por `python3 scripts/calibrar_valorizacao.py`._", "", "### Dados", ""]
    s += tabela(["Temporada", "Rodadas", "Atleta × rodada (jogou)", "Pontos por jogo", "Preço médio (jogou)",
                 "Pontos ÷ preço", "Uso"],
                [[a, "{}–{}".format(t.rodadas[0].numero, t.rodadas[-1].numero)] +
                 (lambda js: [len(js), br(media([x[0] for x in js])), br(media([x[1] for x in js])),
                              br(sum(x[0] for x in js) / sum(x[1] for x in js), 3)])(
                     [(j.pontos, r.preco_real[j.atleta] - j.variacao) for r in t.rodadas for j in r.jogos]) +
                 ["treino" if a in treino else "teste"] for a, t in sorted(temporadas.items())])

    s += ["### Como a variação oficial se comporta", "",
          "Ajuste por mínimos quadrados da variação oficial, todas as temporadas: `variação = k × (pontos − limiar × "
          "preço)` e, na segunda parte, com os pontos do jogo anterior do atleta.", ""]
    linhas = []
    for inicio, fim in ((1, 1), (2, 3), (4, 10), (11, 19), (20, 38)):
        simples = ajuste_real(temporadas.values(), inicio, fim, False)
        anterior = ajuste_real(temporadas.values(), inicio, fim, True)
        n, (k, b), r2 = simples
        linha = ["{}–{}".format(inicio, fim) if fim > inicio else inicio, n, br(k, 3), br(-b / k), br(r2, 3)]
        linha += ["—"] * 3 if anterior is None else [
            br(anterior[1][0], 3), br(anterior[1][2], 3, True), br(anterior[2], 3)]
        linhas.append(linha)
    s += tabela(["Rodadas", "n", "k", "limiar", "R²", "k (com o jogo anterior)", "peso do jogo anterior", "R²"], linhas)

    p = ESCOLHIDOS
    if buscar:
        maxima = limite_variacao([temporadas[a] for a in treino])
        erros = {}
        for i, c in enumerate(combinacoes(maxima)):
            erros[c] = {a: erro(simular(temporadas[a], c)) for a in anos}
            if i % 25 == 0:
                print("busca: {} combinações".format(i), file=sys.stderr, flush=True)
        p = melhor(erros, treino)
        s += ["### Busca", "", "{} combinações: k de {} a {}, limiar de {} a {} e 5 referências, com N = {}, X = {} e "
              "preço mínimo {}. Melhor de cada referência no treino ({}) e o erro dela no teste ({}), em C$:".format(
                  len(erros) * 5 // 6, br(GRADE_K[0]), br(GRADE_K[-1]), br(GRADE_LIMIAR[0]), br(GRADE_LIMIAR[-1]),
                  p.rodadas_iniciais, br(maxima), br(p.minimo), ", ".join(map(str, treino)), teste), ""]
        linhas = []
        for peso, janela in GRADE_REFERENCIA + (REFERENCIA_FORA,):
            c = melhor(erros, treino, lambda x, pj=(peso, janela): (x.peso, x.janela) == pj)
            fora = " (fora da escolha)" if (peso, janela) == REFERENCIA_FORA else ""
            nome = nome_referencia(c) + fora
            linhas.append(["**{}**".format(nome) if c == p else nome, br(c.k), br(c.limiar),
                           br(media([erros[c][a]["total"] for a in treino]))] + _partes(erros[c][teste]))
        s += tabela(["Referência depois da rodada 3", "k", "limiar", "Erro no treino", "Teste: distribuição",
                     "inflação", "preço", "total"], linhas)
        s += ["Validação cruzada: escolhendo com três temporadas e medindo na que ficou de fora.", ""]
        linhas = []
        for a in anos:
            c = melhor(erros, [x for x in anos if x != a])
            o = melhor(erros, [a])
            linhas.append([a, nome_referencia(c), br(c.k), br(c.limiar)] + _partes(erros[c][a])
                          + [br(erros[p][a]["total"]), br(erros[o][a]["total"])])
        s += tabela(["Fora", "Referência escolhida", "k", "limiar", "distribuição", "inflação", "preço", "total",
                     "total com os propostos", "melhor possível na própria temporada"], linhas)

    s += ["### Parâmetros propostos", ""]
    s += tabela(["k", "Limiar", "Rodadas iniciais", "Janela (jogos)", "Peso da média", "Variação máxima",
                 "Preço mínimo"], [[br(p.k), br(p.limiar), p.rodadas_iniciais, p.janela, br(p.peso), "C$ " + br(p.maxima),
                                    "C$ " + br(p.minimo)]])

    resultados = {a: simular(temporadas[a], p) for a in anos}
    s += ["### Variações simuladas × oficiais", "", "Só de quem jogou, em C$. **{}** não participou da escolha.".format(
        teste), ""]
    linhas = []
    for a in anos:
        for nome, coluna in (("oficial", 3), ("simulada", 2)):
            r = resumo([v[coluna] for v in resultados[a].variacoes])
            linhas.append([a, nome, br(r["media"], 3), br(r["desvio"]), br(r["min"])] + [br(q) for q in r["quantis"]]
                          + [br(r["max"]), pct(r["altas"]), pct(r["quedas"])])
    s += tabela(["Temporada", "Variação", "Média", "Desvio", "Mín."] + ["P{:.0f}".format(q * 100) for q in QUANTIS]
                + ["Máx.", "Altas", "Quedas"], linhas)

    s += ["Desvio das variações por fase da temporada (simulado / oficial):", ""]
    linhas = []
    for a in anos:
        linha = [a]
        for inicio, fim in FASES:
            da_fase = [v for v in resultados[a].variacoes if inicio <= v[0] <= fim]
            linha.append("{} / {}".format(br(desvio([v[2] for v in da_fase])), br(desvio([v[3] for v in da_fase]))))
        linhas.append(linha)
    s += tabela(["Temporada"] + ["Rodadas {}–{}".format(*f) for f in FASES], linhas)

    s += ["Concordância por atleta: correlação das variações, correlação e erro médio dos preços no fim da temporada, "
          "e quantas variações bateram no limite X.", ""]
    linhas = []
    for a in anos:
        vs, (_, sim, real) = resultados[a].variacoes, resultados[a].precos[-1]
        limite = sum(abs(v[2]) >= p.maxima - 0.001 for v in vs)
        linhas.append([a, br(correlacao([v[2] for v in vs], [v[3] for v in vs])), br(correlacao(sim, real)),
                       br(media([abs(x - y) for x, y in zip(sim, real)])), "{} de {}".format(limite, len(vs))])
    s += tabela(["Temporada", "Correlação das variações", "Correlação dos preços finais", "Erro do preço final",
                 "No limite"], linhas)

    s += ["### Inflação", "", "Preço médio de todos os atletas do mercado depois da rodada (simulado / oficial):", ""]
    marcos = (2, 5, 10, 15, 20, 25, 30, 38)
    linhas = []
    for a in anos:
        por = {n: "{} / {}".format(br(media(x)), br(media(y))) for n, x, y in resultados[a].precos}
        linhas.append([a] + [por[m] for m in marcos])
    s += tabela(["Temporada"] + ["R{}".format(m) for m in marcos], linhas)

    times = patrimonios_2026(dados, resultados[2026]) if 2026 in resultados else []
    if times:
        sim, ofi = sorted(t[0] for t in times), sorted(t[1] for t in times)
        s += ["### Patrimônio dos times do grupo em 2026", "", "Com as escalações reais dos {} times arquivados e C$ 100 "
              "no começo, somando as variações dos escalados nas 38 rodadas (sem conferir se o time caberia no "
              "patrimônio a cada rodada):".format(len(times)), ""]
        s += tabela(["Variações", "Menor", "Mediana", "Média", "Maior"],
                    [[nome, br(x[0]), br(quantil(x, 0.5)), br(media(x)), br(x[-1])]
                     for nome, x in (("oficiais", ofi), ("simuladas", sim))])
        s += ["Correlação entre os dois patrimônios finais: {}.".format(
            br(correlacao([t[0] for t in times], [t[1] for t in times]))), ""]
    return "\n".join(s + [MARCA_FIM]), p


def gravar_relatorio(caminho, gerado):
    """Troca o trecho entre os marcadores; sem eles, acrescenta no fim."""
    atual = ""
    if os.path.exists(caminho):
        with open(caminho, encoding="utf-8") as f:
            atual = f.read()
    if MARCA_INICIO in atual and MARCA_FIM in atual:
        novo = atual.split(MARCA_INICIO)[0] + gerado + atual.split(MARCA_FIM, 1)[1]
    else:
        novo = (atual.rstrip("\n") or "# Valorização de preços") + "\n\n" + gerado + "\n"
    with open(caminho, "w", encoding="utf-8") as f:
        f.write(novo)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--treino", type=int, nargs="+", default=[2023, 2024, 2025], help="temporadas da escolha")
    ap.add_argument("--teste", type=int, default=2026, help="temporada de conferência (padrão 2026)")
    ap.add_argument("--dados", default=os.path.join(RAIZ, "data"), help="pasta data/ (padrão: a da raiz do repo)")
    ap.add_argument("--baixar", action="store_true", help="baixa os CSVs do caRtola que faltam")
    ap.add_argument("--simular", action="store_true", help="não busca: só simula os parâmetros propostos")
    ap.add_argument("--relatorio", default=os.path.join(RAIZ, "docs", "VALORIZACAO.md"))
    args = ap.parse_args(argv)
    temporadas = {}
    for ano in args.treino + [args.teste]:
        if args.baixar:
            baixar(os.path.join(args.dados, "cartola", str(ano), "caRtola-raw"), ano)
        temporadas[ano] = carregar(args.dados, ano)
    gerado, p = gerar_relatorio(temporadas, args.treino, args.teste, args.dados, not args.simular)
    gravar_relatorio(args.relatorio, gerado)
    print("{} | relatório {}".format(p, os.path.relpath(args.relatorio, RAIZ)))
    if p != ESCOLHIDOS:
        print("Atenção: a busca escolheu valores diferentes dos propostos ({})".format(ESCOLHIDOS))


if __name__ == "__main__":
    main()
