package dev.colorviewer;

import dev.colorviewer.ItemReader.Read;
import dev.colorviewer.core.Catalog;
import dev.colorviewer.core.Classifier;
import dev.colorviewer.core.Cleanliness;
import dev.colorviewer.core.Cleanliness.Clean;
import dev.colorviewer.core.Grade;
import dev.colorviewer.core.Kind;
import dev.colorviewer.core.Piece;
import dev.colorviewer.core.Sources.Item;
import dev.colorviewer.core.Target;
import dev.colorviewer.core.Target.Source;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * Everything shown about one piece. Tiers (ΔE to the closest colour) are SeymourAnalyzer's idea and belong to Seymour
 * pieces only; any other rare piece just gets the name of its colour when its hex is exactly a known one.
 * @param grade Seymour only: closest target and tier
 * @param named other kinds only: the known colour with exactly this hex, else null
 * @param clean other kinds only: how untouched the piece is
 * @param others Seymour only, shown while Shift is held: the next closest real colours in a tier (T2 or better) and the
 *               closest fade stages, closest first
 * @param fake   Seymour only: in a tier of an armour colour no piece of its slot has (a helmet in a chestplate's colour): "Fake T1"
 */
record Analysis(Read read, Kind kind, Grade grade, Target named, Clean clean, List<Grade> others, boolean fake) {
	/** null for anything that is not a rare leather piece (normal colour, dyed by its owner, not leather…). */
	static Analysis of(ItemStack stack) {
		Catalog c = ColorViewer.catalog;
		Read r = ItemReader.read(stack, c);
		if (r == null) return null;
		Kind kind = Classifier.classify(r.id(), r.hex(), r.dyeItem() != null, r.created(), c);
		if (kind == null) return null;
		if (kind == Kind.SEYMOUR) {
			List<Grade> ranked = r.hex() == null ? List.of() : ranked(r.hex());
			Grade grade = Grade.pick(ranked);
			// Shift list: up to 5 real colours in a tier, and up to 5 fade stages whatever their tier (fades off: none ranked).
			List<Grade> others = java.util.stream.Stream.concat(
					ranked.stream().filter(o -> o != grade && o.target().source() != Source.FADE && o.tier() != Grade.Tier.T3).limit(5),
					ranked.stream().filter(o -> o != grade && o.target().source() == Source.FADE).limit(5))
				.sorted(java.util.Comparator.comparingDouble(Grade::dE)).toList();
			boolean fake = grade != null && grade.tier() != Grade.Tier.T3 && c.wrongSlot(grade.target(), r.slot());
			return new Analysis(r, kind, grade, null, null, others, fake);
		}
		Target named = r.hex() == null ? null
			: c.targets().stream().filter(t -> t.hex().equals(r.hex()) && !r.id().equals(t.itemId())).findFirst().orElse(null);
		Item item = c.item(r.id());
		return new Analysis(r, kind, null, named, Cleanliness.of(r.attrs(), item != null && item.dungeon(), stack.getHoverName().getString()), List.of(), false);
	}

	/** A Seymour hex's colours, closest first, as its card grades them (fades off: none of theirs). */
	static List<Grade> ranked(String hex) {
		Catalog c = ColorViewer.catalog;
		return c.mergeSets(Grade.ranked(hex, c.targets(), Grade.LIMITS, t -> t.source() == Source.FADE && !ColorViewer.config.fades));
	}

	Piece piece(String where) {
		return new Piece(read.uuid(), read.id(), read.name(), read.hex() == null ? "" : read.hex(), read.slot(), kind, where, System.currentTimeMillis(),
			clean == null ? null : clean.badge());
	}
}
