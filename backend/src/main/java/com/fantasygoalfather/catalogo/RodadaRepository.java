package com.fantasygoalfather.catalogo;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RodadaRepository extends JpaRepository<Rodada, Long> {

    Page<Rodada> findByTemporada(Temporada temporada, Pageable pageable);

    Optional<Rodada> findByTemporadaAndNumero(Temporada temporada, Integer numero);

    /** Primeira rodada ainda não consolidada: é a rodada "atual" enquanto a temporada está em andamento. */
    Optional<Rodada> findFirstByTemporadaAndStatusNotOrderByNumeroAsc(Temporada temporada, StatusRodada status);

    Optional<Rodada> findFirstByTemporadaOrderByNumeroDesc(Temporada temporada);
}
