package dev.colorviewer.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Colour distances. ΔE is CIE76: the straight-line distance between two colours in CIE L*a*b* (D65 white). */
public final class ColorMath {
	private static final Map<String, double[]> LAB = new ConcurrentHashMap<>();

	private ColorMath() {}

	/** "RRGGBB" → {r, g, b} in 0..255. */
	public static int[] rgb(String hex) {
		int v = Integer.parseInt(hex, 16);
		return new int[] {v >> 16 & 0xFF, v >> 8 & 0xFF, v & 0xFF};
	}

	public static String hex(int rgb) {
		return String.format("%06X", rgb & 0xFFFFFF);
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

	private static int gamma(double linear) {
		double c = linear <= 0.0031308 ? 12.92 * linear : 1.055 * Math.pow(linear, 1 / 2.4) - 0.055;
		return (int) Math.round(Math.clamp(c, 0, 1) * 255);
	}

	public static double deltaE(String a, String b) {
		return deltaE(lab(a), lab(b));
	}

	public static double deltaE(double[] p, double[] q) {
		return Math.sqrt(sq(p[0] - q[0]) + sq(p[1] - q[1]) + sq(p[2] - q[2]));
	}

	/** |ΔR| + |ΔG| + |ΔB| on 0..255 channels. */
	public static int abs(String a, String b) {
		int[] p = rgb(a), q = rgb(b);
		return Math.abs(p[0] - q[0]) + Math.abs(p[1] - q[1]) + Math.abs(p[2] - q[2]);
	}

	private static double linear(int channel) {
		double c = channel / 255.0;
		return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
	}

	private static double pivot(double t) {
		double e = 216.0 / 24389, k = 24389.0 / 27;
		return t > e ? Math.cbrt(t) : (k * t + 16) / 116;
	}

	private static double sq(double v) {
		return v * v;
	}
}
