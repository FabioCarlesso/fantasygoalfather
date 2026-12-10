"""Testes do script de validação (#20). Rodar da raiz: python3 -m unittest discover -s scripts"""
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import validar_pontuacao as v  # noqa: E402

FIXTURES = os.path.join(v.RAIZ, "backend", "src", "test", "resources", "api-football")


def _json(nome):
    with open(os.path.join(FIXTURES, nome), encoding="utf-8") as f:
        return json.load(f)


class ConversaoTests(unittest.TestCase):
    """A conversão do script tem de bater com a do backend (ConversorScouts), testada contra o mesmo esperado."""

    def test_reproduz_scouts_esperados_do_spike(self):
        esperado = _json("scouts_esperados_spike.json")
        placares = {str(p["fixture"]["id"]): {str(p["teams"]["home"]["id"]): p["goals"]["home"],
                                              str(p["teams"]["away"]["id"]): p["goals"]["away"]}
                    for p in _json("fixtures_71_2024.json")["response"]}
        for partida, scouts in esperado.items():
            with self.subTest(partida=partida):
                jogadores = _json("fixture_{}_players.json".format(partida))
                eventos = _json("fixture_{}_events.json".format(partida))
                convertidos = v.converter_partida(jogadores, eventos, placares[partida])
                self.assertEqual(len(convertidos), 46)
                self.assertFalse(v.precisa_de_eventos(jogadores, placares[partida]))
                em_campo = {j["id"]: j["scouts"] for j in convertidos if j["entrou"]}
                self.assertEqual(em_campo, scouts)

    def test_sg_usa_posicao_do_catalogo_e_minutos(self):
        est = {"games": {"minutes": 10, "position": "M"}, "goals": {"total": 0}}
        self.assertNotIn("SG", v.para_scouts(est, 0, "M"))
        self.assertEqual(v.para_scouts(est, 0, "M", "LAT")["SG"], 1)
        self.assertNotIn("SG", v.para_scouts(est, 0, "M", "LAT", minutos_minimos_sg=45))
        self.assertNotIn("SG", v.para_scouts(est, 1, "D", "ZAG"))

    def test_gol_contra_vem_dos_eventos(self):
        jogadores = {"response": [{"team": {"id": 1}, "players": [
            {"player": {"id": 7, "name": "Fulano"}, "statistics": [{"games": {"minutes": 90, "position": "D"},
                                                                     "goals": {"total": 0}}]}]}]}
        eventos = {"response": [{"type": "Goal", "detail": "Own Goal", "player": {"id": 7}}]}
        placar = {"1": 0, "2": 1}
        self.assertFalse(v.precisa_de_eventos(jogadores, placar))
        self.assertTrue(v.precisa_de_eventos(jogadores, {"1": 1, "2": 0}))
        self.assertEqual(v.converter_partida(jogadores, eventos, placar)[0]["scouts"], {"GC": 1})


class PesosTests(unittest.TestCase):

    def test_pesos_lidos_de_regras(self):
        pesos = v.ler_pesos(os.path.join(v.RAIZ, "docs", "REGRAS.md"))
        self.assertEqual(set(pesos), set(v.SCOUTS))
        self.assertEqual(pesos["DS"], 1.5)
        self.assertEqual(pesos["DE"], 1.3)
        self.assertEqual(pesos["GS"], -1.0)
        self.assertEqual(pesos["FC"], -0.3)
        # Os pesos de 2024 só diferem em DS e DE.
        diferentes = {k for k in pesos if abs(pesos[k] - v.PESOS_CARTOLA_2024[k]) > 1e-9}
        self.assertEqual(diferentes, {"DS", "DE"})

    def test_pontos(self):
        self.assertEqual(v.pontos({"G": 1, "DS": 2, "FC": 1}, {"G": 8, "DS": 1.5, "FC": -0.3}), 10.7)


class CacheTests(unittest.TestCase):

    def test_le_dump_do_pg(self):
        corpo = '{"a": "x\\\\ty", "b": [1]}'  # no COPY, "\\" vira "\"
        dump = ("SET x = 0;\nCOPY public.api_resposta (id, endpoint, parametros, corpo, buscado_em) FROM stdin;\n"
                "1\tfixtures\tleague=71&season=2024\t" + corpo + "\t2026-12-10\n\\.\n")
        with tempfile.NamedTemporaryFile("w", suffix=".sql", delete=False, encoding="utf-8") as f:
            f.write(dump)
        try:
            lido = v.ler_dump(f.name)
        finally:
            os.unlink(f.name)
        self.assertEqual(lido[("fixtures", "league=71&season=2024")], {"a": "x\ty", "b": [1]})


class PareamentoTests(unittest.TestCase):

    def test_similaridade(self):
        self.assertEqual(v.similaridade("Fábio", "Fábio", "Fábio Deivson Lopes Maciel"), 100)
        self.assertGreater(v.similaridade("G. Herrera", "Herrera", "Gabriel Herrera"), 80)
        self.assertLess(v.similaridade("G. Herrera", "Gabriel", "Gabriel Souza"), 55)

    def test_pareia_por_nome_e_posicao(self):
        api = [{"nome": "Thiago Maia", "posicao_api": "M"}, {"nome": "Rochet", "posicao_api": "G"}]
        cartola = [{"apelido": "Rochet", "nome": "Sergio Rochet", "posicao": "GOL"},
                   {"apelido": "Thiago Maia", "nome": "Thiago Maia Alencar", "posicao": "MEI"},
                   {"apelido": "Lucca", "nome": "Lucca Prior", "posicao": "ATA"}]
        pares, sobra_api, sobra_cartola = v.parear(api, cartola)
        self.assertEqual({(a["nome"], c["apelido"]) for a, c, _ in pares},
                         {("Thiago Maia", "Thiago Maia"), ("Rochet", "Rochet")})
        self.assertEqual(sobra_api, [])
        self.assertEqual([c["apelido"] for c in sobra_cartola], ["Lucca"])


if __name__ == "__main__":
    unittest.main()
