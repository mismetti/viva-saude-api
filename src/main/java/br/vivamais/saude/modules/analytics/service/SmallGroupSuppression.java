package br.vivamais.saude.modules.analytics.service;

import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.CountItem;
import br.vivamais.saude.modules.analytics.repository.AnalyticsQueries.Group;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Supressão de grupos pequenos (k-anonimato) para estatísticas de saúde.
 * <ul>
 *   <li><b>Pessoas, não registros:</b> o que decide é o número de pessoas distintas no grupo. Um paciente com
 *   15 consultas continua sendo uma pessoa só, e o grupo dele é ocultado.</li>
 *   <li><b>Primária:</b> grupo com 1 até k-1 pessoas sai com {@code count = null}. Zero é mostrado: não
 *   identifica ninguém.</li>
 *   <li><b>Complementar:</b> se numa distribuição só um grupo foi ocultado, o total publicado permitiria
 *   descobri-lo por subtração. Então o menor grupo visível também é ocultado.</li>
 * </ul>
 */
final class SmallGroupSuppression {

    private final int k;

    SmallGroupSuppression(int k) {
        this.k = k;
    }

    boolean tooSmall(long people) {
        return people > 0 && people < k;
    }

    /** Um número isolado (contagem de registros), ocultado se envolver poucas pessoas. */
    CountItem single(String label, Group g) {
        return tooSmall(g.people()) ? new CountItem(label, null, true) : new CountItem(label, g.records(), false);
    }

    /** Número de pessoas, ocultado se for pequeno. */
    CountItem people(String label, Group g) {
        return tooSmall(g.people()) ? new CountItem(label, null, true) : new CountItem(label, g.people(), false);
    }

    /** Distribuição de registros por grupo, com supressão primária e complementar. */
    List<CountItem> records(List<Group> groups) {
        return distribution(groups, false);
    }

    /** Distribuição de pessoas por grupo, com supressão primária e complementar. */
    List<CountItem> people(List<Group> groups) {
        return distribution(groups, true);
    }

    private List<CountItem> distribution(List<Group> groups, boolean countPeople) {
        boolean[] hidden = new boolean[groups.size()];
        for (int i = 0; i < groups.size(); i++) {
            hidden[i] = tooSmall(groups.get(i).people());
        }
        long hiddenCount = IntStream.range(0, hidden.length).filter(i -> hidden[i]).count();
        if (hiddenCount == 1) {
            IntStream.range(0, groups.size())
                    .filter(i -> !hidden[i] && groups.get(i).people() > 0)
                    .boxed()
                    .min(Comparator.comparingLong(i -> groups.get(i).people()))
                    .ifPresent(i -> hidden[i] = true);
        }
        List<CountItem> out = new ArrayList<>(groups.size());
        for (int i = 0; i < groups.size(); i++) {
            Group g = groups.get(i);
            out.add(hidden[i] ? new CountItem(g.label(), null, true)
                    : new CountItem(g.label(), countPeople ? g.people() : g.records(), false));
        }
        return out;
    }
}
