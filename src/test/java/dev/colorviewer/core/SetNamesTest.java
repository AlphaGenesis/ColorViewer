package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class SetNamesTest {
	/** Pale ice down to grey stone: an icy mountain; the other way up it is not. */
	@Test
	void namedFromItsTopToItsBottom() {
		assertTrue(SetNames.of(List.of("9FE8DC", "EDEDED", "A0A0A0", "5C5C5C")).contains("Icy Mountain"));
		assertFalse(SetNames.of(List.of("5C5C5C", "A0A0A0", "EDEDED", "9FE8DC")).contains("Icy Mountain"));
		assertTrue(SetNames.of(List.of("F07818", "B03010", "101010")).contains("Molten Abyss"));
		assertTrue(SetNames.of(List.of("20A030")).contains("Verdant Jungle"));
	}

	/** Any colours give several names, none twice, none "Jade Jade", short enough for their field. */
	@Test
	void everyColourHasNames() {
		for (int top = 0; top < 0x1000000; top += 0x171717) for (int bottom = 0; bottom < 0x1000000; bottom += 0x2B1D33) {
			List<String> names = SetNames.of(List.of(String.format("%06X", top), String.format("%06X", bottom)));
			assertTrue(names.size() >= 100, names.size() + " names: " + names);
			assertEquals(names.size(), new HashSet<>(names).size(), names::toString);
			for (String n : names) {
				assertTrue(n.length() <= 24, n);
				String[] w = n.split(" ", 2);
				assertNotEquals(w[0], w[1]);
			}
		}
	}
}
