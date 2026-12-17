package br.vivamais.saude.modules.auth.repository;

import br.vivamais.saude.modules.auth.entity.RefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    /** Trava a linha: duas renovações simultâneas com o mesmo token não geram dois tokens válidos. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshToken t where t.tokenHash = :hash")
    Optional<RefreshToken> findByHashForUpdate(@Param("hash") String hash);

    @Query("select t from RefreshToken t where t.tokenHash = :hash")
    Optional<RefreshToken> findByHash(@Param("hash") String hash);
}
