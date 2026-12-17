package br.vivamais.saude.modules.analytics.service;

import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.CountItem;
import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.UserIndicatorsResponse;
import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.repository.UserRepository;
import br.vivamais.saude.shared.config.AppProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Indicadores administrativos agregados, com supressão de grupos pequenos (k-anonimato). */
@Service
public class IndicatorService {

    private final UserRepository users;
    private final Clock clock;
    private final int minGroupSize;

    public IndicatorService(UserRepository users, Clock clock, AppProperties props) {
        this.users = users;
        this.clock = clock;
        this.minGroupSize = props.privacy().minGroupSize();
    }

    @Transactional(readOnly = true)
    public UserIndicatorsResponse userIndicators() {
        Map<Role, Long> byRole = new EnumMap<>(Role.class);
        for (Object[] row : users.countActiveByRole()) {
            byRole.put((Role) row[0], (Long) row[1]);
        }
        Instant now = clock.instant();
        List<CountItem> items = Arrays.stream(Role.values())
                .map(r -> item(r.name(), byRole.getOrDefault(r, 0L))).toList();
        CountItem recent = item("NEW_ACCOUNTS_30D", users.countByCreatedAtAfter(now.minus(Duration.ofDays(30))));
        return new UserIndicatorsResponse(items, recent, minGroupSize, now);
    }

    private CountItem item(String group, long count) {
        // Zero não identifica ninguém; de 1 até o limite, o número é ocultado.
        boolean suppress = count > 0 && count < minGroupSize;
        return new CountItem(group, suppress ? null : count, suppress);
    }
}
