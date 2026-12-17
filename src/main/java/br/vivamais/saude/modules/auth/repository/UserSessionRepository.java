package br.vivamais.saude.modules.auth.repository;

import br.vivamais.saude.modules.auth.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

    /** Consulta feita a cada requisição autenticada (validação do claim {@code sid}). */
    @Query("""
            select count(s) > 0 from UserSession s
            where s.id = :id and s.userId = :userId and s.revokedAt is null and s.expiresAt > :now""")
    boolean isActive(@Param("id") UUID id, @Param("userId") UUID userId, @Param("now") Instant now);

    @Modifying
    @Query("""
            update UserSession s set s.revokedAt = :now, s.revokedReason = :reason
            where s.userId = :userId and s.revokedAt is null and (:keep is null or s.id <> :keep)""")
    int revokeAllOfUser(@Param("userId") UUID userId, @Param("now") Instant now, @Param("reason") String reason,
                        @Param("keep") UUID keepSessionId);

    @Modifying
    @Query("delete from UserSession s where s.expiresAt < :before or (s.revokedAt is not null and s.revokedAt < :before)")
    int deleteFinishedBefore(@Param("before") Instant before);
}
