package com.fantasygoalfather.ingestao.cartola;

import com.fantasygoalfather.catalogo.Atleta;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Consultas ao catálogo usadas só pelo vínculo com o Cartola. */
interface CatalogoCartolaConsultas extends Repository<Atleta, Long> {

    /** Atletas que estão em algum clube, com posição e clube carregados. */
    @Query("select a from Atleta a join fetch a.posicao join fetch a.clube order by a.id")
    List<Atleta> atletasComClube();
}
