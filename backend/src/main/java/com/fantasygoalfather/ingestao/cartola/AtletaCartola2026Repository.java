package com.fantasygoalfather.ingestao.cartola;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AtletaCartola2026Repository extends JpaRepository<AtletaCartola2026, Long> {

    /** Todos os atletas do arquivo com posição e atleta vinculado carregados, ordenados pelo ID do Cartola. */
    @EntityGraph(attributePaths = {"posicao", "atleta"})
    List<AtletaCartola2026> findAllByOrderByCartolaIdAsc();

    Optional<AtletaCartola2026> findByAtletaId(Long atletaId);
}
