package com.exotico.picos;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;

public final class Voz {
    private Voz() {}

    /** Palabras que NO son objetos: las maneja el servidor. */
    public static final Set<String> ESTRUCTURAS = Set.of("aldea", "nether", "mansion", "piramide", "iglu");

    public static String normalize(String s) {
        String n = Normalizer.normalize(s.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "");
    }
}
