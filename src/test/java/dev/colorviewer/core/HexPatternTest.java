package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HexPatternTest {
	@Test
	void patterns() {
		assertEquals("paired", HexPattern.of("AABBCC"));
		assertEquals("repeating", HexPattern.of("12A12A"));
		assertEquals("palindrome", HexPattern.of("12AA21"));
		assertEquals("AxBxCx", HexPattern.of("A1A2A3"));
		assertEquals("quad", HexPattern.of("555586"));
		assertEquals("quint", HexPattern.of("1EEEEE"));
		assertEquals("FACADE", HexPattern.of("FACADE"));
		assertEquals("BEEF", HexPattern.of("12BEEF"));
		assertNull(HexPattern.of("123456"));
	}

	@Test
	void allPatternsNotJustTheFirst() {
		assertEquals(java.util.Set.of("paired", "repeating", "palindrome", "axbxcx", "sextuple"), HexPattern.all("555555"));
		assertEquals(java.util.Set.of("quad"), HexPattern.all("555586"));
		assertEquals(java.util.Set.of("word"), HexPattern.all("12BEEF"));
		assertEquals(java.util.Set.of("word"), HexPattern.all("D3CAD3")); // a fake word counts
		assertEquals(java.util.Set.of(), HexPattern.all("123456"));
	}

	@Test
	void sixLetterWordsAndFakeWords() {
		assertEquals(new HexPattern.Word("FACADE", false), HexPattern.word("FACADE"));
		assertEquals(new HexPattern.Word("DECADE", true), HexPattern.word("D3CAD3"));
		assertEquals(new HexPattern.Word("BADASS", true), HexPattern.word("BADA55"));
		assertEquals("Fake BADASS", HexPattern.of("BADA55"));
		assertNull(HexPattern.word("12BEEF")); // a word inside, not the whole hex
		assertEquals("BEEF", HexPattern.of("12BEEF"));
	}
}
