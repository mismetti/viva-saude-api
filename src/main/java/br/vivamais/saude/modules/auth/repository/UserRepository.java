package br.vivamais.saude.modules.auth.repository;

import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** Usa o índice único em lower(email). */
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmailIgnoreCase(@Param("email") String email);

    @Query("select count(u) > 0 from User u where lower(u.email) = lower(:email)")
    boolean existsByEmailIgnoreCase(@Param("email") String email);

    boolean existsByCpf(String cpf);

    /**
     * Conta uma tentativa de login errada de forma atômica (sem perder contagens em requisições paralelas).
     * Ao atingir o limite, bloqueia até {@code lockUntil} e zera o contador.
     */
    @Modifying
    @Transactional
    @Query("""
            update User u set
              u.lockedUntil = case when u.failedLoginAttempts + 1 >= :max then :lockUntil else u.lockedUntil end,
              u.failedLoginAttempts = case when u.failedLoginAttempts + 1 >= :max then 0 else u.failedLoginAttempts + 1 end
            where u.id = :id""")
    int registerFailedLogin(@Param("id") UUID id, @Param("max") int max, @Param("lockUntil") Instant lockUntil);

    /** Busca administrativa. {@code search} compara com nome ou e-mail, sem diferenciar maiúsculas. */
    @Query("""
            select u from User u
            where (:role is null or u.role = :role)
              and (:active is null or u.active = :active)
              and (:search is null or lower(u.fullName) like :search or lower(u.email) like :search)""")
    Page<User> search(@Param("search") String search, @Param("role") Role role, @Param("active") Boolean active,
                      Pageable pageable);

    @Query("select u.role, count(u) from User u where u.active = true group by u.role")
    List<Object[]> countActiveByRole();

    long countByCreatedAtAfter(Instant since);

    List<User> findByRoleAndActiveTrueOrderByFullNameAsc(Role role);
}
