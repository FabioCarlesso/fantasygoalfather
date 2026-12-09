package com.fantasygoalfather.catalogo;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EsquemaRepository extends JpaRepository<Esquema, Integer> {

    List<Esquema> findAllByOrderByIdAsc();
}
