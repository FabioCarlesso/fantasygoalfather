package com.fantasygoalfather.escalacao;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TimeRepository extends JpaRepository<Time, Long> {

    Optional<Time> findByUsuarioId(Long usuarioId);

    /** Time do usuário com a linha travada até o fim da transação: serializa dois salvamentos simultâneos. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Time t WHERE t.usuarioId = :usuarioId")
    Optional<Time> travarPorUsuario(@Param("usuarioId") Long usuarioId);

    @Query("SELECT COUNT(t) > 0 FROM Time t WHERE lower(t.nome) = lower(:nome) AND (:id IS NULL OR t.id <> :id)")
    boolean nomeEmUso(@Param("nome") String nome, @Param("id") Long ignorarId);
}
