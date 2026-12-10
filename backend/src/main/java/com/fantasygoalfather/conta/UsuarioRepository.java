package com.fantasygoalfather.conta;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByEmail(String email);

    Optional<Usuario> findByLogin(String login);

    /** Com lock de escrita: tentativas de login simultâneas contam as falhas uma de cada vez. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.login = :login")
    Optional<Usuario> travarPorLogin(String login);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.email = :email")
    Optional<Usuario> travarPorEmail(String email);

    boolean existsByPapel(Papel papel);

    boolean existsByEmail(String email);

    boolean existsByLogin(String login);

    long countByPapelAndAtivoTrue(Papel papel);

    List<Usuario> findAllByOrderByNomeAsc();
}
