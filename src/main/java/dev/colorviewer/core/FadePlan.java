package dev.colorviewer.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

/**
 * Fades of the fade builder: four slots, helmet to boots, a straight transition between the set's first colour and its
 * last, each piece between the owned one closest to the line (within the max ΔE). One rule for both tabs: Custom builds
 * one from the colours you pick, Smart fade lists every one whose pieces you all own.
 */
public final class FadePlan {
	public static final String[] FAMILIES = {"Reds", "Oranges", "Yellows", "Greens", "Blues", "Purples", "Others"};
	/** Hue of each family in degrees; Others are the greys. */
	public static final double[] HUES = {0, 26, 52, 125, 215, 282, 0};
	public static final int GREYS = FAMILIES.length - 1;
	/** The Smart fade list keeps the best this many fades, raise it if a big collection hits it. */
	public static final int MAX_FADES = 2000;
	/** A fade's ends are at least this ΔE apart per step: four times nearly the same colour is not a fade. */
	public static final double MIN_STEP = 1;

	/** One slot of a fade: the colour it wants, and the owned piece that fits (null: none). */
	public record Slot(String want, Piece piece) {
		/** The colour the slot wears: the piece's, else the one wanted. */
		public String hex() {
			return piece != null ? piece.hex() : want;
		}
	}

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
	public static List<Slot> gradient(String start, String end, List<String> slots, double maxDe, List<Piece> pool, UnaryOperator<String> snap) {
		return segment(start, end, slots, maxDe, new Owned(pool), snap, false);
	}

	/** {@link #gradient} on pieces already sorted by slot; with {@code stop}, null as soon as a slot has no piece of yours. */
	private static List<Slot> segment(String start, String end, List<String> slots, double maxDe, Owned owned, UnaryOperator<String> snap, boolean stop) {
		double[] a = ColorMath.lab(start), b = ColorMath.lab(end);
		List<Slot> out = new ArrayList<>();
		int n = slots.size();
		for (int j = 0; j < n; j++) {
			double t = n < 2 ? 0 : j / (double) (n - 1);
			boolean tip = j == 0 || j == n - 1;
			String want = j == 0 ? start : j == n - 1 ? end
				: snap.apply(ColorMath.hex(ColorMath.rgbOf(new double[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t})));
			Piece p = owned.closest(tip ? ColorMath.lab(want) : ColorMath.labOf(Integer.parseInt(want, 16)), slots.get(j), maxDe);
			if (p == null && stop) return null;
			out.add(new Slot(want, p));
		}
		return out;
	}

	/**
	 * The fade of these colours (one per slot, helmet to boots, null for none) over the set's slots: four slots, null for
	 * those the set has not; between two pieces with a colour, the others in equal steps. Null until the set's first and
	 * last pieces have one.
	 */
	public static List<Slot> fade(String[] colours, List<String> slots, double maxDe, Owned owned, UnaryOperator<String> snap) {
		return fade(colours, slots, maxDe, owned, snap, false);
	}

	/** {@link #fade}; with {@code stop}, null as soon as a piece is not one of yours (the fade cannot be whole). */
	private static List<Slot> fade(String[] colours, List<String> slots, double maxDe, Owned owned, UnaryOperator<String> snap, boolean stop) {
		int[] idx = slots.stream().mapToInt(Catalog.SLOTS::indexOf).toArray();
		if (colours[idx[0]] == null || colours[idx[idx.length - 1]] == null) return null;
		List<Slot> out = new ArrayList<>(Collections.nCopies(4, (Slot) null));
		for (int a = 0, b = 1; b < idx.length; b++) {
			if (colours[idx[b]] == null) continue;
			List<Slot> g = segment(colours[idx[a]], colours[idx[b]], slots.subList(a, b + 1), maxDe, owned, snap, stop);
			if (g == null) return null;
			for (int k = 0; k < g.size(); k++) out.set(idx[a + k], g.get(k));
			a = b;
		}
		return out;
	}

	/**
	 * A fade that counts: every piece of the set one of yours, and its ends far enough apart to be a fade (at least
	 * {@link #MIN_STEP} per step), not the same colour four times.
	 */
	public static boolean whole(List<Slot> fade) {
		if (fade == null) return false;
		List<Slot> in = fade.stream().filter(Objects::nonNull).toList();
		if (in.size() < 2 || in.stream().anyMatch(s -> s.piece() == null)) return false;
		return ColorMath.deltaE(in.getFirst().hex(), in.getLast().hex()) >= MIN_STEP * (in.size() - 1);
	}

