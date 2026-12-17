package br.vivamais.saude.modules.patient.repository;

import br.vivamais.saude.modules.patient.entity.PatientProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PatientProfileRepository extends JpaRepository<PatientProfile, UUID> {
}
