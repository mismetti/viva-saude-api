package br.vivamais.saude.modules.network.official;

import br.vivamais.saude.modules.network.entity.HealthUnitType;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Regras para transformar um estabelecimento do CNES numa unidade da Rede SUS:
 * quais tipos entram, em que categoria, e como mostrar nome, endereço, horário e serviços.
 */
public final class CnesMapping {

    private CnesMapping() {
    }

    /** Códigos de "tipo de unidade" do CNES que a Rede SUS mostra, e a categoria de cada um. */
    public static final Map<Integer, HealthUnitType> TYPES = Map.ofEntries(
            Map.entry(1, HealthUnitType.UBS),        // posto de saúde
            Map.entry(2, HealthUnitType.UBS),        // centro de saúde / unidade básica
            Map.entry(70, HealthUnitType.CAPS),      // centro de atenção psicossocial (AD e IJ pelo nome)
            Map.entry(73, HealthUnitType.UPA),       // pronto atendimento (UPA)
            Map.entry(20, HealthUnitType.UPA),       // pronto-socorro geral
            Map.entry(5, HealthUnitType.HOSPITAL),   // hospital geral
            Map.entry(7, HealthUnitType.HOSPITAL),   // hospital especializado
            Map.entry(15, HealthUnitType.HOSPITAL),  // unidade mista
            Map.entry(21, HealthUnitType.HOSPITAL),  // pronto-socorro especializado
            Map.entry(62, HealthUnitType.HOSPITAL)); // hospital-dia

    /** Esferas públicas: entram mesmo quando o CNES não marca "atendimento SUS" (acontece com CAPS municipais). */
    private static final Set<String> PUBLIC_SPHERES = Set.of("MUNICIPAL", "ESTADUAL", "FEDERAL", "DUPLA");

    private static final Pattern CAPS_AD = Pattern.compile("\\bAD\\b|ALCOOL|DROGA|CAPSAD");
    // "CAPS I" é porte (e não infantil); infantil aparece como CAPSi, IJ, INFANTIL ou INFANTO JUVENIL.
    private static final Pattern CAPS_IJ = Pattern.compile("INFANT|JUVENIL|\\bIJ\\b|\\bCAPSI\\b|CAPSIJ");

    /** Palavras que ficam em maiúsculas ao formatar nomes. */
    private static final Set<String> UPPER = Set.of(
            "UBS", "USF", "UAP", "US", "CAPS", "CAPSI", "CAPSAD", "AD", "IJ", "UPA", "SPA", "SUS", "PSF", "ESF", "CS",
            "II", "III", "IV", "VI", "VII", "VIII", "IX", "XI", "XII", "SAMU", "UTI", "IMIP", "HC", "UFPE", "CEO",
            "CEMPI", "CPTRA", "PA", "PS", "PE", "AMA", "UBSF", "NASF", "24H", "24HS");
    private static final Set<String> LOWER = Set.of("de", "da", "do", "das", "dos", "e", "em", "na", "no", "a", "o", "para");

    /** Fica na Rede SUS: tipo aceito, coordenadas válidas e atendimento público ou pelo SUS. */
    public static boolean accepts(CnesEstablishment e) {
        if (!TYPES.containsKey(e.typeCode())) {
            return false;
        }
        if (!hasValidLocation(e)) {
            return false;
        }
        return "SIM".equalsIgnoreCase(trim(e.susOutpatient()))
                || PUBLIC_SPHERES.contains(trim(e.administrativeSphere()).toUpperCase(Locale.ROOT));
    }

    static boolean hasValidLocation(CnesEstablishment e) {
        Double lat = e.latitude();
        Double lng = e.longitude();
        // Brasil: aproximadamente de 34°S a 6°N e de 74°O a 28°O. Zero significa "não informado".
        return lat != null && lng != null && lat != 0 && lng != 0
                && lat >= -34.5 && lat <= 6 && lng >= -74.5 && lng <= -28;
    }

    /** Raio e número de bairros que denunciam um ponto genérico (e não o endereço real). */
    static final double CLUSTER_RADIUS_METERS = 400;
    static final int CLUSTER_MIN_DISTRICTS = 6;

    /**
     * CNES das unidades com localização pouco confiável: num raio de 400 m há unidades de 6 ou mais bairros
     * diferentes, sinal de que foram gravadas num ponto genérico do município. Bairros vizinhos num centro
     * urbano denso não chegam a tanto nesse raio.
     */
    public static Set<Integer> approximateLocations(Collection<CnesEstablishment> units) {
        List<CnesEstablishment> list = units.stream().filter(CnesMapping::hasValidLocation).toList();
        Set<Integer> out = new HashSet<>();
        for (CnesEstablishment a : list) {
            Set<String> districts = new HashSet<>();
            for (CnesEstablishment b : list) {
                if (distanceMeters(a, b) <= CLUSTER_RADIUS_METERS) {
                    districts.add(plain(b.district()));
                }
            }
            if (districts.size() >= CLUSTER_MIN_DISTRICTS) {
                out.add(a.cnesCode());
            }
        }
        return out;
    }

