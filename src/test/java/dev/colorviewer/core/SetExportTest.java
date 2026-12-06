package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.SetExport.Graded;
import dev.colorviewer.core.Sources.Item;
import dev.colorviewer.core.Target.Source;
import java.util.List;
import org.junit.jupiter.api.Test;

class SetExportTest {
	@Test
	void missingListLinesUpWithSpaces() {
		var all = java.util.EnumSet.of(Tier.T0, Tier.T1, Tier.T2);
		String text = SetExport.missing(List.of(
			new SetExport.Wanted("Arachne (3p)", "LEGGINGS", "Satin Trousers", "8B0000", all),
			new SetExport.Wanted("Arachne (3p)", "CHESTPLATE", "Cashmere Jacket", "8B0000", all),
			new SetExport.Wanted("Arachne (3p)", "BOOTS", "Oxford Shoes", "8B0000", java.util.EnumSet.of(Tier.T1)),
			new SetExport.Wanted("Mixed", "HELMET", "Velvet Top Hat", "123456", java.util.EnumSet.of(Tier.T2)),
			new SetExport.Wanted("Mixed", "BOOTS", "Oxford Shoes", "654321", null)));
		assertEquals("""
			```
			Arachne (3p) - #8B0000
			Cashmere Jacket | T0 - T1 - T2
			Satin Trousers  | T0 - T1 - T2
			Oxford Shoes    | T1

			Mixed
			Velvet Top Hat  | #123456 | T2
			Oxford Shoes    | #654321
			```
			""", text);
	}

	@Test
	void groupsBySetThenSlotBestTierFirst() {
		Catalog c = Catalog.build(List.of(
			new Item("ARACHNE_CHESTPLATE", "Arachne's Chestplate", "3C3C3C", "CHESTPLATE", "ARACHNE", "Combat", false),
			new Item("ARACHNE_LEGGINGS", "Arachne's Leggings", "2B2B2B", "LEGGINGS", "ARACHNE", "Combat", false),
			new Item("ARACHNE_BOOTS", "Arachne's Boots", "1A1A1A", "BOOTS", "ARACHNE", "Combat", false)), List.of(), Known.load(), 1);
		Target chest = new Target("Arachne's Chestplate", "3C3C3C", Source.ARMOR, "ARACHNE_CHESTPLATE");
		Target boots = new Target("Arachne's Boots", "1A1A1A", Source.ARMOR, "ARACHNE_BOOTS");
		String text = SetExport.text(List.of(
			new Graded("3D3D3F", "HELMET", new Grade(chest, 3, 5, Tier.T2)),   // a hat in the chestplate's colour counts as Chestplate
			new Graded("3C3C3E", "CHESTPLATE", new Grade(chest, 1.5, 2, Tier.T1)),
			new Graded("1A1A1B", "BOOTS", new Grade(boots, 0.4, 1, Tier.T0)),
			new Graded("7FFFD5", "LEGGINGS", new Grade(new Target("Aquamarine Dye", "7FFFD4", Source.DYE), 0.3, 1, Tier.T0)),
			new Graded("123456", "BOOTS", new Grade(chest, 30, 99, Tier.T3))), c);
		assertEquals("""
			Aquamarine Dye
			Leggings - T0

			Arachne (3p)
			Chestplate - T1 / T2
			Boots - T0

			T3 (no close colour)
			Boots - #123456
			""", text);
	}
}
