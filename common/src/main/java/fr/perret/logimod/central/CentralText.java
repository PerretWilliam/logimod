package fr.perret.logimod.central;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Search and amounts of the terminal. Free of Minecraft types so it can be unit tested. */
public final class CentralText {
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final String UNITS = "kMGTPE";

    private CentralText() {}

    /** Lower case, without accents. */
    public static String normalize(String text) {
        return ACCENTS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD))
                .replaceAll("")
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Whether an item matches every word of a search: a part of its name or, after {@code @}, of the id of its mod.
     *
     * @param search normalized
     * @param name normalized
     */
    public static boolean matches(String search, String name, String mod) {
        for (String word : search.trim().split("\\s+")) {
            if (!(word.startsWith("@") ? mod.contains(word.substring(1)) : name.contains(word))) {
                return false;
            }
        }
        return true;
    }

    /** At most four characters, rounded down: 999, 1.2k, 45k, 3.4M. */
    public static String amount(long count) {
        if (count < 1000) {
            return Long.toString(count);
        }
        int unit = -1;
        long tenths = count * 10 < 0 ? count / 1000 * 10 : count * 10;
        if (count * 10 < 0) {
            unit++;
        }
        while (tenths >= 10_000) {
            tenths /= 1000;
            unit++;
        }
        boolean decimal = tenths < 100 && tenths % 10 != 0;
        return tenths / 10 + (decimal ? "." + tenths % 10 : "") + UNITS.charAt(unit);
    }
}
