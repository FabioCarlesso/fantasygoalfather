package com.fantasygoalfather.liga;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LigaRepository extends JpaRepository<Liga, Long> {

    Optional<Liga> findByConviteHash(String conviteHash);

    List<Liga> findAllByOrderByIdAsc();

    /** Ligas de que o usuário é membro, da mais antiga para a mais nova. */
    @Query(value = """
            SELECT l.* FROM liga l JOIN liga_membro m ON m.liga_id = l.id
            WHERE m.usuario_id = :usuario ORDER BY l.id
            """, nativeQuery = true)
    List<Liga> doUsuario(@Param("usuario") Long usuarioId);
}
