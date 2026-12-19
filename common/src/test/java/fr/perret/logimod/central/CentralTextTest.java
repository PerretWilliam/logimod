package fr.perret.logimod.central;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CentralTextTest {
    @Test
    void searchIgnoresAccentsAndOrder() {
        String name = CentralText.normalize("Épée en diamant");
        assertEquals("epee en diamant", name);
        assertTrue(CentralText.matches("", name, "minecraft"));
        assertTrue(CentralText.matches("diam epee", name, "minecraft"));
        assertFalse(CentralText.matches("epee fer", name, "minecraft"));
    }

    @Test
    void searchesTheModAfterAnAt() {
        assertTrue(CentralText.matches("@logi coffre", "coffre en fer", "logimod"));
        assertFalse(CentralText.matches("@mine", "coffre en fer", "logimod"));
    }

    @Test
    void amountsStayShort() {
        assertEquals("999", CentralText.amount(999));
        assertEquals("1k", CentralText.amount(1000));
        assertEquals("1.2k", CentralText.amount(1299));
        assertEquals("45k", CentralText.amount(45_900));
        assertEquals("999k", CentralText.amount(999_999));
        assertEquals("3.4M", CentralText.amount(3_400_000));
        assertEquals("9.2E", CentralText.amount(Long.MAX_VALUE));
    }
}
