package com.fantasygoalfather.liga;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LigaRepository extends JpaRepository<Liga, Long> {

    Optional<Liga> findByConviteHash(String conviteHash);

    /** A liga com o registro travado até o fim da transação: serializa a entrada nas vagas do mata-mata. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Liga l WHERE l.id = :id")
    Optional<Liga> travar(@Param("id") Long id);

    List<Liga> findAllByOrderByIdAsc();

    /** Ligas de que o usuário é membro, da mais antiga para a mais nova. */
    @Query(value = """
            SELECT l.* FROM liga l JOIN liga_membro m ON m.liga_id = l.id
            WHERE m.usuario_id = :usuario ORDER BY l.id
            """, nativeQuery = true)
    List<Liga> doUsuario(@Param("usuario") Long usuarioId);
}
