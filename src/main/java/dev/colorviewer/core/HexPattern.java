package dev.colorviewer.core;

import java.util.List;
import java.util.Set;

/** What makes a hex rare to collectors. */
public final class HexPattern {
	/** Words a hex can spell, from SeymourAnalyzer's weight system, longest first. */
	private static final List<String> WORDS = List.of("DECADE", "FACADE", "DEFACE", "BEADED", "DABBED", "BEDDED", "BEEFED", "DEEDED", "ADDED", "CEDED",
		"DECAF", "FACED", "FADED", "ACED", "BABE", "BEAD", "BEEF", "CAFE", "DEAD", "DEAF", "DEED", "FACE", "FADE", "FEED", "ACE", "ADD", "BAD", "BED",
		"BEE", "CAB", "CAD", "DAB", "DAD", "FED", "FEE");

	/**
	 * Six-letter words a whole hex can spell from A-F, with 3 for E, 4 for A and 5 for S: the ENABLE word list's, the
	 * obscure ones (BAASES, CESSED…) left out. A word with an S always needs a 5, so it is always a fake word.
	 */
	private static final Set<String> WORDS6 = Set.of("ABASED", "ABASES", "ABBESS", "ACCEDE", "ACCESS", "ASSESS", "BADASS", "BAFFED", "BASSES",
		"BEADED", "BEDDED", "BEEFED", "CASABA", "CEASED", "CEASES", "DABBED", "DEBASE", "DECADE", "DECAFS", "DEEDED", "DEFACE", "EFFACE", "FACADE",
		"FAECES", "FASCES", "SASSED", "SASSES", "SEABED", "SECEDE", "SEEDED");

	/** 00FF00 → "0xFx0x": its 1st, 3rd and 5th digits, how the Seymour café writes a colour family. */
	public static String axbxcx(String h) {
		return h.length() != 6 ? h : h.charAt(0) + "x" + h.charAt(2) + "x" + h.charAt(4) + "x";
	}

	/** Whether a hex fits a pattern of 6 hex digits where x stands for any (4x8x6x, CxCxCx); case ignored. */
	public static boolean fits(String pattern, String h) {
		if (pattern.length() != 6 || h.length() != 6) return false;
		for (int i = 0; i < 6; i++) {
			char p = Character.toUpperCase(pattern.charAt(i));
			if (p != 'X' && p != Character.toUpperCase(h.charAt(i))) return false;
		}
		return true;
	}

	/** A six-letter word a hex spells: fake when it takes digits (3, 4, 5) for letters. */
	public record Word(String word, boolean fake) {}

	private HexPattern() {}

	/** The word the whole hex spells (D3CAD3 → DECADE, fake), else null. @param h six uppercase hex digits */
	public static Word word(String h) {
		String w = h.replace('3', 'E').replace('4', 'A').replace('5', 'S');
		return WORDS6.contains(w) ? new Word(w, !w.equals(h)) : null;
	}

	/**
	 * Every pattern a hex has, where {@link #of} gives only the first: "paired", "repeating", "palindrome", "axbxcx", its
	 * longest run ("quad", "quint", "sextuple"), "word" (the whole hex, fake or not, or a word in it). 555555 has them all
	 * but a word. @param h six uppercase hex digits
	 */
	public static Set<String> all(String h) {
		Set<String> out = new java.util.HashSet<>();
		if (h.length() != 6) return out;
		if (h.charAt(0) == h.charAt(1) && h.charAt(2) == h.charAt(3) && h.charAt(4) == h.charAt(5)) out.add("paired");
		if (h.charAt(0) == h.charAt(3) && h.charAt(1) == h.charAt(4) && h.charAt(2) == h.charAt(5)) out.add("repeating");
		if (h.charAt(0) == h.charAt(5) && h.charAt(1) == h.charAt(4) && h.charAt(2) == h.charAt(3)) out.add("palindrome");
		if (h.charAt(0) == h.charAt(2) && h.charAt(2) == h.charAt(4)) out.add("axbxcx");
		int run = 1, best = 1;
		for (int i = 1; i < 6; i++) best = Math.max(best, run = h.charAt(i) == h.charAt(i - 1) ? run + 1 : 1);
		if (best >= 4) out.add(new String[] {"quad", "quint", "sextuple"}[best - 4]);
		if (word(h) != null || WORDS.stream().anyMatch(h::contains)) out.add("word");
		return out;
	}

	/**
	 * A six-letter word (FACADE, or "Fake DECADE" for D3CAD3); else paired (AABBCC), repeating (ABCABC), palindrome
	 * (ABCCBA), AxBxCx; else 4 to 6 times one character in a row (quad, quint, sextuple); else a word in it; else null.
	 * @param h six uppercase hex digits
	 */
	public static String of(String h) {
		Word w = word(h);
		if (w != null) return w.fake() ? "Fake " + w.word() : w.word();
		if (h.charAt(0) == h.charAt(1) && h.charAt(2) == h.charAt(3) && h.charAt(4) == h.charAt(5)) return "paired";
		if (h.charAt(0) == h.charAt(3) && h.charAt(1) == h.charAt(4) && h.charAt(2) == h.charAt(5)) return "repeating";
		if (h.charAt(0) == h.charAt(5) && h.charAt(1) == h.charAt(4) && h.charAt(2) == h.charAt(3)) return "palindrome";
		if (h.charAt(0) == h.charAt(2) && h.charAt(2) == h.charAt(4)) return "AxBxCx";
		int run = 1, best = 1;
		for (int i = 1; i < 6; i++) best = Math.max(best, run = h.charAt(i) == h.charAt(i - 1) ? run + 1 : 1);
		if (best >= 4) return new String[] {"quad", "quint", "sextuple"}[best - 4];
		return WORDS.stream().filter(h::contains).findFirst().orElse(null);
	}
}
