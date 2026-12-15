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

	/** Common slang, found anywhere in a hex: the three-letter ones as they are, the longer ones with digits too (BASED: BA5ED). */
	private static final List<String> SLANG = List.of("BABES", "BASED", "CACA", "DABS", "FADA", "SASS", "BAE", "BBC", "BFF", "FAB");

	/** Every word the mod knows, yours left out, A to Z. */
	public static java.util.SortedSet<String> known() {
		java.util.SortedSet<String> out = new java.util.TreeSet<>(WORDS);
		out.addAll(WORDS6);
		out.addAll(SLANG);
		return out;
	}

	/** Your own words (3 to 6 characters), found anywhere in a hex. */
	public static Set<String> custom = Set.of();
	/** Fake words, those that take digits for letters, count. */
	public static boolean fakes = true;
	/** The words switched off, the mod's or yours: never found in a hex. */
	public static Set<String> off = Set.of();

	/** Whether a hex can spell a word of yours: 3 to 6 of the characters a hex has, A to F and 0 to 9, or S, which a 5 stands for. */
	public static boolean spells(String word) {
		return word.matches("[A-F0-9S]{3,6}");
	}

	/** Whether a hex has this word somewhere (3 to 6 characters): as it is, or with 3, 4, 5 for E, A, S while fake words count. */
	public static boolean holds(String h, String word) {
		if (!spells(word)) return false;
		next:
		for (int i = 0; i + word.length() <= h.length(); i++) {
			for (int j = 0; j < word.length(); j++) {
				char c = h.charAt(i + j), w = word.charAt(j);
				if (c != w && !(fakes && stands(c, w))) continue next;
			}
			return true;
		}
		return false;
	}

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

	/** A word a hex spells: fake when it takes digits (3, 4, 5) for letters. */
	public record Word(String word, boolean fake) {
		@Override
		public String toString() {
			return fake ? "Fake " + word : word;
		}
	}

	private HexPattern() {}

	/**
	 * The word a hex has: the one it spells whole (D3CAD3 → DECADE, fake), else the longest of yours in it (a true one
	 * first), else the longest known one in it, fake only for slang; null for none. @param h six uppercase hex digits
	 */
	public static Word word(String h) {
		String w = h.replace('3', 'E').replace('4', 'A').replace('5', 'S');
		if (WORDS6.contains(w) && !off.contains(w) && (fakes || w.equals(h))) return new Word(w, !w.equals(h));
		Word yours = longest(custom.stream().filter(c -> !off.contains(c)).map(c -> in(h, c)));
		return yours != null ? yours : longest(java.util.stream.Stream.concat(WORDS.stream().filter(c -> h.contains(c) && !off.contains(c)).map(c -> new Word(c, false)),
			SLANG.stream().filter(c -> !off.contains(c)).map(c -> in(h, c)).filter(c -> c != null && (!c.fake() || c.word().length() > 3)))); // BAE as 846: too common to count
	}

	/** The longest, a true one first; null for none. */
	private static Word longest(java.util.stream.Stream<Word> words) {
		return words.filter(java.util.Objects::nonNull).min(java.util.Comparator.comparingInt((Word c) -> -c.word().length()).thenComparing(Word::fake)).orElse(null);
	}

	/** A word of yours, or slang, in a hex, true or (when they count) fake; else null. */
	private static Word in(String h, String word) {
		if (h.contains(word)) return new Word(word, false);
		for (int at = 0; fakes && at + word.length() <= h.length(); at++) {
			int i = 0;
			while (i < word.length() && stands(h.charAt(at + i), word.charAt(i))) i++;
			if (i == word.length()) return new Word(word, true);
		}
		return null;
	}

	/** 3 stands for E, 4 for A, 5 for S. */
	private static boolean stands(char hex, char letter) {
		return hex == letter || hex == '3' && letter == 'E' || hex == '4' && letter == 'A' || hex == '5' && letter == 'S';
	}

	/**
	 * Every pattern a hex has, where {@link #pattern} gives only the first: "paired", "repeating", "palindrome", "axbxcx", its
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
		if (word(h) != null) out.add("word");
		return out;
	}

	/**
	 * Paired (AABBCC), else Repeating (ABCABC), Palindrome (ABCCBA), AxBxCx, else 4 to 6 times one character in a row (Quad,
	 * Quint, Sextuple); null for none. A hex may also have a {@link #word}. @param h a hex, uppercase
	 */
	public static String pattern(String h) {
		if (h.length() != 6) return null;
		if (h.charAt(0) == h.charAt(1) && h.charAt(2) == h.charAt(3) && h.charAt(4) == h.charAt(5)) return "Paired";
		if (h.charAt(0) == h.charAt(3) && h.charAt(1) == h.charAt(4) && h.charAt(2) == h.charAt(5)) return "Repeating";
		if (h.charAt(0) == h.charAt(5) && h.charAt(1) == h.charAt(4) && h.charAt(2) == h.charAt(3)) return "Palindrome";
		if (h.charAt(0) == h.charAt(2) && h.charAt(2) == h.charAt(4)) return "AxBxCx";
		int run = 1, best = 1;
		for (int i = 1; i < 6; i++) best = Math.max(best, run = h.charAt(i) == h.charAt(i - 1) ? run + 1 : 1);
		return best >= 4 ? new String[] {"Quad", "Quint", "Sextuple"}[best - 4] : null;
	}
}
