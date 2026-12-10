package com.fantasygoalfather.mercado;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AtletaRodadaRepository extends JpaRepository<AtletaRodada, Long> {

    Optional<AtletaRodada> findByAtletaIdAndRodadaId(Long atletaId, Long rodadaId);

    long countByRodadaId(Long rodadaId);
}
