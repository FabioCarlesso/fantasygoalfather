package com.fantasygoalfather.catalogo;

import com.fantasygoalfather.catalogo.MapeamentoExterno.Entidade;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Provedor;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MapeamentoExternoRepository extends JpaRepository<MapeamentoExterno, Long> {

    Optional<MapeamentoExterno> findByEntidadeAndProvedorAndIdExterno(
            Entidade entidade, Provedor provedor, String idExterno);

    Optional<MapeamentoExterno> findByEntidadeAndProvedorAndIdInterno(
            Entidade entidade, Provedor provedor, Long idInterno);
}
