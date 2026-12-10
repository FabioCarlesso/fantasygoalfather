package com.fantasygoalfather.conta;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface TokenAcessoRepository extends JpaRepository<TokenAcesso, Long> {

    @EntityGraph(attributePaths = "usuario")
    Optional<TokenAcesso> findByHash(String hash);

    /** Remove os links ainda não usados de um usuário (ao gerar um novo, os anteriores deixam de valer). */
    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("delete from TokenAcesso t where t.usuario = :usuario and t.usadoEm is null")
    int apagarPendentes(Usuario usuario);
}
