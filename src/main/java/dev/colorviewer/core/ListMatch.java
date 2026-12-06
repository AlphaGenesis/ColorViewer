package dev.colorviewer.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Someone's list (a Seymour café post, a buyer's wanted pieces) against your pieces: each hex of it, or pattern with x
 * for any digit (4x8x6x), and the slot its line names if any; then yours that fit it: within a ΔE, or of its AxBxCx family.
 */
public final class ListMatch {
	/** A line of the list: the hex or pattern wanted, and its slot (null: any). */
	public record Want(String hex, String slot) {
		/** Has an x: only a pattern can be matched. */
		public boolean pattern() {
			return hex.toUpperCase(Locale.ROOT).contains("X");
		}
	}

	/** A piece of yours that fits a want, and how far it is (NaN for a pattern). */
	public record Hit(Piece piece, double dE) {}

	private static final Pattern HEX = Pattern.compile("(?<![0-9A-Za-z])#?([0-9A-Fa-fxX]{6})(?![0-9A-Za-z])");
	private static final String[][] SLOT_WORDS = {{"HELMET", "HELMET", "HAT", "HEAD"}, {"CHESTPLATE", "CHEST", "JACKET", "TUNIC"},
		{"LEGGINGS", "LEGGING", "LEGS", "TROUSERS", "PANTS"}, {"BOOTS", "BOOT", "SHOES", "FEET"}};

	private ListMatch() {}

	/** Every hex (or x pattern holding at least two digits) of the text, line by line, with the slot its line names. */
	public static List<Want> parse(String text) {
		List<Want> out = new ArrayList<>();
		for (String line : text.split("\\R")) {
			String up = line.toUpperCase(Locale.ROOT), slot = null;
			for (String[] w : SLOT_WORDS) for (int i = 0; i < w.length && slot == null; i++) if (up.matches(".*\\b" + w[i] + "\\b.*")) slot = w[0];
			Matcher m = HEX.matcher(line);
			List<String> found = new ArrayList<>();
			while (m.find()) {
				String h = m.group(1).toUpperCase(Locale.ROOT);
				if (h.chars().filter(c -> c != 'X').count() < 2 || h.matches("[A-Z]+") && !h.matches("[A-F]+") && !h.contains("X")) continue;
				found.add(h.replace('X', 'x'));
			}
			// A pattern next to a hex it fits is that hex's own AxBxCx (an export's "1. Helmet | #00FF00 | 0xFx0x"), not a want.
			for (String h : found)
				if (!h.contains("x") || found.stream().noneMatch(o -> !o.contains("x") && HexPattern.fits(h, o))) out.add(new Want(h, slot));
		}
		return out;
	}

	/**
	 * Your pieces fitting a want, closest first: of its slot when it names one; within maxDe of it, or (byFamily, or a want
	 * with an x) of its AxBxCx family.
	 */
	public static List<Hit> hits(Want w, List<Piece> pieces, double maxDe, boolean byFamily) {
		String family = w.pattern() ? w.hex() : HexPattern.axbxcx(w.hex());
		List<Hit> out = new ArrayList<>();
		for (Piece p : pieces) {
			if (p.hex().length() != 6 || w.slot() != null && !w.slot().equals(p.slot())) continue;
			if (byFamily || w.pattern()) {
				if (HexPattern.fits(family, p.hex())) out.add(new Hit(p, w.pattern() ? Double.NaN : ColorMath.deltaE(w.hex(), p.hex())));
			} else {
				double d = ColorMath.deltaE(w.hex(), p.hex());
				if (d <= maxDe) out.add(new Hit(p, d));
			}
		}
		out.sort(Comparator.comparingDouble(h -> Double.isNaN(h.dE()) ? 0 : h.dE()));
		return out;
	}
}
