package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.catalogo.CatalogoService;
import com.fantasygoalfather.catalogo.Rodada;
import com.fantasygoalfather.catalogo.Temporada;
import com.fantasygoalfather.escalacao.EscalacaoDtos.SalvarTimeRequest;
import com.fantasygoalfather.escalacao.EscalacaoDtos.TimeDto;
import com.fantasygoalfather.regras.ConfigJogo;
import com.fantasygoalfather.regras.ConfigJogoRepository;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Time do participante (nome e escudo) e o patrimônio. */
@Service
@Transactional(readOnly = true)
public class TimeService {

    private final TimeRepository times;
    private final CatalogoService catalogo;
    private final ConfigJogoRepository configs;
    private final ConsultasEscalacao consultas;
    private final Clock relogio;

    public TimeService(TimeRepository times, CatalogoService catalogo, ConfigJogoRepository configs,
            ConsultasEscalacao consultas, Clock relogio) {
        this.times = times;
        this.catalogo = catalogo;
        this.configs = configs;
        this.consultas = consultas;
        this.relogio = relogio;
    }

    /** Resultado de {@link #salvar}: o time e se ele acabou de ser criado. */
    public record TimeSalvo(TimeDto time, boolean criado) {
    }

    public TimeDto meu(Long usuarioId, Integer ano) {
        return dto(times.findByUsuarioId(usuarioId).orElseThrow(EscalacaoException::semTime), ano);
    }

    public TimeDto buscar(Long id, Integer ano) {
        Time time = times.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Time " + id + " não encontrado"));
        return dto(time, ano);
    }

    /** Cria o time do usuário ou edita nome e escudo. O nome é único na liga (sem diferenciar maiúsculas). */
    @Transactional
    public TimeSalvo salvar(Long usuarioId, SalvarTimeRequest request) {
        String nome = request.nome().strip();
        String escudo = request.escudo() == null || request.escudo().isBlank() ? null : request.escudo().strip();
        Time time = times.travarPorUsuario(usuarioId).orElse(null);
        if (times.nomeEmUso(nome, time == null ? null : time.getId())) {
            throw EscalacaoException.nomeEmUso(nome);
        }
        boolean criado = time == null;
        if (criado) {
            time = times.save(new Time(usuarioId, nome, escudo, OffsetDateTime.now(relogio)));
        } else {
            time.editar(nome, escudo);
        }
        times.flush();
        return new TimeSalvo(dto(time, null), criado);
    }

    /**
     * Patrimônio do time para escalar na rodada: o gravado na última rodada consolidada antes dela, na mesma
     * temporada, ou as cartoletas iniciais da temporada.
     */
    BigDecimal patrimonioAntes(Time time, Rodada rodada) {
        Temporada temporada = rodada.getTemporada();
        return consultas.patrimonioAntes(time.getId(), temporada.getId(), rodada.getNumero())
                .orElseGet(() -> config(temporada).getCartoletasIniciais());
    }

    ConfigJogo config(Temporada temporada) {
        return configs.findById(temporada.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException(
                        "Temporada " + temporada.getAno() + " sem configuração do jogo"));
    }

    private TimeDto dto(Time time, Integer ano) {
        Temporada temporada = catalogo.temporada(ano);
        BigDecimal patrimonio = consultas.patrimonioAntes(time.getId(), temporada.getId(), Integer.MAX_VALUE)
                .orElseGet(() -> config(temporada).getCartoletasIniciais());
        return new TimeDto(time.getId(), time.getNome(), time.getEscudo(), temporada.getAno(), patrimonio);
    }
}
