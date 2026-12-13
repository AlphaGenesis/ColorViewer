package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FamilyTest {
	@Test
	void familiesAndRanks() {
		assertEquals(new Family("Blue", 1), Family.of("0000FF"));
		assertEquals(new Family("Blue", 1), Family.of("00FFFF"));
		assertEquals(new Family("Green", 1), Family.of("00FF00"));
		assertEquals(new Family("Red", 2), Family.of("FF0000"));
		assertEquals(new Family("Yellow", 2), Family.of("FFFF00"));
		assertEquals(new Family("Orange", 2), Family.of("FF9300"));
		assertEquals(new Family("Brown", 2), Family.of("664C33"));
		assertEquals(new Family("Black", 3), Family.of("000000"));
		assertEquals(new Family("Gray", 3), Family.of("808080"));
		assertEquals(new Family("White", 3), Family.of("FFFFFF"));
		assertEquals(new Family("Purple", 4), Family.of("7F3FB2"));
		assertEquals(new Family("Pink", 4), Family.of("FF00FF"));
	}
}
