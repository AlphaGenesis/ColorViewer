package dev.colorviewer.core;

import dev.colorviewer.core.Sources.Item;
import java.util.regex.Pattern;

/**
 * The community's method: a piece is interesting when its hex is not its item's colour. The rest only names why.
 * Exotics can no longer be made, so only items of the shipped snapshot can be anything but Seymour.
 */
public final class Classifier {
	public static final String BLEACHED_HEX = "A06540";
	/** Before this date a black Wither piece is an exotic, after it a glitch (2020-11-20 UTC). */
	static final long WITHER_BLACK_BEFORE = 1605830400000L;
	private static final Pattern WITHER = Pattern.compile("(^|_)WITHER_(CHESTPLATE|LEGGINGS|BOOTS)$");

	private Classifier() {}

	/**
	 * @param hex          the piece's colour, or null when it has none
	 * @param dyedByPlayer a SkyBlock dye was applied to it
	 * @param createdMs    its creation time, 0 when unknown
	 * @return null when the piece wears a normal colour or cannot be exotic
	 */
	public static Kind classify(String id, String hex, boolean dyedByPlayer, long createdMs, Catalog c) {
		Known k = c.known();
		if (k == null) return null;
		if (k.seymour.contains(id)) return Kind.SEYMOUR;
		Item item = c.item(id);
		if (dyedByPlayer || item == null || !k.eligible.contains(id) || k.animated(id)) return null;
		if (hex == null) return Kind.BLEACHED;
		if (hex.equals(item.hex()) || k.normal(id).contains(hex)) return null;
		if (k.ogFairy.contains(hex) || k.ogFairySlot.getOrDefault(item.slot(), java.util.List.of()).contains(hex)) return Kind.OG_FAIRY;
		if (k.fairy.contains(hex)) return Kind.FAIRY;
		if (hex.equals(BLEACHED_HEX)) return Kind.BLEACHED;
		if (k.crystal.contains(hex)) return Kind.CRYSTAL;
		String prefix = k.glitched.get(hex);
		if (prefix != null && id.startsWith(prefix)) return Kind.GLITCHED;
		if (WITHER.matcher(id).find() && otherWitherColour(id, item.slot(), hex, c)) {
			return hex.equals("000000") && createdMs > 0 && createdMs < WITHER_BLACK_BEFORE ? Kind.EXOTIC : Kind.GLITCHED;
		}
		if (k.spook.contains(hex) && !id.startsWith("GREAT_SPOOK_")) return Kind.SPOOK;
		return Kind.EXOTIC;
	}

	/** Another Wither piece of the same slot wears this hex as its own colour (a Speed Wither in Power Wither's colour). */
	private static boolean otherWitherColour(String id, String slot, String hex, Catalog c) {
		return c.items().values().stream().anyMatch(o -> !o.id().equals(id) && o.slot().equals(slot) && WITHER.matcher(o.id()).find() && o.hex().equals(hex));
	}
}
