package dev.colorviewer;

import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.Kind;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * In any open container: pieces picked by the set builder, Locate or Find pieces, ringed in black and a colour going round
 * the rainbow, seen on any piece (with, in Storage, the ender chest pages and backpacks that hold them); every rare piece
 * marked (Settings: a fill, a circle, an outline or its own outline, how opaque) in its tier's, pattern's or word's colour
 * (Seymour) or its kind's colour; the pieces of your complete saved sets, if you like, in a colour of your own.
 */
public final class Highlight {
	private static final Set<String> UUIDS = new HashSet<>();
	/** Find pieces: the list's pieces, lit wherever they show up, scanned or not. */
	private static java.util.List<dev.colorviewer.core.ListMatch.Want> wants = java.util.List.of();

	private Highlight() {}

	static void set(java.util.Collection<String> uuids) {
		UUIDS.clear();
		UUIDS.addAll(uuids);
	}

	/**
	 * Outlines these pieces and posts in the chat where each one was last seen; those last seen in a chest of the world
	 * ("Chest (12, 64, -3)") also get a waypoint there, kept until cleared.
	 */
	static void show(java.util.List<dev.colorviewer.core.Piece> pieces) {
		set(pieces.stream().map(dev.colorviewer.core.Piece::uuid).toList());
		for (var p : pieces) {
			java.util.regex.Matcher m = p.where() == null ? null : AT.matcher(p.where());
			if (m == null || !m.find()) continue;
			int x = Integer.parseInt(m.group(1)), y = Integer.parseInt(m.group(2)), z = Integer.parseInt(m.group(3));
			var all = ColorViewer.config.waypoints;
			Config.Waypoint same = all.stream().filter(w -> w.x() == x && w.y() == y && w.z() == z).findFirst().orElse(null);
			if (same == null) all.add(new Config.Waypoint(x, y, z, p.name()));
			else if (!same.label().contains(p.name())) all.set(all.indexOf(same), new Config.Waypoint(x, y, z, same.label() + ", " + p.name()));
		}
		ColorViewer.config.save();
		ColorViewer.chat(Lines.text(pieces.size() + " piece(s) highlighted in your containers. /colorviewer clear removes it.", Lines.GOOD));
		for (var p : pieces)
			net.minecraft.client.Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Lines.text("  " + p.name() + " #" + p.hex() + "  →  ", Lines.GRAY)
				.append(Lines.text(p.where() == null ? "unknown" : p.where(), Lines.WHITE)));
	}

	/** Find pieces: lights these pieces up wherever they are; yours (same hex) at once, with the chat and waypoints of {@link #show}. */
	static void find(java.util.List<dev.colorviewer.core.ListMatch.Want> list) {
		wants = java.util.List.copyOf(list);
		java.util.List<dev.colorviewer.core.Piece> found = list.stream().flatMap(w -> dev.colorviewer.core.ListMatch.hits(w, Collection.all(), 0, false).stream())
			.map(dev.colorviewer.core.ListMatch.Hit::piece).distinct().toList();
		if (found.isEmpty()) set(java.util.List.of());
		else show(found);
		long missing = list.stream().filter(w -> dev.colorviewer.core.ListMatch.hits(w, Collection.all(), 0, false).isEmpty()).count();
		if (missing > 0) ColorViewer.chat(Lines.text(missing + " not in your collection: they light up wherever you open them.", Lines.GRAY));
	}

	static java.util.List<dev.colorviewer.core.ListMatch.Want> wants() {
		return wants;
	}

	/** A piece to light up: one of those shown (by uuid), or (its analysis) one of the list of Find pieces. */
	static boolean lit(String uuid, Analysis a) {
		if (uuid != null && UUIDS.contains(uuid)) return true;
		String hex = a == null ? null : a.read().hex();
		if (hex == null || hex.length() != 6) return false;
		return wants.stream().anyMatch(w -> (w.slot() == null || w.slot().equals(a.read().slot()))
			&& (w.pattern() ? dev.colorviewer.core.HexPattern.fits(w.hex(), hex) : w.hex().equals(hex)));
	}

	/** Hypixel's Storage: the slots of its ender chest pages (9 to 17) and backpacks (27 to 44) a piece lit was scanned in. */
	static Set<Integer> storage(AbstractContainerScreen<?> screen) {
		if (UUIDS.isEmpty() || !screen.getTitle().getString().equals("Storage")) return Set.of();
		java.util.List<String> where = UUIDS.stream().map(Collection::get).filter(p -> p != null && p.where() != null).map(dev.colorviewer.core.Piece::where).toList();
		Set<Integer> out = new java.util.TreeSet<>();
		for (int i = 9; i <= 44 && i < screen.getMenu().slots.size(); i++) {
			String in = i <= 17 ? "Ender Chest (" + (i - 8) + "/" : i >= 27 ? "(Slot #" + (i - 26) + ")" : null; // their pages' titles: "Ender Chest (2/9)", "Jumbo Backpack (Slot #3)"
			if (in != null && where.stream().anyMatch(w -> w.contains(in))) out.add(i);
		}
		return out;
	}

	static void clear() {
		UUIDS.clear();
		wants = java.util.List.of();
		if (ColorViewer.config.waypoints.isEmpty()) return;
		ColorViewer.config.waypoints.clear();
		ColorViewer.config.save();
	}

	/** Where a scan saw a piece in a chest of the world: "Chest (12, 64, -3)". */
	private static final java.util.regex.Pattern AT = java.util.regex.Pattern.compile("\\((-?\\d+), (-?\\d+), (-?\\d+)\\)$");

	/** Every tick in a world: each waypoint a glowing cube, seen through walls, its pieces and coordinates over it. */
	static void waypoints(net.minecraft.client.Minecraft mc) {
		if (mc.level == null || ColorViewer.config.waypoints.isEmpty()) return;
		try (var c = mc.collectPerTickGizmos()) {
			for (Config.Waypoint w : ColorViewer.config.waypoints) {
				net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(w.x(), w.y(), w.z());
				net.minecraft.gizmos.Gizmos.cuboid(pos, net.minecraft.gizmos.GizmoStyle.strokeAndFill(0xFFFF8A1F, 3, 0x55FF8A1F)).setAlwaysOnTop();
				net.minecraft.gizmos.Gizmos.billboardTextOverBlock(w.label(), pos, 1, 0xFFFFB347, net.minecraft.gizmos.TextGizmo.Style.DEFAULT_SCALE).setAlwaysOnTop();
				net.minecraft.gizmos.Gizmos.billboardTextOverBlock(w.x() + ", " + w.y() + ", " + w.z(), pos, 0, 0xFFFFFFFF, net.minecraft.gizmos.TextGizmo.Style.DEFAULT_SCALE)
					.setAlwaysOnTop();
			}
		}
	}

	static boolean active() {
		return !UUIDS.isEmpty() || !wants.isEmpty();
	}

	/** Called before the slot's item is drawn (SlotBackgroundMixin); slot coordinates are already the screen's. */
	public static void background(GuiGraphicsExtractor g, Slot slot) {
		if (slot.hasItem()) behind(g, slot.getItem(), slot.x, slot.y);
	}

	/**
	 * An item drawn on a screen without slots (a profile viewer: ItemMixin): the same background behind it as in a
	 * container's slot. Not on the HUD, nor in containers (their slots have it), nor on this mod's screens.
	 */
	public static void viewerItem(GuiGraphicsExtractor g, net.minecraft.world.item.ItemStack stack, int x, int y) {
		var screen = net.minecraft.client.Minecraft.getInstance().gui.screen();
		if (screen == null || screen instanceof AbstractContainerScreen || screen instanceof PanelScreen || screen instanceof RevealScreen) return;
		behind(g, stack, x, y);
	}

	/** The marks of Settings, in their order. */
	static final String[] STYLES = {"Fill", "Circle", "Outline", "Item outline"};

	/**
	 * A rare piece's mark, 16 × 16 from (x, y), in the style chosen: its first colour (a fill, a circle, an outline, its own
	 * outline), and the second when it has two (the fill's corner, the outline's inside); a piece of a complete set in its colour.
	 */
	private static void behind(GuiGraphicsExtractor g, net.minecraft.world.item.ItemStack stack, int x, int y) {
		Config cfg = ColorViewer.config;
		String uuid = ItemReader.uuid(stack);
		if (cfg.setMarkers && !uuid.isEmpty() && built().contains(uuid)) {
			dev.colorviewer.core.Piece p = Collection.get(uuid);
			Integer own = cfg.setOwnRgb ? Integer.valueOf(cfg.setRgb) : p == null || p.hex().length() != 6 ? null : Integer.parseInt(p.hex(), 16);
			if (own != null) mark(g, x, y, java.util.List.of(own), ItemReader.slot(stack), cfg.setLight, cfg.setAlpha);
			return;
		}
		Analysis a = cfg.markers ? InfoPanel.analysis(stack) : null;
		java.util.List<Integer> c = a == null ? java.util.List.of() : colours(a);
		if (!c.isEmpty()) mark(g, x, y, c, ItemReader.slot(stack), cfg.rareLight, cfg.rareAlpha);
	}

	/** The mark of Settings (its style) in these colours made lighter or darker, this opaque, 16 × 16 from (x, y), for a piece of that slot (null: none). */
	static void mark(GuiGraphicsExtractor g, int x, int y, java.util.List<Integer> c, String slot, float light, float opacity) {
		Config cfg = ColorViewer.config;
		int alpha = Math.round(Math.clamp(opacity, 0, 1) * 255) << 24, first = alpha | dev.colorviewer.core.FadePlan.shade(c.getFirst() & 0xFFFFFF, light);
		if (alpha == 0) return;
		int second = c.size() > 1 ? alpha | dev.colorviewer.core.FadePlan.shade(c.get(1) & 0xFFFFFF, light) : first;
		boolean[][] edge = cfg.markerStyle == 3 ? edge(slot) : null;
		switch (edge == null && cfg.markerStyle == 3 ? 2 : cfg.markerStyle) {
			case 1 -> {
				for (int i = 0; i < 16; i++) { // a disc, row by row
					int half = (int) Math.round(Math.sqrt(64 - (i + 0.5 - 8) * (i + 0.5 - 8)));
					g.fill(x + 8 - half, y + i, x + 8 + half, y + i + 1, first);
				}
			}
			case 2 -> {
				g.outline(x, y, 16, 16, first);
				g.outline(x + 1, y + 1, 14, 14, second);
			}
			case 3 -> {
				for (int j = 0; j < 18; j++)
					for (int i = 0; i < 18; i++) if (edge[j][i]) g.fill(x + i - 1, y + j - 1, x + i, y + j, first);
			}
			default -> {
				g.fill(x, y, x + 16, y + 16, first);
				for (int i = 0; second != first && i < 7; i++) g.fill(x, y + i, x + 7 - i, y + i + 1, second);
			}
		}
	}

	/** The pixels around each leather piece's shape (its texture and overlay), by slot; null for another item. */
	private static final java.util.Map<String, boolean[][]> EDGES = new java.util.HashMap<>();

	// shortcut: read once per game, a resource pack changing the leather textures shows the old outline until a restart.
	private static boolean[][] edge(String slot) {
		if (slot == null) return null;
		return EDGES.computeIfAbsent(slot, s -> {
			boolean[][] mask = new boolean[16][16];
			String name = "leather_" + s.toLowerCase(java.util.Locale.ROOT);
			for (String tex : new String[] {name, name + "_overlay"}) {
				var res = net.minecraft.client.Minecraft.getInstance().getResourceManager()
					.getResource(net.minecraft.resources.Identifier.fromNamespaceAndPath("minecraft", "textures/item/" + tex + ".png"));
				if (res.isEmpty()) continue;
				try (var in = res.get().open(); var img = com.mojang.blaze3d.platform.NativeImage.read(in)) {
					for (int y = 0; y < 16; y++)
						for (int x = 0; x < 16; x++) mask[y][x] |= img.getPixel(x * img.getWidth() / 16, y * img.getHeight() / 16) >>> 24 != 0;
				} catch (java.io.IOException e) {
					ColorViewer.LOG.warn("ColorViewer: could not read {}", tex, e);
				}
			}
			return dev.colorviewer.core.Silhouette.edge(mask);
		});
	}

	/** The uuids of the pieces of your complete saved sets, worked out again every second (not for every slot of every frame). */
	private static Set<String> built = Set.of();
	private static long builtAt;

	private static Set<String> built() {
		long now = System.currentTimeMillis();
		if (now - builtAt < 1000) return built;
		builtAt = now;
		return built = SavedSets.all().stream().filter(SavedSets::complete).flatMap(s -> s.pieces().values().stream()).collect(java.util.stream.Collectors.toSet());
	}

	/**
	 * A rare piece's colours, the one that matters most first: its kind's, or for Seymour its tier's (T2 or better), its
	 * pattern's, its word's. A hex that is a word comes before its tier. None for a T3 with neither.
	 */
	static java.util.List<Integer> colours(Analysis a) {
		if (a.kind() != Kind.SEYMOUR) return java.util.List.of(0xFF000000 | a.kind().rgb);
		java.util.List<Integer> out = new java.util.ArrayList<>();
		if (a.grade() != null && a.grade().tier() != Tier.T3) out.add(0xFF000000 | Lines.tierColor(a.grade()));
		String hex = a.read().hex();
		if (hex == null) return out;
		for (Card.Chip c : Card.patterns(hex)) {
			boolean whole = c.argb() == Ui.GOOD && dev.colorviewer.core.HexPattern.word(hex).word().length() == 6;
			out.add(whole ? 0 : out.size(), c.argb());
		}
		return out;
	}

	static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
		if (!active()) return;
		Set<Integer> pages = storage(screen);
		for (int i = 0; i < screen.getMenu().slots.size(); i++) {
			Slot slot = screen.getMenu().slots.get(i);
			if (slot.getItem().isEmpty() || !pages.contains(i) && !lit(ItemReader.uuid(slot.getItem()), wants.isEmpty() ? null : InfoPanel.analysis(slot.getItem()))) continue;
			int x = screen.leftPos + slot.x, y = screen.topPos + slot.y;
			// Black, then two pixels going round the rainbow (once every 2 s): no piece's colour hides it.
			int c = java.awt.Color.HSBtoRGB(System.currentTimeMillis() % 2000 / 2000f, 1, 1);
			g.outline(x - 2, y - 2, 20, 20, 0xFF000000);
			g.outline(x - 1, y - 1, 18, 18, c);
			g.outline(x, y, 16, 16, c);
		}
	}
}
