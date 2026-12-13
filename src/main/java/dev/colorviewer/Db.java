package dev.colorviewer;

import dev.colorviewer.core.ColorMath;
import dev.colorviewer.core.Kind;
import java.util.EnumSet;
import java.util.Set;

/** The set builder's databases: the kinds of pieces that build their sets (the sidebar's rows under Set builder). */
enum Db {
	SEYMOUR("Seymour", null, Kind.SEYMOUR),
	EXOTIC("Exotic", null, Kind.EXOTIC),
	CRYSTAL("Crystal", "Crystal", Kind.CRYSTAL),
	FAIRY("Fairy", "Fairy", Kind.FAIRY, Kind.OG_FAIRY),
	SPOOK("Spook", "Great Spook", Kind.SPOOK),
	GLITCHED("Glitched", null, Kind.GLITCHED),
	BLEACHED("Bleached", null, Kind.BLEACHED);

	final String label;
	/** The catalog category of its own shades (Crystal's sixteen…), shown after the armour; null for none. */
	final String shades;
	final Set<Kind> kinds;

	Db(String label, String shades, Kind first, Kind... more) {
		this.label = label;
		this.shades = shades;
		this.kinds = EnumSet.of(first, more);
	}

	/** The database a piece of this kind builds in. */
	static Db of(Kind k) {
		for (Db d : values()) if (d.kinds.contains(k)) return d;
		return null;
	}

	/** Its armour sets are built in a colour you choose (and saved under a colour's name); not Seymour's, nor Bleached's (no colour). */
	boolean colourChosen() {
		return this != SEYMOUR && this != BLEACHED;
	}

	/** Seymour pieces are graded in tiers (T0, T1, T2); the others are not. */
	boolean tiers() {
		return this == SEYMOUR;
	}

	int rgb() {
		return 0xFF000000 | kinds.iterator().next().rgb;
	}

	/** The only colours its pieces come in (Crystal's sixteen, Fairy's and OG Fairy's, Spook's, Glitched's); null: any colour. */
	java.util.List<String> palette() {
		dev.colorviewer.core.Known k = ColorViewer.catalog.known();
		if (k == null) return null;
		return switch (this) {
			case CRYSTAL -> k.crystal;
			case FAIRY -> {
				java.util.Set<String> all = new java.util.LinkedHashSet<>(k.fairy);
				all.addAll(k.ogFairy);
				k.ogFairySlot.values().forEach(all::addAll);
				yield java.util.List.copyOf(all);
			}
			case SPOOK -> k.spook;
			case GLITCHED -> java.util.List.copyOf(k.glitched.keySet());
			default -> null;
		};
	}

	/** The colour of its palette closest to hex (hex itself when any colour exists). */
	String snap(String hex) {
		java.util.List<String> p = palette();
		return p == null || p.isEmpty() ? hex : p.stream().min(java.util.Comparator.comparingDouble(h -> ColorMath.deltaE(hex, h))).orElse(hex);
	}

	/**
	 * What a colour of its pieces is called, in its own names only: Seymour's closest colour (pure, dye, armour…); a
	 * palette's closest colour (Crystal by its first three digits: 1F0, FCF; the others by their hex); the others' closest
	 * common colour name (Plum, Pastel Pink…).
	 */
	String colourName(String hex) {
		if (palette() != null && !palette().isEmpty()) {
			String near = snap(hex);
			return this == CRYSTAL ? near.substring(0, 3) : near;
		}
		if (this == SEYMOUR) return ColorViewer.catalog.targets().stream()
			.filter(t -> t.source() != dev.colorviewer.core.Target.Source.FADE && t.source() != dev.colorviewer.core.Target.Source.PHASE)
			.min(java.util.Comparator.comparingDouble(t -> ColorMath.deltaE(hex, t.hex()))).map(t -> dev.colorviewer.core.Catalog.shortName(t.name())).orElse("#" + hex);
		return NAMES.stream().min(java.util.Comparator.comparingDouble(n -> ColorMath.deltaE(hex, n[1]))).map(n -> n[0]).orElse("#" + hex);
	}

	/** Common colour names and their hex (colour-names.txt: the xkcd colour survey's, CC0). */
	private static final java.util.List<String[]> NAMES = names();

	private static java.util.List<String[]> names() {
		try (var in = Db.class.getResourceAsStream("/colorviewer/colour-names.txt")) {
			if (in == null) return java.util.List.of();
			return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().filter(l -> !l.startsWith("#") && l.contains("\t"))
				.map(l -> l.split("\t")).toList();
		} catch (java.io.IOException e) {
			return java.util.List.of();
		}
	}
}
