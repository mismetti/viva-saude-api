package br.vivamais.saude.modules.network.repository;

import br.vivamais.saude.modules.network.entity.HealthUnit;
import br.vivamais.saude.modules.network.entity.HealthUnitType;
import br.vivamais.saude.shared.persistence.LikePatterns;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Filtro do catálogo de unidades. Parâmetros nulos ou vazios são ignorados. */
public final class HealthUnitSpecs {

    private HealthUnitSpecs() {
    }

    public static Specification<HealthUnit> filter(String name, String municipality, HealthUnitType type) {
        return (root, _, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(root.<Boolean>get("active")));
            if (name != null && !name.isBlank()) {
                predicates.add(cb.like(cb.lower(root.<String>get("name")), LikePatterns.contains(name), LikePatterns.ESCAPE));
            }
            if (municipality != null && !municipality.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.<String>get("municipality")), municipality.trim().toLowerCase(Locale.ROOT)));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