    /** Distância aproximada (equirretangular), suficiente para algumas centenas de metros. */
    static double distanceMeters(CnesEstablishment a, CnesEstablishment b) {
        double lat = Math.toRadians((a.latitude() + b.latitude()) / 2);
        double dx = Math.toRadians(b.longitude() - a.longitude()) * Math.cos(lat);
        double dy = Math.toRadians(b.latitude() - a.latitude());
        return Math.sqrt(dx * dx + dy * dy) * 6_371_000;
    }

    public static HealthUnitType type(CnesEstablishment e) {
        HealthUnitType base = TYPES.get(e.typeCode());
        if (base != HealthUnitType.CAPS) {
            return base;
        }
        String n = plain(e.tradeName());
        if (CAPS_AD.matcher(n).find()) {
            return HealthUnitType.CAPS_AD;
        }
        if (CAPS_IJ.matcher(n).find()) {
            return HealthUnitType.CAPS_IJ;
        }
        return HealthUnitType.CAPS;
    }

    public static String name(CnesEstablishment e) {
        String raw = trim(e.tradeName());
        return truncate(raw.isEmpty() ? "Estabelecimento CNES " + cnes(e.cnesCode()) : titleCase(raw), 160);
    }

    public static String address(CnesEstablishment e) {
        StringBuilder sb = new StringBuilder(titleCase(trim(e.street())));
        String number = trim(e.number());
        if (!number.isEmpty()) {
            sb.append(", ").append(number.matches("(?i)S/?N|SN|0") ? "s/n" : number);
        }
        String district = trim(e.district());
        if (!district.isEmpty()) {
            sb.append(" – ").append(titleCase(district));
        }
        String out = sb.toString().trim();
        return truncate(out.isEmpty() ? "Endereço não informado no CNES" : out, 255);
    }

    public static Optional<String> phone(CnesEstablishment e) {
        String p = trim(e.phone());
        return p.replaceAll("\\D", "").length() < 8 ? Optional.empty() : Optional.of(truncate(p, 30));
    }

    /** Turno de atendimento informado ao CNES, em linguagem simples. */
    public static Optional<String> openingHours(CnesEstablishment e) {
        String text = switch (trim(e.shiftCode())) {
            case "01" -> "Somente pela manhã";
            case "02" -> "Somente à tarde";
            case "03" -> "Manhã e tarde";
            case "04" -> "Manhã, tarde e noite";
            case "05" -> "Manhã e noite";
            case "06" -> "24 horas, todos os dias";
            default -> {
                String d = trim(e.shiftDescription());
                yield d.isEmpty() ? null : sentenceCase(d);
            }
        };
        return Optional.ofNullable(text).map(t -> truncate(t, 120));
    }

    /** Só o que o CNES informa; nada é deduzido além disso. */
    public static List<String> services(CnesEstablishment e, HealthUnitType type) {
        List<String> s = new ArrayList<>();
        switch (type) {
            case UBS -> s.add("Atenção básica");
            case CAPS -> s.add("Saúde mental");
            case CAPS_AD -> s.add("Saúde mental: álcool e outras drogas");
            case CAPS_IJ -> s.add("Saúde mental infantojuvenil");
            case UPA -> s.add("Urgência e emergência");
            case HOSPITAL -> { }
        }
        if ("06".equals(trim(e.shiftCode()))) {
            s.add("Atendimento 24 horas");
        }
        if (e.inpatientCare()) {
            s.add("Internação");
        }
        if (e.surgicalCenter()) {
            s.add("Centro cirúrgico");
        }
        if (e.obstetricCenter()) {
            s.add("Centro obstétrico");
        }
        if (e.neonatalCenter()) {
            s.add("UTI neonatal ou centro neonatal");
        }
        return s;
    }

    public static String cnes(int code) {
        return String.format("%07d", code);
    }

    /** "US 119 CAPS INFANTIL MARCELA LUCENA" → "US 119 CAPS Infantil Marcela Lucena". */
    static String titleCase(String s) {
        String[] words = trim(s).toLowerCase(Locale.ROOT).split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (w.isEmpty()) {
                continue;
            }
            String upper = w.toUpperCase(Locale.ROOT);
            if (UPPER.contains(plain(upper)) || w.matches(".*\\d.*")) {
                sb.append(upper);
            } else if (i > 0 && LOWER.contains(w)) {
                sb.append(w);
            } else {
                sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
            sb.append(' ');
        }
        return sb.toString().trim();
    }

    static String sentenceCase(String s) {
        String lower = trim(s).toLowerCase(Locale.ROOT);
        return lower.isEmpty() ? lower : Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    /** Maiúsculas sem acento, para comparar nomes. */
    static String plain(String s) {
        return Normalizer.normalize(trim(s), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT);
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max).trim();
    }
}
