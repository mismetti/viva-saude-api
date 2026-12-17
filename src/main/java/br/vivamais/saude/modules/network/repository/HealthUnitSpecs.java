package br.vivamais.saude.modules.network.repository;

import br.vivamais.saude.modules.network.entity.HealthUnit;
import br.vivamais.saude.modules.network.entity.HealthUnitSource;
import br.vivamais.saude.modules.network.entity.HealthUnitType;
import br.vivamais.saude.shared.persistence.LikePatterns;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Filtro do catálogo de unidades. Parâmetros nulos ou vazios são ignorados. */
public final class HealthUnitSpecs {

    private HealthUnitSpecs() {
    }

    private static final String ACCENTED = "áàâãäéèêëíìîïóòôõöúùûüç";
    private static final String PLAIN = "aaaaaeeeeiiiiooooouuuuc";

    static String stripAccents(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    public static Specification<HealthUnit> filter(String name, String municipality, Integer municipalityCode,
                                                   HealthUnitType type, boolean includeDemo) {
        return (root, _, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(root.<Boolean>get("active")));
            if (name != null && !name.isBlank()) {
                // Sem acento dos dois lados: o CNES grava "Sao", a pessoa digita "São".
                var plainName = cb.function("translate", String.class, cb.lower(root.<String>get("name")),
                        cb.literal(ACCENTED), cb.literal(PLAIN));
                predicates.add(cb.like(plainName, LikePatterns.contains(stripAccents(name)), LikePatterns.ESCAPE));
            }
            if (municipality != null && !municipality.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.<String>get("municipality")), municipality.trim().toLowerCase(Locale.ROOT)));
            }
            if (municipalityCode != null) {
                predicates.add(cb.equal(root.get("municipalityCode"), municipalityCode));
            }
            if (!includeDemo) {
                predicates.add(cb.notEqual(root.get("source"), HealthUnitSource.DEMONSTRACAO));
            }
            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
