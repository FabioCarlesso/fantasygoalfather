package com.fantasygoalfather.conta;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    Optional<Usuario> findByLogin(String login);

    boolean existsByEmail(String email);

    boolean existsByLogin(String login);

    long countByPapelAndAtivoTrue(Papel papel);

    List<Usuario> findAllByOrderByNomeAsc();
}
