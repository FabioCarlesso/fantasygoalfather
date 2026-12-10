package com.fantasygoalfather.ingestao;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import com.fantasygoalfather.observabilidade.ConsumoCota;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Guarda de cota da API-Football: contador diário persistido em {@code api_cota} (dia em UTC, como a
 * cota da API), reserva para jobs críticos e intervalo mínimo entre chamadas.
 * <p>
 * Todo acesso real à API passa por {@link #reservar(Prioridade)} antes da requisição. Quem não é
 * crítico para quando sobram só {@link #reserva()} requisições no dia: recebe
 * {@link CotaEsgotadaException} e adia o restante, sem falhar.
 */
@Component
public class QuotaGuard implements ConsumoCota {

    private static final Logger log = LoggerFactory.getLogger(QuotaGuard.class);

    /** Prioridade de quem consome a cota (docs/API-FOOTBALL.md: consolidação > parciais > sincronização > backfill). */
    public enum Prioridade {
        CONSOLIDACAO(true),
        PARCIAIS(false),
        SINCRONIZACAO(false),
        BACKFILL(false);

        private final boolean usaReserva;

        Prioridade(boolean usaReserva) {
            this.usaReserva = usaReserva;
        }

        /** Só os jobs críticos podem gastar a reserva. */
        public boolean usaReserva() {
            return usaReserva;
        }
    }

    private final JdbcTemplate jdbc;
    private final ApiFootballProperties.Cota cota;
    private long ultimaChamadaNanos;
    private boolean houveChamada;

    public QuotaGuard(JdbcTemplate jdbc, ApiFootballProperties props) {
        this.jdbc = jdbc;
        this.cota = props.cota();
    }

    /** Requisições já feitas hoje (dia UTC). */
    @Override
    public int consumoHoje() {
        List<Integer> valor = jdbc.queryForList(
                "SELECT requisicoes FROM api_cota WHERE dia = ?", Integer.class, hoje());
        return valor.isEmpty() ? 0 : valor.getFirst();
    }

    /** Requisições por dia do plano. */
    @Override
    public int limiteDiario() {
        return cota.limiteDiario();
    }

    /** Requisições guardadas para os jobs críticos. */
    public int reserva() {
        return cota.reserva();
    }

    /** Requisições que ainda restam hoje (incluindo a reserva). */
    public int restantesHoje() {
        return Math.max(0, limiteDiario() - consumoHoje());
    }

    /** Se ainda há cota hoje para quem tem essa prioridade. */
    public boolean podeChamar(Prioridade prioridade) {
        return consumoHoje() < teto(prioridade);
    }

    /**
     * Reserva uma requisição: confere a cota, espera o intervalo mínimo desde a última chamada e conta a
     * nova chamada no dia. Chame imediatamente antes de cada requisição real.
     *
     * @throws CotaEsgotadaException se a cota do dia (descontada a reserva, para quem não é crítico) acabou
     */
    public synchronized void reservar(Prioridade prioridade) {
        int teto = teto(prioridade);
        if (teto <= 0 || consumoHoje() >= teto) {
            throw esgotada(prioridade);
        }
        esperarIntervalo();
        // Incremento atômico condicionado ao teto: vale mesmo com mais de uma instância rodando.
        List<Integer> novo = jdbc.queryForList("""
                INSERT INTO api_cota (dia, requisicoes) VALUES (?, 1)
                ON CONFLICT (dia) DO UPDATE SET requisicoes = api_cota.requisicoes + 1
                WHERE api_cota.requisicoes < ?
                RETURNING requisicoes
                """, Integer.class, hoje(), teto);
        if (novo.isEmpty()) {
            throw esgotada(prioridade);
        }
        ultimaChamadaNanos = System.nanoTime();
        houveChamada = true;
    }

    /**
     * Ajusta o contador pelo que a API informa como restante hoje (header
     * {@code x-ratelimit-requests-remaining}). Só aumenta o consumo: chamadas feitas fora do app
     * (scripts, outro ambiente) passam a contar.
     */
    public void registrarRestantes(int restantes) {
        int consumo = Math.max(0, limiteDiario() - restantes);
        jdbc.update("""
                INSERT INTO api_cota (dia, requisicoes) VALUES (?, ?)
                ON CONFLICT (dia) DO UPDATE SET requisicoes = GREATEST(api_cota.requisicoes, EXCLUDED.requisicoes)
                """, hoje(), consumo);
    }

    /** A API avisou que a cota do dia acabou: marca o dia como esgotado. */
    public void esgotarHoje() {
        registrarRestantes(0);
    }

    private int teto(Prioridade prioridade) {
        return prioridade.usaReserva() ? limiteDiario() : limiteDiario() - reserva();
    }

    private CotaEsgotadaException esgotada(Prioridade prioridade) {
        return new CotaEsgotadaException("Cota da API-Football atingida para " + prioridade + ": "
                + consumoHoje() + "/" + limiteDiario() + " requisições hoje (reserva de " + reserva() + ")");
    }

    private void esperarIntervalo() {
        Duration intervalo = cota.intervaloMinimo();
        if (!houveChamada || intervalo.isZero() || intervalo.isNegative()) {
            return;
        }
        long faltaNanos = intervalo.toNanos() - (System.nanoTime() - ultimaChamadaNanos);
        if (faltaNanos > 0) {
            log.debug("Aguardando {} ms (intervalo mínimo entre chamadas)", faltaNanos / 1_000_000);
            dormir(Duration.ofNanos(faltaNanos));
        }
    }

    static void dormir(Duration espera) {
        try {
            Thread.sleep(espera);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrompido aguardando a API-Football", e);
        }
    }

    private static LocalDate hoje() {
        return LocalDate.now(ZoneOffset.UTC);
    }
}
