package com.fantasygoalfather.ingestao;

import java.time.Duration;
import java.time.MonthDay;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuração da API-Football ({@code app.api-football.*}). A chave vem só da variável de ambiente
 * {@code API_FOOTBALL_KEY}. Ver "Estratégia de cache e cota" em docs/API-FOOTBALL.md.
 *
 * @param chave chave da API; vazia desliga as chamadas reais (só o cache é usado)
 * @param urlBase endereço da API
 * @param liga liga sincronizada (71 = Série A)
 * @param temporada temporada sincronizada (2024 no plano grátis durante o desenvolvimento)
 */
@ConfigurationProperties("app.api-football")
public record ApiFootballProperties(
        @DefaultValue("") String chave,
        @DefaultValue("https://v3.football.api-sports.io") String urlBase,
        @DefaultValue("71") int liga,
        @DefaultValue("2024") int temporada,
        @DefaultValue Cota cota,
        @DefaultValue Validade validade) {

    public boolean temChave() {
        return chave != null && !chave.isBlank();
    }

    /**
     * Guarda de cota.
     *
     * @param limiteDiario requisições por dia do plano (100 no Free)
     * @param reserva requisições guardadas para jobs críticos (consolidação da rodada)
     * @param intervaloMinimo espera mínima entre duas chamadas reais (7 s no Free, ~10 req/min)
     * @param tentativas429 tentativas ao receber HTTP 429 antes de adiar o job
     * @param espera429 espera antes de repetir após um 429 (multiplicada pelo número da tentativa)
     */
    public record Cota(
            @DefaultValue("100") int limiteDiario,
            @DefaultValue("20") int reserva,
            @DefaultValue("7s") Duration intervaloMinimo,
            @DefaultValue("3") int tentativas429,
            @DefaultValue("60s") Duration espera429) {
    }

    /**
     * Por quanto tempo uma resposta do cache vale antes de buscar de novo.
     *
     * @param clubes liga e clubes: 1× por temporada
     * @param tabela tabela da temporada (1 chamada): 1× por dia (20 h tolera atrasos do agendamento)
     * @param elencos elencos fora da janela de transferências: 1× por semana
     * @param elencosNaJanela elencos durante a janela de transferências: 1× por dia
     * @param janelasTransferencia períodos "MM-dd/MM-dd" (inclusivos) da janela de transferências
     */
    public record Validade(
            @DefaultValue("365d") Duration clubes,
            @DefaultValue("20h") Duration tabela,
            @DefaultValue("7d") Duration elencos,
            @DefaultValue("20h") Duration elencosNaJanela,
            @DefaultValue({"01-01/03-31", "07-01/08-31"}) List<String> janelasTransferencia) {

        /** Validade dos elencos na data informada (menor dentro da janela de transferências). */
        public Duration elencosEm(MonthDay dia) {
            for (String janela : janelasTransferencia) {
                String[] partes = janela.trim().split("/");
                MonthDay inicio = MonthDay.parse("--" + partes[0].trim());
                MonthDay fim = MonthDay.parse("--" + partes[1].trim());
                boolean dentro = inicio.isAfter(fim)
                        ? !dia.isBefore(inicio) || !dia.isAfter(fim) // janela que vira o ano
                        : !dia.isBefore(inicio) && !dia.isAfter(fim);
                if (dentro) {
                    return elencosNaJanela;
                }
            }
            return elencos;
        }
    }
}