	/**
	 * How many whole fades (see {@link #whole}) these colours make. Both ends of the set given: 1 or 0; one of them
	 * missing: tried with each of your hexes of its slot, one fade per hex that makes one whole; neither: -1, unknown.
	 */
	public static int combos(String[] colours, List<String> slots, double maxDe, Owned owned, UnaryOperator<String> snap) {
		int first = Catalog.SLOTS.indexOf(slots.getFirst()), last = Catalog.SLOTS.indexOf(slots.getLast());
		if (colours[first] == null && colours[last] == null) return -1;
		if (colours[first] != null && colours[last] != null) return whole(fade(colours, slots, maxDe, owned, snap, true)) ? 1 : 0;
		int free = colours[first] == null ? first : last;
		return (int) owned.of(Catalog.SLOTS.get(free)).parallelStream().filter(p -> { // every core: see smart
			String[] with = colours.clone();
			with[free] = p.hex();
			return whole(fade(with, slots, maxDe, owned, snap, true));
		}).count();
	}

	/**
	 * The Smart fade list: every whole fade (see {@link #whole}) the Custom tab would make from your own pieces, one of
	 * your hexes at each end of the set, those between found as Custom finds them (within maxDe of the straight line).
	 * {@code dir} 1: the last piece lighter than the first, -1 darker, 0 either. The closest to their line first, then
	 * the most even; at most {@link #MAX_FADES}.
	 */
	public static List<Found> smart(Owned owned, List<String> slots, double maxDe, UnaryOperator<String> snap, int dir) {
		int first = Catalog.SLOTS.indexOf(slots.getFirst()), last = Catalog.SLOTS.indexOf(slots.getLast());
		// On every core: your pieces and someone's list together make a hundred thousand pairs of ends.
		return owned.of(slots.getFirst()).parallelStream().flatMap(h -> owned.of(slots.getLast()).stream().map(b -> {
			if (dir != 0 && dir * (ColorMath.lab(b.hex())[0] - ColorMath.lab(h.hex())[0]) <= 0) return null;
			String[] c = new String[4];
			c[first] = h.hex();
			c[last] = b.hex();
			List<Slot> f = fade(c, slots, maxDe, owned, snap, true);
			return whole(f) ? Found.of(f) : null;
		}).filter(Objects::nonNull)).sorted(Comparator.comparingDouble(Found::off).thenComparingDouble(f -> f.hi() - f.lo()).thenComparingDouble(Found::hi))
			.limit(MAX_FADES).toList();
	}

	/** Your pieces, one per hex in each slot, with their L*a*b*, darkest first: where the fades look for theirs. */
	public static final class Owned {
		private final Map<String, List<Piece>> pieces = new HashMap<>();
		private final Map<String, double[][]> labs = new HashMap<>();

		public Owned(List<Piece> pool) {
			for (String slot : Catalog.SLOTS) {
				Map<String, Piece> one = new LinkedHashMap<>();
				for (Piece p : pool) if (p.slot().equals(slot) && p.hex().matches("[0-9A-Fa-f]{6}")) one.putIfAbsent(p.hex(), p);
				List<Piece> list = new ArrayList<>(one.values());
				list.sort(Comparator.comparingDouble(p -> ColorMath.lab(p.hex())[0]));
				pieces.put(slot, List.copyOf(list));
				labs.put(slot, list.stream().map(p -> ColorMath.lab(p.hex())).toArray(double[][]::new));
			}
		}

		/** Your pieces of this slot, one per hex, darkest first. */
		public List<Piece> of(String slot) {
			return pieces.getOrDefault(slot, List.of());
		}

		/**
		 * The piece of this slot closest to {@code want} (L*a*b*), if it is within maxDe; else null. From the nearest
		 * lightness outwards (they are sorted by it), until the lightness alone is farther than the best found.
		 */
		public Piece closest(double[] want, String slot, double maxDe) {
			double[][] l = labs.get(slot);
			if (l == null || l.length == 0) return null;
			int up = 0, hi = l.length;
			while (up < hi) {
				int mid = (up + hi) >>> 1;
				if (l[mid][0] < want[0]) up = mid + 1;
				else hi = mid;
			}
			int down = up - 1, best = -1;
			double bestD = maxDe, perDe = ColorMath.ciede2000 ? ColorMath.MAX_SL : 1;
			while (down >= 0 || up < l.length) {
				int i = down < 0 || up < l.length && l[up][0] - want[0] <= want[0] - l[down][0] ? up++ : down--;
				if (Math.abs(l[i][0] - want[0]) > bestD * perDe) break;
				if (ColorMath.ciede2000 && least2000(l[i], want) > bestD) continue;
				double d = ColorMath.deltaE(l[i], want);
				if (d <= bestD) {
					bestD = d;
					best = i;
				}
			}
			return best < 0 ? null : pieces.get(slot).get(best);
		}

