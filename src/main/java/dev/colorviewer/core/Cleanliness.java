package dev.colorviewer.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * How untouched a piece is, from its SkyBlock attributes (field names checked on 307 auction house pieces, 2026-12-01).
 * HYPERCLEAN: the base piece. CLEAN: only enchantments. CER: a reforge, maybe enchantments, nothing else. NONE: anything more.
 * Only what the piece shows counts: not its anvil uses, nor an old reforge its name no longer wears.
 */
public final class Cleanliness {
	public enum Badge {HYPERCLEAN, CLEAN, CER, NONE}

	/** defects: every addition, reforge and enchantments included, in display form ("Recomb", "★×5"). */
	public record Clean(Badge badge, List<String> defects) {}

	private Cleanliness() {}

	/** {@code shown}: the name the piece is shown with ("Fierce Superior Dragon Chestplate"), null when unknown. */
	public static Clean of(Map<String, Object> a, boolean nativeDungeon, String shown) {
		List<String> other = new ArrayList<>();
		if (num(a, "rarity_upgrades") > 0) other.add("Recomb");
		int hpb = num(a, "hot_potato_count");
		if (hpb > 0) other.add(hpb > 10 ? "HPB ×10 + Fuming ×" + (hpb - 10) : "HPB ×" + hpb);
		int stars = Math.max(num(a, "upgrade_level"), num(a, "dungeon_item_level"));
		if (stars > 0) other.add("★×" + stars);
		if (num(a, "dungeon_item") > 0 && !nativeDungeon) other.add("Dungeonized");
		if (present(a, "gems")) other.add("Gemstones");
		if (present(a, "runes")) other.add("Rune");
		if (present(a, "ability_scroll")) other.add("Ability scroll");
		if (present(a, "attributes")) other.add("Attributes");
		if (num(a, "art_of_peace_count") > 0) other.add("Art of Peace");
		if (present(a, "skin")) other.add("Skin");
		if (present(a, "booster_tiers")) other.add("Boosters");
		if (num(a, "donated_museum") > 0) other.add("Museum");

		boolean reforge = present(a, "modifier") && (shown == null || letters(shown).contains(letters(String.valueOf(a.get("modifier")))));
		boolean enchants = present(a, "enchantments");
		List<String> all = new ArrayList<>();
		if (reforge) all.add("Reforge: " + a.get("modifier"));
		if (enchants) all.add("Enchants" + (a.get("enchantments") instanceof Map<?, ?> m ? " (" + m.size() + ")" : ""));
		all.addAll(other);
		Badge badge = !other.isEmpty() ? Badge.NONE : reforge ? Badge.CER : enchants ? Badge.CLEAN : Badge.HYPERCLEAN;
		return new Clean(badge, List.copyOf(all));
	}

	/** Its letters alone, lower case: "pitchin" is in "Pitchin' Superior…". */
	private static String letters(String s) {
		return s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z]", "");
	}

	private static int num(Map<String, Object> a, String key) {
		return a.get(key) instanceof Number n ? n.intValue() : 0;
	}

	/** Set and not empty (an empty map or list counts as absent). */
	private static boolean present(Map<String, Object> a, String key) {
		Object v = a.get(key);
		if (v == null) return false;
		if (v instanceof Map<?, ?> m) return !m.isEmpty();
		if (v instanceof Collection<?> c) return !c.isEmpty();
		if (v instanceof String s) return !s.isEmpty();
		return true;
	}
}
