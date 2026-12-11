"""Testes da calibração da valorização (#23). Rodar da raiz: python3 -m unittest discover -s scripts"""
import os
import re
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import calibrar_valorizacao as c  # noqa: E402

PADRAO = c.Parametros(k=0.20, limiar=0.50, rodadas_iniciais=3, janela=3, peso=0.5, maxima=4.0, minimo=1.0)


class FormulaTests(unittest.TestCase):
    """Os mesmos casos de FormulaValorizacaoTests (backend): mantenha os dois iguais."""

    def test_novo_preco(self):
        for rodada, preco, pontos, jogos, esperado in (
                (1, 10.00, 8.00, [], 10.60),
                (3, 10.00, 8.00, [9, 9], 10.60),
                (3, 10.00, 5.00, [], 10.00),
                (2, 10.00, -3.00, [], 8.40),
                (4, 10.00, 8.00, [6, 9, 3], 10.50),
                (4, 10.00, 8.00, [9], 10.47),
                (20, 10.00, 8.00, [], 10.60),
                (10, 10.00, 0.00, [-3, -4, -2], 9.80),
                (1, 10.00, 40.00, [], 14.00),
                (1, 10.00, -30.00, [], 6.00),
                (1, 1.50, -5.00, [], 1.00),
                (1, 0.63, -5.00, [], 0.63),
                (1, 0.63, 1.32, [], 0.83),
                (1, 10.00, 5.625, [], 10.13),
                (1, 10.00, 4.375, [], 9.87)):
            with self.subTest(rodada=rodada, preco=preco, pontos=pontos, jogos=jogos):
                self.assertEqual(c.novo_preco(PADRAO, rodada, preco, pontos, jogos), esperado)

    def test_peso_da_media(self):
        self.assertEqual(c.novo_preco(PADRAO._replace(peso=1.0), 4, 10.0, 8.0, [6, 9, 3]), 10.40)
        self.assertEqual(c.novo_preco(PADRAO._replace(peso=0.0), 4, 10.0, 8.0, [6, 9, 3]), 10.60)

    def test_so_os_ultimos_jogos_entram_na_media(self):
        self.assertEqual(c.novo_preco(PADRAO, 9, 10.0, 8.0, [30, 30, 6, 9, 3]), 10.50)


class SeedTests(unittest.TestCase):
    def test_valores_propostos_batem_com_a_migration(self):
        caminho = os.path.join(c.RAIZ, "backend", "src", "main", "resources", "db", "migration", "V13__valorizacao.sql")
        with open(caminho, encoding="utf-8") as f:
            padroes = dict(re.findall(r"ADD COLUMN valorizacao_(\w+)\s.*?DEFAULT ([\d.]+)", f.read()))
        p = c.ESCOLHIDOS
        self.assertEqual({k: float(v) for k, v in padroes.items()},
                         {"k": p.k, "limiar": p.limiar, "rodadas_iniciais": p.rodadas_iniciais,
                          "janela_media": p.janela, "peso_media": p.peso, "variacao_maxima": p.maxima,
                          "preco_minimo": p.minimo})


class DadosTests(unittest.TestCase):
    def test_le_o_csv_do_cartola(self):
        with tempfile.TemporaryDirectory() as pasta:
            caminho = os.path.join(pasta, "rodada-1.csv")
            with open(caminho, "w", encoding="utf-8") as f:
                f.write("atletas.atleta_id,atletas.preco_num,atletas.variacao_num,atletas.pontos_num,"
                        "atletas.jogos_num,atletas.entrou_em_campo\n7,10.5,0.5,8.1,1,True\n8,3,,NA,0,False\n")
            self.assertEqual(c.ler_rodada(caminho), {7: (10.5, 0.5, 8.1, 1, True), 8: (3.0, 0.0, 0.0, 0, False)})

    def test_so_conta_quem_jogou_e_o_preco_de_estreia(self):
        t = c.montar_temporada(2024, {
            1: {7: (10.5, 0.5, 8.0, 1, True), 8: (3.0, 0.0, 0.0, 0, False)},
            # O 7 não jogou a rodada 2 (a variação da foto é sobra da anterior); o 9 é novo e não jogou.
            2: {7: (10.5, 0.5, 8.0, 1, False), 8: (3.4, 0.4, 5.0, 1, True), 9: (2.0, 0.0, 0.0, 0, False)}})
        self.assertEqual(t.estreia, {7: 10.0, 8: 3.0, 9: 2.0})
        self.assertEqual([r.jogos for r in t.rodadas], [[c.Jogo(7, 8.0, 0.5)], [c.Jogo(8, 5.0, 0.4)]])

    def test_primeira_foto_antes_da_rodada_1(self):
        t = c.montar_temporada(2025, {
            1: {7: (10.0, 0.0, 0.0, 0, False), 8: (5.0, 0.0, 0.0, 0, False)},
            2: {7: (10.8, 0.3, 6.0, 2, True), 8: (5.2, 0.0, 0.0, 1, False)}})
        self.assertEqual([r.numero for r in t.rodadas], [2])
        self.assertEqual(t.estreia, {7: 10.5, 8: 5.2})
        self.assertEqual(t.rodadas[0].jogos, [c.Jogo(7, 6.0, 0.3)])


    def test_primeira_foto_com_jogos_e_sem_pontos(self):
        t = c.montar_temporada(2023, {
            1: {7: (10.0, -1.0, 0.0, 1, True), 8: (5.0, 0.2, 0.0, 1, True)},
            2: {7: (10.8, 0.8, 6.0, 2, True), 8: (5.0, 0.0, 0.0, 1, False)}})
        self.assertEqual(t.estreia, {7: 10.0, 8: 5.0})
        self.assertEqual([r.jogos for r in t.rodadas], [[c.Jogo(7, 6.0, 0.8)]])


