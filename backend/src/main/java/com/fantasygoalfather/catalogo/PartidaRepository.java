package com.fantasygoalfather.catalogo;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PartidaRepository extends JpaRepository<Partida, Long> {

    @EntityGraph(attributePaths = {"clubeCasa", "clubeVisitante"})
    Page<Partida> findByRodada(Rodada rodada, Pageable pageable);
}
