package br.vivamais.saude.modules.healthrecord.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Dados comuns já validados para criar um registro. Origem, autor e verificação são definidos no servidor. */
public record RecordInit(UUID patientId, String title, String notes, LocalDate eventDate, DatePrecision eventDatePrecision,
                         Instant recordedAt, UUID recordedBy, RecordSource source, String informationSource,
                         VerificationStatus verificationStatus, UUID healthUnitId, UUID encounterId) {
}
