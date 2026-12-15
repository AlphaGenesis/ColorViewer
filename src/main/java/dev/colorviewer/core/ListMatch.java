package dev.colorviewer.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Someone's list (a Seymour café post, a buyer's wanted pieces) against your pieces: each hex of it, or pattern with x
 * for any digit (4x8x6x), and the slot its line names if any; then yours that fit it: within a ΔE, or of its AxBxCx family.
 * Or the pieces of their export, to make fades with.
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
	/** The words that name a slot, a group per slot, helmet to boots. */
	private static final Pattern SLOT = Pattern.compile("\\b(?:(HELMET|HELM|HAT|HEAD)|(CHESTPLATE|CHEST|JACKET|TUNIC)|(LEGGING|LEG|TROUSER|PANT)|(BOOT|SHOE|FEET))S?\\b",
		Pattern.CASE_INSENSITIVE);

	private ListMatch() {}

	/** The text's lines, the second one of an export's piece ("Closest : …", "Kind : …") put back on its first. */
	private static String[] lines(String text) {
		return text.replaceAll("\\R(?=(Closest|Kind) : )", " ").split("\\R");
	}

	/** The slot a line names first (the boots in "Oxford Shoes | #149DFC | Top: Old Dragon Helmet"), or null. */
	private static String slot(String line) {
		Matcher m = SLOT.matcher(line);
		if (!m.find()) return null;
		int i = 1;
		while (m.group(i) == null) i++;
		return Catalog.SLOTS.get(i - 1);
	}

	/** Every hex (or x pattern holding at least two digits) of the text, line by line, with the slot its line names. */
	public static List<Want> parse(String text) {
		List<Want> out = new ArrayList<>();
		for (String line : lines(text)) {
			String slot = slot(line);
			boolean hashes = line.matches(".*#[0-9A-Fa-f]{6}.*");
			Matcher m = HEX.matcher(line);
			List<String> found = new ArrayList<>();
			while (m.find()) {
				String h = m.group(1).toUpperCase(Locale.ROOT);
				// Next to a #hex, one without is an export's: in its closest colour's name ("Ghostly Boots - 686868"), a tag ("Fake DECADE", "AxBxCx").
				if (h.chars().filter(c -> c != 'X').count() < 2 || hashes && !m.group().startsWith("#")) continue;
				found.add(h.replace('X', 'x'));
			}
			// A pattern next to a hex it fits is that hex's own AxBxCx (an export's "1. Helmet | #00FF00 | 0xFx0x"), not a want.
			for (String h : found)
				if (!h.contains("x") || found.stream().noneMatch(o -> !o.contains("x") && HexPattern.fits(h, o))) out.add(new Want(h, slot));
		}
		return out;
	}

	/**
	 * The pieces of someone's list: every hex whose line names its slot, but those an export says they are missing. Their
	 * kind as an export says it (Seymour when it names a closest colour instead), null when the list says none. No uuid,
	 * name or place: they are not yours.
	 */
	public static List<Piece> pieces(String text) {
		Kind rest = text.contains("Closest") ? Kind.SEYMOUR : null;
		List<Piece> out = new ArrayList<>();
		for (String line : lines(text.split("MISSING FOR YOUR SETS", 2)[0])) {
			Kind kind = Arrays.stream(Kind.values()).filter(k -> line.contains("Kind : " + k.label) || line.contains(k.label.toUpperCase(Locale.ROOT)))
				.findFirst().orElse(rest);
			for (Want w : parse(line)) if (w.slot() != null && !w.pattern()) out.add(new Piece("", null, null, w.hex(), w.slot(), kind, null, 0, null));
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

	/**
	 * Of these pieces (already those that could fill it), the closest to hex that a missing row asks for: graded in one of
	 * the tiers wanted or better (T1 wanted: T0 and perfect too), or with no tier wanted within maxDe; null for none.
	 */
	public static Piece owned(List<Piece> pieces, String hex, java.util.Set<Grade.Tier> tiers, double maxDe) {
		int worst = tiers == null ? -1 : tiers.stream().mapToInt(Enum::ordinal).max().orElse(-1);
		return pieces.stream().filter(p -> {
			double dE = ColorMath.deltaE(hex, p.hex());
			return worst < 0 ? dE <= maxDe : Grade.tier(dE, Grade.LIMITS).ordinal() <= worst;
		}).min(Comparator.comparingDouble(p -> ColorMath.deltaE(hex, p.hex()))).orElse(null);
	}
}
