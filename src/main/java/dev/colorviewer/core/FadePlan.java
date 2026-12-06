package dev.colorviewer.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Fades of the fade builder: four slots, helmet to boots. Either a straight transition between a helmet colour and a boots
 * colour, with the owned pieces that fit, or searched in the collection: each lighter (or darker) than the one above by a
 * ΔE within a chosen range.
 */
public final class FadePlan {
	public static final String[] FAMILIES = {"Reds", "Oranges", "Yellows", "Greens", "Blues", "Purples", "Others"};
	/** Hue of each family in degrees; Others are the greys. */
	public static final double[] HUES = {0, 26, 52, 125, 215, 282, 0};
	public static final int GREYS = FAMILIES.length - 1;
	/** shortcut: the search stops at this many fades, raise it if a big collection hits it. */
	public static final int MAX_FADES = 2000;

	/** One slot of a fade: the colour it wants, and the owned piece that fits (null: none). */
	public record Slot(String want, Piece piece) {
		/** The colour the slot wears: the piece's, else the one wanted. */
		public String hex() {
			return piece != null ? piece.hex() : want;
		}
	}

	/** A fade of four owned pieces, helmet to boots; lo and hi: its smallest and largest step. */
	public record Fade(List<Piece> pieces, double lo, double hi) {}

	private FadePlan() {}

	/** Others for greys (saturation under 15 %, near black or white), else the family of the nearest hue. */
	public static int family(String hex) {
		double[] c = hsl(Integer.parseInt(hex, 16));
		if (c[1] < 0.15 || c[2] < 0.06 || c[2] > 0.94) return GREYS;
		int best = 0;
		for (int i = 1; i < GREYS; i++) if (hueGap(c[0], HUES[i]) < hueGap(c[0], HUES[best])) best = i;
		return best;
	}

	/**
	 * The fade from {@code start} (helmet) to {@code end} (boots): the slots want the colours at 0, 1/3, 2/3 and all of the
	 * straight line between them in L*a*b*, so every step is the same ΔE; each gets the owned piece of its slot closest to
	 * its colour, if within maxDe.
	 */
	public static List<Slot> gradient(String start, String end, double maxDe, List<Piece> pool) {
		return gradient(start, end, Catalog.SLOTS, maxDe, pool, h -> h);
	}

