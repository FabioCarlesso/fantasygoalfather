package com.fantasygoalfather.catalogo;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PartidaRepository extends JpaRepository<Partida, Long> {

    @EntityGraph(attributePaths = {"clubeCasa", "clubeVisitante"})
    Page<Partida> findByRodada(Rodada rodada, Pageable pageable);

    /**
     * Partida com a linha travada até o fim da transação: a sincronização e uma edição do ADMIN ao mesmo tempo não
     * se sobrescrevem.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Partida p WHERE p.id = :id")
    Optional<Partida> travar(@Param("id") Long id);
}
