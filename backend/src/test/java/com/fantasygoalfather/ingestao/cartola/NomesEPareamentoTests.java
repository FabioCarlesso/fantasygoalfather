package com.fantasygoalfather.ingestao.cartola;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import org.junit.jupiter.api.Test;

/** Regras puras do vínculo: normalização, compatibilidade de nomes, pareamento e leitura de CSV. */
class NomesEPareamentoTests {

    @Test
    void normalizaTirandoAcentosCaixaEPontuacao() {
        assertThat(Nomes.normalizar("  Vitão ")).isEqualTo("vitao");
        assertThat(Nomes.normalizar("Léo Ortiz")).isEqualTo("leo ortiz");
        assertThat(Nomes.normalizar("Atlético-MG")).isEqualTo("atletico mg");
        assertThat(Nomes.normalizar("Gonçalo D'Ávila")).isEqualTo("goncalo d avila");
        assertThat(Nomes.iguais("BRÍTEZ", "britez")).isTrue();
        assertThat(Nomes.iguais("", "")).isFalse();
    }

    @Test
    void nomesCompativeisExigemDuasPalavrasNaOrdemEAceitamIniciais() {
        assertThat(Nomes.compativeis("E. Brítez", "Emanuel Fermín Brítez")).isTrue();
        assertThat(Nomes.compativeis("Pedro Emanuel", "Pedro Emanuel dos Santos Martins Silva")).isTrue();
        assertThat(Nomes.compativeis("Brítez Emanuel", "Emanuel Fermín Brítez")).isFalse();
        // Uma palavra só é frouxo demais: "Pedro" casaria com metade do elenco.
        assertThat(Nomes.compativeis("Pedro", "Pedro Guilherme")).isFalse();
    }

    @Test
    void pareiaSoOQueEInequivocoEUsaODesempate() {
        record Item(String nome, char grupo) {
        }
        Item cartolaVitor = new Item("Vitor", 'M');
        Item cartolaGabriel = new Item("Gabriel", 'D');
        Item cartolaLeo = new Item("Leo", 'F');
        Item vitorMeia = new Item("Vitor", 'M');
        Item vitorZagueiro = new Item("Vitor", 'D');
        Item gabriel1 = new Item("Gabriel", 'M');
        Item gabriel2 = new Item("Gabriel", 'F');
        Item leo = new Item("Leo", 'F');

        BiPredicate<Item, Item> mesmoNome = (a, b) -> Nomes.iguais(a.nome(), b.nome());
        Map<Item, Item> pares = Pareamento.parear(List.of(cartolaVitor, cartolaGabriel, cartolaLeo),
                List.of(vitorMeia, vitorZagueiro, gabriel1, gabriel2, leo), List.of(mesmoNome),
                (a, b) -> a.grupo() == b.grupo());

        // Vitor: dois candidatos, o desempate pela posição resolve. Gabriel: dois e nenhum na mesma posição.
        assertThat(pares).containsExactlyInAnyOrderEntriesOf(Map.of(cartolaVitor, vitorMeia, cartolaLeo, leo));
    }

    @Test
    void clubeDoCartolaUsaNomePorExtensoConhecidoEIgnoraASigla() {
        assertThat(new ClubeCartola(293L, "CAP", "CAP", "CAP").nomes()).contains("Atlético Paranaense");
        assertThat(new ClubeCartola(356L, "FOR", "FOR", "Fortaleza").nomes()).containsExactly("Fortaleza");
        assertThat(ClubeCartola.semNome(999L, "XYZ").nomes()).isEmpty();
    }

    @Test
    void leCsvComAspasBomELinhaFinalSemQuebra() {
        LeitorCsv.Tabela tabela = LeitorCsv.ler("teste.csv",
                new StringReader("﻿id,nome\r\n1,\"Silva, João \"\"Jota\"\"\"\r\n2,Ana"));
        assertThat(tabela.colunas()).containsExactly("id", "nome");
        assertThat(tabela.linhas()).hasSize(2);
        assertThat(tabela.linhas().get(0).texto("nome")).isEqualTo("Silva, João \"Jota\"");
        assertThat(tabela.linhas().get(1).texto("nome")).isEqualTo("Ana");
    }
}
