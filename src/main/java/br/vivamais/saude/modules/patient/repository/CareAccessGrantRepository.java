package br.vivamais.saude.modules.patient.repository;

import br.vivamais.saude.modules.patient.entity.CareAccessGrant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareAccessGrantRepository extends JpaRepository<CareAccessGrant, UUID> {

    @Query("""
            select count(g) > 0 from CareAccessGrant g
            where g.patientId = :patientId and g.professionalId = :professionalId
              and g.revokedAt is null and (g.expiresAt is null or g.expiresAt > :now)""")
    boolean hasActiveGrant(@Param("professionalId") UUID professionalId, @Param("patientId") UUID patientId,
                           @Param("now") Instant now);

    @Query("select g from CareAccessGrant g where g.patientId = :patientId and g.professionalId = :professionalId and g.revokedAt is null")
    Optional<CareAccessGrant> findOpen(@Param("patientId") UUID patientId, @Param("professionalId") UUID professionalId);

    @Query("""
            select g from CareAccessGrant g
            where g.professionalId = :professionalId and g.revokedAt is null and (g.expiresAt is null or g.expiresAt > :now)
            order by g.grantedAt desc""")
    List<CareAccessGrant> findActiveByProfessional(@Param("professionalId") UUID professionalId, @Param("now") Instant now);

    List<CareAccessGrant> findByPatientIdOrderByGrantedAtDesc(UUID patientId);

    @Query("""
            select g from CareAccessGrant g
            where g.patientId in :patientIds and g.revokedAt is null and (g.expiresAt is null or g.expiresAt > :now)
            order by g.grantedAt asc""")
    List<CareAccessGrant> findActiveByPatients(@Param("patientIds") Collection<UUID> patientIds, @Param("now") Instant now);

    /** Quantos pacientes cada profissional atende hoje: [professionalId, total]. */
    @Query("""
            select g.professionalId, count(distinct g.patientId) from CareAccessGrant g
            where g.revokedAt is null and (g.expiresAt is null or g.expiresAt > :now)
            group by g.professionalId""")
    List<Object[]> countActivePatientsByProfessional(@Param("now") Instant now);
}
