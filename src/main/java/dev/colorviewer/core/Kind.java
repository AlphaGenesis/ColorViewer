package dev.colorviewer.core;

/** What makes a leather piece worth a look. */
public enum Kind {
	SEYMOUR("Seymour", 0xD9C48F),
	OG_FAIRY("OG Fairy", 0xFF4FE1),
	FAIRY("Fairy", 0xFF9ACD),
	BLEACHED("Bleached", 0xB08060),
	CRYSTAL("Crystal", 0xC9A6E0),
	GLITCHED("Glitched", 0x6FF2B5),
	SPOOK("Spook", 0xA855F7),
	EXOTIC("Exotic", 0xFF8C42);

	public final String label;
	public final int rgb;

	Kind(String label, int rgb) {
		this.label = label;
		this.rgb = rgb;
	}
}
