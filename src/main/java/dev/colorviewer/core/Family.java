package dev.colorviewer.core;

/**
 * Colour family of a hex and the community's value rank for it (1 is most wanted):
 * 1 blue and green, 2 red, yellow and orange, 3 black, grey and white, 4 purple and pink.
 */
public record Family(String name, int rank) {
	public static Family of(String hex) {
		int[] c = ColorMath.rgb(hex);
		double r = c[0] / 255.0, g = c[1] / 255.0, b = c[2] / 255.0;
		double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min, l = (max + min) / 2;
		double s = d == 0 ? 0 : d / (1 - Math.abs(2 * l - 1));
		if (l < 0.08) return new Family("Black", 3);
		if (l > 0.93) return new Family("White", 3);
		if (s < 0.15 || d < 0.06) return new Family(l < 0.2 ? "Black" : l > 0.85 ? "White" : "Gray", 3);
		double h = max == r ? 60 * (((g - b) / d) % 6) : max == g ? 60 * ((b - r) / d + 2) : 60 * ((r - g) / d + 4);
		if (h < 0) h += 360;
		if (h < 15 || h >= 345) return new Family("Red", 2);
		if (h < 45) return new Family(l < 0.35 ? "Brown" : "Orange", 2);
		if (h < 70) return new Family("Yellow", 2);
		if (h < 170) return new Family("Green", 1);
		if (h < 260) return new Family("Blue", 1);
		if (h < 290) return new Family("Purple", 4);
		return new Family("Pink", 4);
	}
}
