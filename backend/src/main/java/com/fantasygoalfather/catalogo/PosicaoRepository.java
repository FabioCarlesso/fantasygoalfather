package com.fantasygoalfather.catalogo;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PosicaoRepository extends JpaRepository<Posicao, Integer> {

    Optional<Posicao> findByCodigo(String codigo);
}
