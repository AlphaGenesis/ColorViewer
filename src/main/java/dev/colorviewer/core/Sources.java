package dev.colorviewer.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.colorviewer.core.Target.Source;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses the public sources: Hypixel's item list, NotEnoughUpdates-REPO dye files (MIT) and SeymourAnalyzer's colour list (GPL-3.0). */
public final class Sources {
	/** One leather armor piece of the Hypixel item list. slot: HELMET, CHESTPLATE, LEGGINGS or BOOTS. */
	public record Item(String id, String name, String hex, String slot, String set, String category, boolean dungeon) {}

	private static final Pattern FORMAT = Pattern.compile("§.");
	private static final Pattern HEX = Pattern.compile("#([0-9A-Fa-f]{6})");

	private Sources() {}

	/** Leather pieces of https://api.hypixel.net/v2/resources/skyblock/items. Throws on anything that is not that JSON. */
	public static List<Item> parseHypixel(String json) {
		JsonObject root = JsonParser.parseString(json).getAsJsonObject();
		if (!root.has("items")) throw new IllegalArgumentException("not the Hypixel item list");
		List<Item> out = new ArrayList<>();
		for (JsonElement e : root.getAsJsonArray("items")) {
			JsonObject o = e.getAsJsonObject();
			String material = str(o, "material");
			if (!o.has("color") || !material.startsWith("LEATHER_")) continue;
			String[] c = str(o, "color").split(",");
			if (c.length != 3) continue;
			String hex = ColorMath.hex(Integer.parseInt(c[0].trim()) << 16 | Integer.parseInt(c[1].trim()) << 8 | Integer.parseInt(c[2].trim()));
			String slot = material.substring("LEATHER_".length());
			String id = str(o, "id");
			JsonObject museum = o.has("museum_data") ? o.getAsJsonObject("museum_data") : new JsonObject();
			String set = museum.has("armor_set_donation_xp") && !museum.getAsJsonObject("armor_set_donation_xp").isEmpty()
				? museum.getAsJsonObject("armor_set_donation_xp").keySet().iterator().next()
				: id.replaceFirst("_(HELMET|CHESTPLATE|LEGGINGS|BOOTS|LEGS|HAT|HOOD)$", "");
			String category = museum.has("category") ? museum.get("category").getAsString() : "OTHER";
			boolean dungeon = o.has("dungeon_item") && o.get("dungeon_item").getAsBoolean();
			out.add(new Item(id, plain(str(o, "name")), hex, slot, set, category, dungeon));
		}
		if (out.isEmpty()) throw new IllegalArgumentException("the Hypixel item list has no leather piece");
		return out;
	}

	/**
	 * Targets of one NEU dye file: "…to #7FFFD4!" gives one dye colour; "…between #048F95 and #088D97!" (fade dyes)
	 * gives its two ends as stage 1 and stage 2. Empty when the lore names no colour.
	 */
	public static List<Target> parseNeuDye(String displayName, List<String> lore) {
		String name = plain(displayName);
		String text = plain(String.join(" ", lore));
		List<String> hexes = new ArrayList<>();
		Matcher m = HEX.matcher(text);
		while (m.find()) hexes.add(m.group(1).toUpperCase());
		if (text.contains("between") && hexes.size() >= 2) {
			List<Target> out = new ArrayList<>();
			for (int i = 0; i < hexes.size(); i++) out.add(new Target(name + " — stage " + (i + 1), hexes.get(i), Source.FADE));
			return out;
		}
		return hexes.isEmpty() ? List.of() : List.of(new Target(name, hexes.getFirst(), Source.DYE));
	}

	/**
	 * NEU's dyes with SeymourAnalyzer's colors.json (GPL-3.0, maintained by Schnerry): its fade stages ("Dusk Dye -
	 * Stage 27", every stage) replace NEU's two ends, and its target colours come along as SEYMOUR targets (the catalog
	 * keeps only those whose hex it has nowhere else). Throws on anything that is not that file.
	 */
	public static List<Target> withSeymour(List<Target> neu, String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		if (!o.has("FADE_DYES") || o.getAsJsonObject("FADE_DYES").isEmpty()) throw new IllegalArgumentException("not SeymourAnalyzer's colors.json");
		List<Target> out = new ArrayList<>(neu.stream().filter(t -> t.source() != Source.FADE).toList());
		if (o.has("TARGET_COLORS")) o.getAsJsonObject("TARGET_COLORS").entrySet().forEach(e -> out.add(new Target(e.getKey(), hex(e.getValue()), Source.SEYMOUR)));
		o.getAsJsonObject("FADE_DYES").entrySet().forEach(e -> out.add(new Target(e.getKey(), hex(e.getValue()), Source.FADE)));
		return out;
	}

	private static String hex(JsonElement e) {
		String h = e.getAsString().replace("#", "").toUpperCase();
		if (!h.matches("[0-9A-F]{6}")) throw new IllegalArgumentException("not a hex: " + h);
		return h;
	}

	static String plain(String s) {
		return FORMAT.matcher(s).replaceAll("").trim();
	}

	private static String str(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
	}
}
