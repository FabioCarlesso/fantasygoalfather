package com.fantasygoalfather.catalogo;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TemporadaRepository extends JpaRepository<Temporada, Long> {

    Optional<Temporada> findByAtualTrue();

    Optional<Temporada> findByAno(Integer ano);
}
