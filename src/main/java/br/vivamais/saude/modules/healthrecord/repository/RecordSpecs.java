package br.vivamais.saude.modules.healthrecord.repository;

import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordData;
import br.vivamais.saude.shared.persistence.LikePatterns;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Filtros do prontuário. O paciente é obrigatório, excluídos nunca aparecem e filtros nulos são ignorados. */
public final class RecordSpecs {

    private RecordSpecs() {
    }

    public static <T extends RecordData> Specification<T> filter(UUID patientId, RecordFilter f) {
        return (root, _, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("patientId"), patientId));
            p.add(cb.isNull(root.get("deletedAt")));
            if (f.from() != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("eventDate"), f.from()));
            }
            if (f.to() != null) {
                p.add(cb.lessThanOrEqualTo(root.get("eventDate"), f.to()));
            }
            if (f.source() != null) {
                p.add(cb.equal(root.get("source"), f.source()));
            }
            if (f.verification() != null) {
                p.add(cb.equal(root.get("verificationStatus"), f.verification()));
            }
            if (f.healthUnitId() != null) {
                p.add(cb.equal(root.get("healthUnitId"), f.healthUnitId()));
            }
            if (f.encounterId() != null) {
                p.add(cb.equal(root.get("encounterId"), f.encounterId()));
            }
            if (f.q() != null && !f.q().isBlank()) {
                p.add(cb.like(cb.lower(root.get("title")), LikePatterns.contains(f.q()), LikePatterns.ESCAPE));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }

    public static <T extends RecordData> Specification<T> categories(Collection<RecordCategory> categories) {
        return (root, _, cb) -> categories == null || categories.isEmpty() ? cb.conjunction()
                : root.get("category").in(categories);
    }

    /** Igualdade em um campo da categoria; valor nulo não filtra. */
    public static <T extends RecordData> Specification<T> equal(String attribute, Object value) {
        return (root, _, cb) -> value == null ? cb.conjunction() : cb.equal(root.get(attribute), value);
    }
}
