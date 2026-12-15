package dev.colorviewer.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Colour distances. ΔE is CIE76, the straight-line distance between two colours in CIE L*a*b* (D65 white), or CIEDE2000. */
public final class ColorMath {
	private static final Map<String, double[]> LAB = new ConcurrentHashMap<>();

	/** ΔE is CIEDE2000 instead of CIE76 (Settings): what is kept from a ΔE must be kept per formula. */
	public static volatile boolean ciede2000;
	/** CIEDE2000 divides a difference in lightness by this at most: it is never under |ΔL| / this. */
	static final double MAX_SL = 1.75;

	private ColorMath() {}

	/**
	 * Hexes as a gradient: round the hue wheel in bands of 30°, each by lightness, dark to light then light to dark in the
	 * next (their darks and their lights meet: no dark piece alone among light ones); then the greys and the near blacks
	 * (chroma under 5, lightness under 12: their hue does not show) dark to light; then what is no hex.
	 */
	public static final java.util.Comparator<String> GRADIENT = java.util.Comparator.comparingDouble(h -> {
		if (h == null || !h.matches("[0-9A-Fa-f]{6}")) return 1e9;
		double[] l = lab(h.toUpperCase(java.util.Locale.ROOT));
		if (Math.hypot(l[1], l[2]) < 5 || l[0] < 12) return 1e6 + l[0];
		int band = (int) ((Math.toDegrees(Math.atan2(l[2], l[1])) + 360) % 360 / 30);
		return band * 1000 + (band % 2 == 0 ? l[0] : 100 - l[0]);
	});

	/** "RRGGBB" → {r, g, b} in 0..255. */
	public static int[] rgb(String hex) {
		int v = Integer.parseInt(hex, 16);
		return new int[] {v >> 16 & 0xFF, v >> 8 & 0xFF, v & 0xFF};
	}

	private static final char[] DIGITS = "0123456789ABCDEF".toCharArray();

	/** 0xRRGGBB → "RRGGBB" (upper case): without String.format, the fades make thousands. */
	public static String hex(int rgb) {
		char[] c = new char[6];
		for (int i = 5; i >= 0; i--, rgb >>= 4) c[i] = DIGITS[rgb & 15];
		return new String(c);
	}

	/** sRGB → linear light → XYZ → L*a*b*, cached per hex. */
	public static double[] lab(String hex) {
		return LAB.computeIfAbsent(hex, h -> labOf(Integer.parseInt(h, 16)));
	}

