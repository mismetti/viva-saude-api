package br.vivamais.saude.shared.validation;

import java.util.regex.Pattern;

/** Utilitários de CPF: validação dos dígitos verificadores, normalização e máscara para exibição. */
public final class Cpfs {

    /** Aceita "52998224725" ou "529.982.247-25". */
    private static final Pattern FORMAT = Pattern.compile("\\d{3}\\.?\\d{3}\\.?\\d{3}-?\\d{2}");

    private Cpfs() {
    }

    /** Só dígitos; {@code null} continua {@code null}. */
    public static String normalize(String raw) {
        return raw == null ? null : raw.replaceAll("\\D", "");
    }

    public static boolean isValid(String raw) {
        if (raw == null || !FORMAT.matcher(raw.trim()).matches()) {
            return false;
        }
        String d = normalize(raw);
        if (d.chars().distinct().count() == 1) {
            return false; // 000.000.000-00, 111.111.111-11...
        }
        return checkDigit(d, 9) == d.charAt(9) - '0' && checkDigit(d, 10) == d.charAt(10) - '0';
    }

    private static int checkDigit(String digits, int length) {
        int sum = 0;
        for (int i = 0; i < length; i++) {
            sum += (digits.charAt(i) - '0') * (length + 1 - i);
        }
        int r = (sum * 10) % 11;
        return r == 10 ? 0 : r;
    }

    /** "52998224725" → "***.982.247-**". Nunca devolva o CPF completo pela API. */
    public static String mask(String cpf) {
        String d = normalize(cpf);
        if (d == null || d.length() != 11) {
            return null;
        }
        return "***." + d.substring(3, 6) + "." + d.substring(6, 9) + "-**";
    }
}
