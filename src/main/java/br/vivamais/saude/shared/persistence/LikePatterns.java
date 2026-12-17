package br.vivamais.saude.shared.persistence;

import java.util.Locale;

/** Padrões de busca "contém" sem que % e _ digitados pelo usuário virem curingas. */
public final class LikePatterns {

    public static final char ESCAPE = '\\';

    private LikePatterns() {
    }

    public static String contains(String text) {
        String s = text.trim().toLowerCase(Locale.ROOT);
        return "%" + s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
