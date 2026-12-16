package fr.perret.logimod.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class HexColorTest {
    @Test
    void parsesRrggbb() {
        assertEquals(OptionalInt.of(0xD8D8D8), HexColor.parse("#D8D8D8"));
        assertEquals(OptionalInt.of(0x4aedd9), HexColor.parse("#4aedd9"));
    }

    @Test
    void rejectsMalformedValues() {
        for (String value : new String[] {"", "D8D8D8", "#D8D8D", "#D8D8D8FF", "#GGGGGG", "#-12345"}) {
            assertTrue(HexColor.parse(value).isEmpty(), value);
        }
    }

    @Test
    void formatRoundTrips() {
        assertEquals("#04AB0F", HexColor.format(0x04AB0F));
        assertEquals(OptionalInt.of(0x04AB0F), HexColor.parse(HexColor.format(0x04AB0F)));
    }
}
