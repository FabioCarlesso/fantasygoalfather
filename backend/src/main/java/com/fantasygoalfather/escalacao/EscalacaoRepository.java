package com.fantasygoalfather.escalacao;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EscalacaoRepository extends JpaRepository<Escalacao, Long> {

    Optional<Escalacao> findByTimeIdAndRodadaId(Long timeId, Long rodadaId);

    /** Última escalação do time na temporada antes da rodada {@code numero}. */
    @Query("""
            SELECT e FROM Escalacao e
            WHERE e.time.id = :timeId AND e.rodada.temporada.id = :temporadaId AND e.rodada.numero < :numero
            ORDER BY e.rodada.numero DESC LIMIT 1
            """)
    Optional<Escalacao> ultimaAntes(@Param("timeId") Long timeId, @Param("temporadaId") Long temporadaId,
            @Param("numero") int numero);
}
