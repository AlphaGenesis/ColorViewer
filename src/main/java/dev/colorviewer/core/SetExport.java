package dev.colorviewer.core;

import dev.colorviewer.core.Catalog.ArmorSet;
import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.Sources.Item;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Seymour pieces as text to paste anywhere: grouped by the set of their closest colour, one line per slot, no padding
 * (spaces do not survive a paste). An armor colour counts for its own slot in its set ("Arachne (3p)", Chestplate);
 * any other colour (dye, fade stage, a set of one colour merged as "Angler (3p)") is a group of its own and counts for
 * the piece's slot. T3 pieces match nothing:
 * they come last, by hex.
 */
public final class SetExport {
	/** @param slot the piece's own slot (HELMET…) */
	public record Graded(String hex, String slot, Grade grade) {}

	private SetExport() {}

	public static String text(List<Graded> pieces, Catalog c) {
		Map<String, Map<String, List<Graded>>> groups = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		Map<String, List<Graded>> far = bySlot();
		for (Graded p : pieces) {
			if (p.grade().tier() == Tier.T3) {
				far.computeIfAbsent(p.slot(), k -> new ArrayList<>()).add(p);
				continue;
			}
			Target t = p.grade().target();
			Item item = t.itemId() == null ? null : c.item(t.itemId());
			ArmorSet set = item == null ? null : c.setOf(item.id());
			groups.computeIfAbsent(set != null ? set.name() : t.name(), k -> bySlot())
				.computeIfAbsent(set != null ? item.slot() : p.slot(), k -> new ArrayList<>()).add(p);
		}
		StringBuilder b = new StringBuilder();
		groups.forEach((name, slots) -> group(b, name, slots, SetExport::tiers));
		if (!far.isEmpty()) group(b, "T3 (no close colour)", far, l -> l.stream().map(p -> "#" + p.hex()).collect(Collectors.joining(" / ")));
		return b.toString();
	}

	/** A piece of the missing list: the Seymour piece to find for a set's slot, in that slot's colour, and the tiers that do. */
	public record Wanted(String set, String slot, String piece, String hex, Set<Tier> tiers) {}

	/**
	 * The missing list by set: "Arachne (3p) - #8B0000", then "Cashmere Jacket | T0 - T1 - T2" per slot, the pieces padded
	 * with spaces (tabs paste at odd widths) so the bars line up, all in a ``` block so Discord shows it monospaced. A set
	 * whose slots want different colours names the colour on each line instead.
	 */
	public static String missing(List<Wanted> list) {
		Map<String, List<Wanted>> bySet = new LinkedHashMap<>();
		for (Wanted w : list) bySet.computeIfAbsent(w.set(), k -> new ArrayList<>()).add(w);
		int pad = list.stream().mapToInt(w -> w.piece().length()).max().orElse(1);
		StringBuilder b = new StringBuilder();
		bySet.forEach((set, ws) -> {
			ws.sort(Comparator.comparingInt(w -> Catalog.SLOTS.indexOf(w.slot())));
			boolean oneHex = ws.stream().map(Wanted::hex).distinct().count() == 1;
			if (!b.isEmpty()) b.append('\n');
			b.append(set).append(oneHex ? " - #" + ws.getFirst().hex() : "").append('\n');
			for (Wanted w : ws) {
				String tiers = w.tiers() == null ? "" : w.tiers().stream().sorted().map(Tier::name).collect(Collectors.joining(" - "));
				String line = String.format(Locale.ROOT, "%-" + pad + "s", w.piece()) + (oneHex ? "" : " | #" + w.hex()) + (tiers.isEmpty() ? "" : " | " + tiers);
				b.append(line.stripTrailing()).append('\n');
			}
		});
		return "```\n" + b + "```\n";
	}

	/** A piece listed for the Seymour café: its label (the slot, Helmet…), hex, and the line under it (its closest colour), or null. */
	public record Listed(String label, String hex, String detail) {}

	/**
	 * The pieces numbered, each "1. Helmet | #00FF00 | 0xFx0x" then the line under it ("Closest : … | ΔE 1.5 | ABS 20"),
	 * a blank line between two.
	 */
	public static String listing(List<Listed> pieces) {
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < pieces.size(); i++) {
			Listed p = pieces.get(i);
			if (i > 0) b.append('\n');
			b.append(i + 1).append(". ").append(p.label()).append(" | #").append(p.hex()).append(" | ").append(HexPattern.axbxcx(p.hex())).append('\n');
			if (p.detail() != null) b.append(p.detail()).append('\n');
		}
		return b.toString();
	}

	/** "T1 / T2", best first. */
	private static String tiers(List<Graded> l) {
		return l.stream().map(p -> p.grade().tier()).sorted().map(t -> t == Tier.PERFECT ? "Perfect" : t.name()).collect(Collectors.joining(" / "));
	}

	private static Map<String, List<Graded>> bySlot() {
		return new TreeMap<>(Comparator.comparingInt(Catalog.SLOTS::indexOf));
	}

	private static void group(StringBuilder b, String name, Map<String, List<Graded>> slots, java.util.function.Function<List<Graded>, String> what) {
		if (!b.isEmpty()) b.append('\n');
		b.append(name).append('\n');
		slots.forEach((slot, l) -> b.append(slot.charAt(0)).append(slot.substring(1).toLowerCase(Locale.ROOT)).append(" - ").append(what.apply(l)).append('\n'));
	}
}
