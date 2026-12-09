package com.fantasygoalfather.catalogo;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AtletaRepository extends JpaRepository<Atleta, Long>, JpaSpecificationExecutor<Atleta> {

    /** Carrega posição e clube junto, evitando N+1 na listagem. */
    @Override
    @EntityGraph(attributePaths = {"posicao", "clube"})
    Page<Atleta> findAll(Specification<Atleta> spec, Pageable pageable);
}