		/**
		 * The piece of this slot closest to a pattern ("0x0x0x", x any digit), if it is within maxDe of one of its colours;
		 * of several, the closest to its {@link #middle}. Null: none.
		 */
		public Piece matching(String pattern, String slot, double maxDe) {
			double[] middle = ColorMath.lab(middle(pattern));
			// What red, green and blue may each be.
			int[][] may = IntStream.of(0, 2, 4).mapToObj(i -> {
				String two = pattern.substring(i, i + 2).toUpperCase(Locale.ROOT).replace("X", "[0-9A-F]");
				return IntStream.range(0, 256).filter(n -> String.format("%02X", n).matches(two)).toArray();
			}).toArray(int[][]::new);
			return of(slot).stream().filter(p -> off(may, p) <= maxDe)
				.min(Comparator.comparingDouble((Piece p) -> off(may, p)).thenComparingDouble(p -> ColorMath.deltaE(middle, ColorMath.lab(p.hex())))).orElse(null);
		}

		/** The ΔE from a piece to the pattern's colour nearest to it, red, green and blue each on their own. */
		private static double off(int[][] may, Piece p) {
			int[] c = ColorMath.rgb(p.hex());
			int near = 0;
			for (int i = 0; i < 3; i++) {
				int best = may[i][0];
				for (int n : may[i]) if (Math.abs(n - c[i]) < Math.abs(best - c[i])) best = n;
				near = near << 8 | best;
			}
			return ColorMath.deltaE(ColorMath.labOf(near), ColorMath.lab(p.hex()));
		}

		/**
		 * CIEDE2000 is never under this, and most pieces are too far by this alone, found without its angles: the distance in
		 * a*b* over the most it is divided by (its chroma weight; 6.4: the most the formula adds to a chroma), and, for the
		 * blues, times √(1 − sin 60°): the most its rotation term takes off.
		 */
		static double least2000(double[] p, double[] q) {
			double a = p[1] - q[1], b = p[2] - q[2], chroma = (Math.sqrt(p[1] * p[1] + p[2] * p[2]) + Math.sqrt(q[1] * q[1] + q[2] * q[2])) / 2;
			return Math.sqrt(a * a + b * b) / (1 + 0.045 * (chroma + 6.4)) * (p[2] < 0 || q[2] < 0 ? 0.366 : 0.9999);
		}
	}

	/** The colour in the middle of a pattern ("0x0x0x": 080808). */
	public static String middle(String pattern) {
		return pattern.toUpperCase(Locale.ROOT).replace('X', '8');
	}

	/** HSL (hue in degrees, any value; saturation and lightness 0..1) → 0xRRGGBB. */
	/** A colour lighter or darker: light 0.5 itself, 1 white, 0 black, in between mixed with them (a mark's Light bar). */
	public static int shade(int rgb, double light) {
		int to = light >= 0.5 ? 0xFF : 0;
		double t = Math.abs(light - 0.5) * 2;
		int out = 0;
		for (int shift = 16; shift >= 0; shift -= 8) {
			int c = rgb >> shift & 0xFF;
			out = out << 8 | (int) Math.round(c + (to - c) * t);
		}
		return out;
	}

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

	/**
	 * A fade of the Smart fade tab: its four slots, helmet to boots (null: not in the set; the colour wanted, your piece if
	 * any), how many you own, its smallest and largest step, and how far its farthest piece is from the colour it wants.
	 */
	public record Found(List<Slot> slots, int owned, double lo, double hi, double off) {
		/** Its pieces or, where you have none, the colours wanted: the same fade found twice has the same key. */
		public String key() {
			return slots.stream().filter(Objects::nonNull).map(s -> s.piece() != null ? s.piece().uuid() : s.want()).reduce("", (a, b) -> a + "/" + b);
		}

		public static Found of(List<Slot> slots) {
			List<Slot> in = slots.stream().filter(Objects::nonNull).toList();
			double lo = Double.MAX_VALUE, hi = 0, off = 0;
			for (int j = 1; j < in.size(); j++) {
				double d = ColorMath.deltaE(in.get(j - 1).hex(), in.get(j).hex());
				lo = Math.min(lo, d);
				hi = Math.max(hi, d);
			}
			for (Slot s : in) if (s.piece() != null) off = Math.max(off, ColorMath.deltaE(s.want(), s.piece().hex()));
			return new Found(slots, (int) in.stream().filter(s -> s.piece() != null).count(), lo, hi, off);
		}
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
