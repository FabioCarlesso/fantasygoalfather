package com.fantasygoalfather.regras;

import com.fantasygoalfather.catalogo.Temporada;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegraScoutRepository extends JpaRepository<RegraScout, Long> {

    List<RegraScout> findByTemporadaOrderByOrdemAsc(Temporada temporada);

    Optional<RegraScout> findByTemporadaAndCodigo(Temporada temporada, String codigo);
}