	/** The same, not cached: for colours computed on the fly (the fade builder tries thousands). */
	public static double[] labOf(int rgb) {
		double r = linear(rgb >> 16 & 0xFF), g = linear(rgb >> 8 & 0xFF), b = linear(rgb & 0xFF);
		// sRGB primaries, D65 reference white (Xn 0.95047, Yn 1, Zn 1.08883)
		double x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047;
		double y = 0.2126729 * r + 0.7151522 * g + 0.0721750 * b;
		double z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883;
		double fx = pivot(x), fy = pivot(y), fz = pivot(z);
		return new double[] {116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz)};
	}

	/** L*a*b* → sRGB, each channel clamped to 0..255: the inverse of {@link #labOf}. */
	public static int rgbOf(double[] lab) {
		double fy = (lab[0] + 16) / 116, fx = fy + lab[1] / 500, fz = fy - lab[2] / 200;
		double x = unpivot(fx) * 0.95047, y = unpivot(fy), z = unpivot(fz) * 1.08883;
		double r = 3.2404542 * x - 1.5371385 * y - 0.4985314 * z;
		double g = -0.9692660 * x + 1.8760108 * y + 0.0415560 * z;
		double b = 0.0556434 * x - 0.2040259 * y + 1.0572252 * z;
		return gamma(r) << 16 | gamma(g) << 8 | gamma(b);
	}

	private static double unpivot(double f) {
		double cube = f * f * f;
		return cube > 216.0 / 24389 ? cube : (116 * f - 16) / (24389.0 / 27);
	}

	/** Each channel's linear light, and the linear light halfway to the next one: what rounds up to it. */
	private static final double[] LINEAR = new double[256], HALF = new double[255];

	static {
		for (int i = 0; i < 256; i++) LINEAR[i] = decode(i / 255.0);
		for (int i = 0; i < 255; i++) HALF[i] = decode((i + 0.5) / 255);
	}

	private static double decode(double c) {
		return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
	}

	/** Linear light → the 0..255 channel it rounds to (by the table: no pow, the fade builder makes thousands). */
	private static int gamma(double linear) {
		int lo = 0, hi = 255;
		while (lo < hi) {
			int mid = (lo + hi) >>> 1;
			if (HALF[mid] <= linear) lo = mid + 1;
			else hi = mid;
		}
		return lo;
	}

	public static double deltaE(String a, String b) {
		return deltaE(lab(a), lab(b));
	}

	public static double deltaE(double[] p, double[] q) {
		return ciede2000 ? de2000(p, q) : de76(p, q);
	}

	public static double de76(double[] p, double[] q) {
		return Math.sqrt(sq(p[0] - q[0]) + sq(p[1] - q[1]) + sq(p[2] - q[2]));
	}

	/** CIEDE2000 as Sharma, Wu and Dalal (2005) write it, kL = kC = kH = 1; angles in radians, 0..2π. */
	public static double de2000(double[] p, double[] q) {
		double g = 1.5 - rc((Math.sqrt(sq(p[1]) + sq(p[2])) + Math.sqrt(sq(q[1]) + sq(q[2]))) / 2) / 2;
		double a1 = g * p[1], a2 = g * q[1], c1 = Math.sqrt(sq(a1) + sq(p[2])), c2 = Math.sqrt(sq(a2) + sq(q[2]));
		double h1 = hue(a1, p[2]), h2 = hue(a2, q[2]), dh = c1 * c2 == 0 ? 0 : h2 - h1;
		if (dh > Math.PI) dh -= 2 * Math.PI;
		else if (dh < -Math.PI) dh += 2 * Math.PI;
		double l = sq((p[0] + q[0]) / 2 - 50), c = (c1 + c2) / 2, h = c1 * c2 == 0 ? h1 + h2 : (h1 + dh / 2 + 2 * Math.PI) % (2 * Math.PI);
		double t = 1 - 0.17 * Math.cos(h - Math.toRadians(30)) + 0.24 * Math.cos(2 * h) + 0.32 * Math.cos(3 * h + Math.toRadians(6))
			- 0.20 * Math.cos(4 * h - Math.toRadians(63));
		double dl = (q[0] - p[0]) / (1 + 0.015 * l / Math.sqrt(20 + l)), dc = (c2 - c1) / (1 + 0.045 * c);
		double dH = 2 * Math.sqrt(c1 * c2) * Math.sin(dh / 2) / (1 + 0.015 * c * t);
		double rt = -2 * rc(c) * Math.sin(Math.toRadians(60) * Math.exp(-sq((Math.toDegrees(h) - 275) / 25)));
		return Math.sqrt(dl * dl + dc * dc + dH * dH + rt * dc * dH);
	}

	private static double rc(double c) {
		double c7 = c * c * c * c * c * c * c;
		return Math.sqrt(c7 / (c7 + 6103515625.0)); // 25^7
	}

	private static double hue(double a, double b) {
		double h = Math.atan2(b, a);
		return h < 0 ? h + 2 * Math.PI : h;
	}

	/** |ΔR| + |ΔG| + |ΔB| on 0..255 channels. */
	public static int abs(String a, String b) {
		int[] p = rgb(a), q = rgb(b);
		return Math.abs(p[0] - q[0]) + Math.abs(p[1] - q[1]) + Math.abs(p[2] - q[2]);
	}

	private static double linear(int channel) {
		return LINEAR[channel];
	}

	private static double pivot(double t) {
		double e = 216.0 / 24389, k = 24389.0 / 27;
		return t > e ? Math.cbrt(t) : (k * t + 16) / 116;
	}

	private static double sq(double v) {
		return v * v;
	}
}
