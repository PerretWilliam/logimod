package fr.perret.logimod.material;

import java.util.OptionalInt;

/** Parses and formats {@code #RRGGBB} colors. Kept free of Minecraft types so it can be unit tested. */
public final class HexColor {
    private HexColor() {}

    public static OptionalInt parse(String value) {
        if (value.length() != 7 || value.charAt(0) != '#') {
            return OptionalInt.empty();
        }
        int rgb = 0;
        for (int i = 1; i < value.length(); i++) {
            int digit = Character.digit(value.charAt(i), 16);
            if (digit < 0) {
                return OptionalInt.empty();
            }
            rgb = rgb << 4 | digit;
        }
        return OptionalInt.of(rgb);
    }

    public static String format(int rgb) {
        return String.format("#%06X", rgb & 0xFFFFFF);
    }
}