class SimulacaoTests(unittest.TestCase):
    TEMPORADA = c.montar_temporada(2024, {
        1: {7: (10.5, 0.5, 8.0, 1, True), 8: (3.0, 0.0, 0.0, 0, False)},
        2: {7: (10.0, -0.5, 1.0, 2, True), 8: (3.0, 0.0, 0.0, 0, False)}})

    def test_parte_da_estreia_e_segue_os_precos_simulados(self):
        r = c.simular(self.TEMPORADA, PADRAO)
        # Rodada 1: 10 + 0,2 × (8 − 5) = 10,60. Rodada 2: 0,2 × (1 − 5,30) = −0,86.
        self.assertEqual(r.variacoes, [(1, 7, 0.6, 0.5), (2, 7, -0.86, -0.5)])
        self.assertEqual(r.precos, [(1, [10.6, 3.0], [10.5, 3.0]), (2, [9.74, 3.0], [10.0, 3.0])])

    def test_erro_soma_as_partes(self):
        e = c.erro(c.simular(self.TEMPORADA, PADRAO))
        self.assertAlmostEqual(e["distribuicao"], (0.1 + 0.36) / 2)
        self.assertAlmostEqual(e["inflacao"], (0.05 + 0.13) / 2)
        self.assertAlmostEqual(e["preco"], (0.05 + 0.13) / 2)
        self.assertAlmostEqual(e["total"], 0.41)

    def test_limite_e_o_percentil_arredondado(self):
        self.assertEqual(c.limite_variacao([self.TEMPORADA]), 0.5)


class EstatisticaTests(unittest.TestCase):
    def test_quantil_interpola(self):
        self.assertEqual(c.quantil([1, 2, 3, 4], 0.5), 2.5)
        self.assertEqual(c.quantil([1, 2, 3, 4], 1), 4)

    def test_wasserstein_ignora_a_ordem(self):
        self.assertEqual(c.wasserstein([1, 2], [2, 1]), 0)
        self.assertEqual(c.wasserstein([1, 2], [3, 2]), 1)

    def test_minimos_quadrados_recupera_os_coeficientes(self):
        linhas = [(1, 5), (2, 3), (4, 8), (7, 1)]
        coefs, r2 = c.minimos_quadrados(linhas, [0.35 * a - 0.18 * b for a, b in linhas])
        self.assertAlmostEqual(coefs[0], 0.35)
        self.assertAlmostEqual(coefs[1], -0.18)
        self.assertAlmostEqual(r2, 1)

    def test_correlacao(self):
        self.assertAlmostEqual(c.correlacao([1, 2, 3], [2, 4, 6]), 1)

    def test_numero_em_portugues(self):
        self.assertEqual(c.br(-1.234), "−1,23")
        self.assertEqual(c.br(0.5, 1, sinal=True), "+0,5")
        self.assertEqual(c.br(-0.001), "0,00")


class RelatorioTests(unittest.TestCase):
    def test_troca_so_o_trecho_gerado(self):
        with tempfile.TemporaryDirectory() as pasta:
            caminho = os.path.join(pasta, "r.md")
            c.gravar_relatorio(caminho, c.MARCA_INICIO + "\nvelho\n" + c.MARCA_FIM)
            with open(caminho, encoding="utf-8") as f:
                texto = "Análise à mão.\n" + f.read() + "Fim.\n"
            with open(caminho, "w", encoding="utf-8") as f:
                f.write(texto)
            c.gravar_relatorio(caminho, c.MARCA_INICIO + "\nnovo\n" + c.MARCA_FIM)
            with open(caminho, encoding="utf-8") as f:
                self.assertEqual(f.read(), texto.replace("velho", "novo"))


if __name__ == "__main__":
    unittest.main()
