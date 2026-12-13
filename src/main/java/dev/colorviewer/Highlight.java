package dev.colorviewer;

import dev.colorviewer.core.Grade.Tier;
import dev.colorviewer.core.Kind;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * In any open container: pieces picked by the set builder, outlined in gold; every rare piece on a background of its
 * tier's colour (Seymour, T2 or better) or its kind's colour.
 */
public final class Highlight {
	private static final Set<String> UUIDS = new HashSet<>();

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

	static void clear() {
		UUIDS.clear();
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
		return !UUIDS.isEmpty();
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

	/**
	 * A rare piece's background, 16 × 16 from (x, y): its tier's colour (Seymour, T2 or better), else its kind's; green for a
	 * hex that is a word, or has one and no tier.
	 */
	private static void behind(GuiGraphicsExtractor g, net.minecraft.world.item.ItemStack stack, int x, int y) {
		Analysis a = InfoPanel.analysis(stack);
		if (a == null) return;
		boolean seymour = a.kind() == Kind.SEYMOUR, tier = a.grade() != null && a.grade().tier() != Tier.T3;
		var w = seymour && a.read().hex() != null ? dev.colorviewer.core.HexPattern.word(a.read().hex()) : null;
		boolean word = w != null && (!tier || w.word().length() == 6);
		if (!word && seymour && !tier) return;
		int rgb = word ? Lines.GOOD : a.grade() != null ? Lines.tierColor(a.grade()) : a.kind().rgb;
		g.fill(x, y, x + 16, y + 16, 0x99000000 | rgb);
	}

	static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
		if (UUIDS.isEmpty()) return;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.getItem().isEmpty() || !UUIDS.contains(ItemReader.uuid(slot.getItem()))) continue;
			int x = screen.leftPos + slot.x, y = screen.topPos + slot.y;
			g.fill(x, y, x + 16, y + 16, 0x55FFD700);
			g.outline(x - 1, y - 1, 18, 18, 0xFFFFD700);
		}
	}
}
