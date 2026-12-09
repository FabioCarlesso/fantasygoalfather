package com.fantasygoalfather.conta;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConviteRepository extends JpaRepository<Convite, Long> {

    boolean existsByEmail(String email);

    @EntityGraph(attributePaths = "criadoPor")
    List<Convite> findAllByOrderByCriadoEmDesc();
}