	/**
	 * The same over the slots given (helmet to boots, a set without a helmet…): the first wants start, the last end, those
	 * between the points in equal steps; {@code snap} turns each colour between into one that exists (a palette's closest).
	 */
	public static List<Slot> gradient(String start, String end, List<String> slots, double maxDe, List<Piece> pool, java.util.function.UnaryOperator<String> snap) {
		double[] a = ColorMath.lab(start), b = ColorMath.lab(end);
		List<Slot> out = new ArrayList<>();
		int n = slots.size();
		for (int j = 0; j < n; j++) {
			double t = n < 2 ? 0 : j / (double) (n - 1);
			String want = j == 0 ? start : j == n - 1 ? end
				: snap.apply(ColorMath.hex(ColorMath.rgbOf(new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t})));
			out.add(new Slot(want, owned(want, slots.get(j), maxDe, pool)));
		}
		return out;
	}

	/**
	 * Every fade of four owned pieces (one per slot, a hex counted once per slot) whose steps are all lo..hi ΔE and
	 * lighter ({@code dir} 1) or darker (-1) each time down the slots; the most even first.
	 */
	public static List<Fade> smart(List<Piece> pool, int dir, double lo, double hi) {
		List<List<Piece>> bySlot = new ArrayList<>();
		for (String slot : Catalog.SLOTS) {
			Map<String, Piece> one = new LinkedHashMap<>();
			for (Piece p : pool) if (p.slot().equals(slot)) one.putIfAbsent(p.hex(), p);
			bySlot.add(List.copyOf(one.values()));
		}
		List<Fade> out = new ArrayList<>();
		for (Piece h : bySlot.getFirst()) grow(new ArrayList<>(List.of(h)), Double.MAX_VALUE, 0, bySlot, dir, lo, hi, out);
		out.sort(Comparator.comparingDouble((Fade f) -> f.hi() - f.lo()).thenComparingDouble(Fade::hi));
		return out;
	}

	private static void grow(List<Piece> chain, double min, double max, List<List<Piece>> bySlot, int dir, double lo, double hi, List<Fade> out) {
		if (out.size() >= MAX_FADES) return;
		if (chain.size() == 4) {
			out.add(new Fade(List.copyOf(chain), min, max));
			return;
		}
		double[] last = ColorMath.lab(chain.getLast().hex());
		for (Piece c : bySlot.get(chain.size())) {
			double[] l = ColorMath.lab(c.hex());
			double d = ColorMath.deltaE(last, l);
			if (d < lo || d > hi || dir * (l[0] - last[0]) <= 0) continue;
			chain.add(c);
			grow(chain, Math.min(min, d), Math.max(max, d), bySlot, dir, lo, hi, out);
			chain.removeLast();
		}
	}

	/** HSL (hue in degrees, any value; saturation and lightness 0..1) → 0xRRGGBB. */
	public static int rgb(double h, double s, double l) {
		double a = s * Math.min(l, 1 - l);
		int out = 0;
		for (int n : new int[] {0, 8, 4}) {
			double k = ((n + h / 30) % 12 + 12) % 12;
			double v = l - a * Math.max(-1, Math.min(k - 3, Math.min(9 - k, 1)));
			out = out << 8 | (int) Math.round(Math.clamp(v, 0, 1) * 255);
		}
		return out;
	}

	/** 0xRRGGBB → {hue 0..360, saturation 0..1, lightness 0..1}. */
	public static double[] hsl(int rgb) {
		double r = (rgb >> 16 & 255) / 255.0, g = (rgb >> 8 & 255) / 255.0, b = (rgb & 255) / 255.0;
		double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min, l = (max + min) / 2;
		double s = d == 0 ? 0 : d / (1 - Math.abs(2 * l - 1));
		double h = d == 0 ? 0 : max == r ? 60 * (((g - b) / d) % 6) : max == g ? 60 * ((b - r) / d + 2) : 60 * ((r - g) / d + 4);
		return new double[] {(h + 360) % 360, s, l};
	}

	/** A fade of the Smart fade tab: its four slots, helmet to boots (the colour wanted, your piece if any), how many you own, its smallest and largest step. */
	public record Found(List<Slot> slots, int owned, double lo, double hi) {
		/** Its pieces or, where you have none, the colours wanted: the same fade found twice has the same key. */
		public String key() {
			return slots.stream().map(s -> s.piece() != null ? s.piece().uuid() : s.want()).reduce("", (a, b) -> a + "/" + b);
		}

		public static Found of(List<Slot> slots) {
			double lo = Double.MAX_VALUE, hi = 0;
			for (int j = 1; j < slots.size(); j++) {
				double d = ColorMath.deltaE(slots.get(j - 1).hex(), slots.get(j).hex());
				lo = Math.min(lo, d);
				hi = Math.max(hi, d);
			}
			return new Found(slots, (int) slots.stream().filter(s -> s.piece() != null).count(), lo, hi);
		}
	}

	/**
	 * Check for sets: the fades through two of your pieces (any two slots), the other slots on the straight line through
	 * them in L*a*b* so every step is the same ΔE, within lo..hi and lighter ({@code dir} 1) or darker (-1) down the slots;
	 * each other slot gets your closest piece within maxDe, else its colour (snapped by {@code snap}) is left to find. Most
	 * owned first, then the most even; at most MAX_FADES.
	 */
	public static List<Found> check(List<Piece> pool, int dir, double lo, double hi, double maxDe, java.util.function.UnaryOperator<String> snap) {
		List<List<Piece>> bySlot = new ArrayList<>();
		Map<Piece, double[]> lab = new java.util.HashMap<>();
		for (String slot : Catalog.SLOTS) {
			Map<String, Piece> one = new LinkedHashMap<>();
			for (Piece p : pool) if (p.slot().equals(slot) && p.hex().length() == 6) one.putIfAbsent(p.hex(), p);
			one.values().forEach(p -> lab.put(p, ColorMath.lab(p.hex())));
			bySlot.add(List.copyOf(one.values()));
		}
		Map<String, Found> out = new LinkedHashMap<>();
		for (int ja = 0; ja < 4; ja++) for (int jb = ja + 1; jb < 4; jb++) for (Piece a : bySlot.get(ja)) for (Piece b : bySlot.get(jb)) {
			double[] la = lab.get(a), lb = lab.get(b);
			double step = ColorMath.deltaE(la, lb) / (jb - ja);
			if (step < lo || step > hi || dir * (lb[0] - la[0]) <= 0) continue;
			List<Slot> slots = new ArrayList<>();
			for (int j = 0; j < 4 && slots.size() == j; j++) {
				if (j == ja || j == jb) {
					Piece p = j == ja ? a : b;
					slots.add(new Slot(p.hex(), p));
					continue;
				}
				double t = (j - ja) / (double) (jb - ja);
				double[] w = {la[0] + (lb[0] - la[0]) * t, la[1] + (lb[1] - la[1]) * t, la[2] + (lb[2] - la[2]) * t};
				String raw = ColorMath.hex(ColorMath.rgbOf(w));
				if (ColorMath.deltaE(w, ColorMath.lab(raw)) > 2) break; // past the colours a screen shows: no such piece
				String want = snap.apply(raw);
				double[] wl = ColorMath.lab(want);
				Piece best = null;
				double bestDe = maxDe;
				for (Piece p : bySlot.get(j)) {
					double d = ColorMath.deltaE(wl, lab.get(p));
					if (d <= bestDe) {
						bestDe = d;
						best = p;
					}
				}
				slots.add(new Slot(want, best));
			}
			if (slots.size() < 4) continue;
			Found f = Found.of(slots);
			out.putIfAbsent(f.key(), f);
		}
		return out.values().stream().sorted(Comparator.comparingInt((Found f) -> -f.owned()).thenComparingDouble(f -> f.hi() - f.lo()))
			.limit(MAX_FADES).toList();
	}

	/** The owned piece of this slot closest to {@code want}, if it is within maxDe; else null. */
	public static Piece owned(String want, String slot, double maxDe, List<Piece> pool) {
		double[] w = ColorMath.labOf(Integer.parseInt(want, 16));
		Piece best = null;
		double bestDe = maxDe;
		for (Piece p : pool) {
			if (!p.slot().equals(slot)) continue;
			double d = ColorMath.deltaE(w, ColorMath.lab(p.hex()));
			if (d <= bestDe) {
				bestDe = d;
				best = p;
			}
		}
		return best;
	}

	private static double hueGap(double a, double b) {
		double d = Math.abs(a - b) % 360;
		return Math.min(d, 360 - d);
	}
}
