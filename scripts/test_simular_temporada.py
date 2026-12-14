"""Testes do script da temporada simulada. Rodar da raiz: python3 -m unittest discover -s scripts"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import simular_temporada as s  # noqa: E402


class SimularTests(unittest.TestCase):

    def test_literal_sql_escapa_aspas(self):
        self.assertEqual("('D''Ávila', NULL, TRUE, 1)", s.valores([("D'Ávila", None, True, 1)]))

    def test_horario_sem_fuso_e_de_brasilia(self):
        self.assertEqual("2026-12-12T20:00:00-03:00", s.horario("2026-12-12T20:00").isoformat())

    def test_dois_jogos_por_horario(self):
        h = s.horarios(s.horario("2026-12-12T20:00"), 3)
        self.assertEqual(["20:00", "20:00", "20:30"], [x.strftime("%H:%M") for x in h])

    def test_remover_so_apaga_o_que_e_da_simulacao(self):
        for linha in s.SQL_REMOVER.split(";"):
            if "DELETE FROM" in linha:
                self.assertIn("simulacao.", linha)

    def test_semear_marca_resultado_manual_em_todas_as_partidas(self):
        # Sem isso, o ciclo pergunta o status à API-Football, que recusa a temporada simulada.
        sql = s.sql_semear.__code__.co_consts
        texto = next(c for c in sql if isinstance(c, str) and "INSERT INTO partida (" in c)
        self.assertIn("ELSE 'ADIADA' END, TRUE", texto)
        self.assertNotIn("NOT p.valida", texto)

    def test_resultado_manual_so_mexe_nas_partidas_da_simulacao(self):
        self.assertIn("WHERE id IN (SELECT partida_id FROM simulacao.partida)", s.SQL_RESULTADO_MANUAL)
        self.assertIn("COMMIT", s.SQL_RESULTADO_MANUAL)


if __name__ == "__main__":
    unittest.main()
