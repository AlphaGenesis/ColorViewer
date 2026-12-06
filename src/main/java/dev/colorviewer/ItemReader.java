package dev.colorviewer;

import dev.colorviewer.core.Catalog;
import dev.colorviewer.core.ColorMath;
import dev.colorviewer.core.Sources.Item;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;

/** Reads a SkyBlock leather piece from an ItemStack: Hypixel keeps its attributes (id, uuid, timestamp…) in custom data. */
final class ItemReader {
	/**
	 * @param hex      its colour (6 upper-case hex digits), null when it has none
	 * @param dyeItem  the SkyBlock dye applied to it, else null
	 * @param attrs    every SkyBlock attribute, as Java values (numbers, strings, maps, lists)
	 */
	record Read(String uuid, String id, String name, String hex, String slot, String dyeItem, long created, Map<String, Object> attrs) {}

	private ItemReader() {}

	/** null unless the stack is a SkyBlock leather piece (known id or leather item). */
	static Read read(ItemStack stack, Catalog catalog) {
		if (stack.isEmpty()) return null;
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) return null;
		CompoundTag tag = data.copyTag();
		String id = tag.getStringOr("id", "");
		if (id.isEmpty()) return null;
		Item known = catalog.item(id);
		String slot = known != null ? known.slot() : slot(stack);
		if (slot == null) return null;
		String uuid = tag.getStringOr("uuid", "");
		// Hypixel's own "color" attribute ("r:g:b") is the piece's real colour when set; the default leather brown means none.
		String hex = null;
		String attr = tag.getStringOr("color", "");
		String[] c = attr.split(":");
		if (c.length == 3 && !attr.equals("160:101:64")) {
			try {
				hex = ColorMath.hex(Integer.parseInt(c[0].trim()) << 16 | Integer.parseInt(c[1].trim()) << 8 | Integer.parseInt(c[2].trim()));
			} catch (NumberFormatException e) {
				hex = null;
			}
		}
		DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
		if (hex == null && dyed != null) hex = ColorMath.hex(dyed.rgb());
		String dye = tag.getStringOr("dye_item", "");
		// A known item goes by its plain name: no reforge, no stars, no Kuudra tier (the card has room for it whole).
		String name = known != null ? Catalog.shortName(known.name()) : stack.getHoverName().getString();
		return new Read(uuid, id, name, hex, slot, dye.isEmpty() ? null : dye, tag.getLongOr("timestamp", 0),
			map(tag, 0));
	}

	/** Stack (by identity, ItemStack does not override equals) → its uuid; a slot that changes holds a new stack. */
	private static final Map<ItemStack, String> UUIDS = new java.util.WeakHashMap<>();

	/** Just the SkyBlock uuid, cached so it is cheap for every slot of every frame. */
	static String uuid(ItemStack stack) {
		return UUIDS.computeIfAbsent(stack, s -> {
			CustomData data = s.get(DataComponents.CUSTOM_DATA);
			return data == null ? "" : data.copyTag().getStringOr("uuid", "");
		});
	}

	private static String slot(ItemStack stack) {
		if (stack.is(Items.LEATHER_HELMET)) return "HELMET";
		if (stack.is(Items.LEATHER_CHESTPLATE)) return "CHESTPLATE";
		if (stack.is(Items.LEATHER_LEGGINGS)) return "LEGGINGS";
		if (stack.is(Items.LEATHER_BOOTS)) return "BOOTS";
		return null;
	}

	private static Map<String, Object> map(CompoundTag tag, int depth) {
		Map<String, Object> out = new LinkedHashMap<>();
		for (String k : tag.keySet()) out.put(k, java(tag.get(k), depth));
		return out;
	}

	private static Object java(Tag t, int depth) {
		if (t instanceof NumericTag n) return n.box();
		if (t instanceof StringTag s) return s.value();
		if (depth > 3) return "…";
		if (t instanceof CompoundTag c) return map(c, depth + 1);
		if (t instanceof ListTag l) {
			List<Object> out = new ArrayList<>();
			for (Tag e : l) out.add(java(e, depth + 1));
			return out;
		}
		return String.valueOf(t);
	}
}
