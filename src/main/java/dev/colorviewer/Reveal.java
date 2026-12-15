package dev.colorviewer;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Spots a Seymour purchase: a Seymour piece the inventory did not hold appears shortly after a menu titled "Seymour"
 * was open. Then shows the chest reveal once no other screen is open (closing a server menu ourselves would desync it).
 */
final class Reveal {
	/** How long after Seymour's menu a new piece still counts as bought there. */
	private static final long WINDOW_MS = 15_000;
	private static long seymourAt;
	private static final Set<String> KNOWN = new HashSet<>();
	private static boolean primed;
	private static int ticks;
	private static ItemStack queued;

	private Reveal() {}

	static void opened(AbstractContainerScreen<?> screen) {
		// shortcut: the menu is found by its title; to check in game, the title may differ
		if (screen.getTitle().getString().toLowerCase(Locale.ROOT).contains("seymour")) seymourAt = System.currentTimeMillis();
	}

	static void tick(Minecraft mc) {
		if (mc.player == null) {
			primed = false;
			KNOWN.clear();
			return;
		}
		if (++ticks % 5 == 0) {
			Inventory inv = mc.player.getInventory();
			boolean recent = System.currentTimeMillis() - seymourAt < WINDOW_MS;
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack s = inv.getItem(i);
				if (s.isEmpty()) continue;
				String uuid = ItemReader.uuid(s);
				if (uuid.isEmpty() || KNOWN.contains(uuid)) continue;
				ItemReader.Read r = ItemReader.read(s, ColorViewer.catalog);
				if (r == null) continue;
				KNOWN.add(uuid);
				if (primed && recent && ColorViewer.catalog.known() != null && ColorViewer.catalog.known().seymour.contains(r.id())) queued = s.copy();
			}
			primed = true; // pieces held when joining are known, not new
		}
		if (queued != null && mc.gui.screen() == null) {
			ItemStack s = queued;
			queued = null;
			show(mc, s);
		}
	}

	/**
	 * /colorviewer test reveal [hex]: with a hex, a Seymour piece of that colour; without, the piece held in hand when it
	 * is a rare one, else a Seymour piece of a random colour.
	 */
	static void test(Minecraft mc, String hex) {
		test(mc, hex, null);
	}

	/** The test reveal, then back to that screen (null: none) once it is over. */
	static void test(Minecraft mc, String hex, net.minecraft.client.gui.screens.Screen back) {
		RevealScreen.back = back;
		ItemStack held = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
		Analysis a = hex != null || held.isEmpty() ? null : Analysis.of(held);
		if (a != null) {
			show(mc, held.copy(), true);
			return;
		}
		String[][] pieces = {{"VELVET_TOP_HAT", "Velvet Top Hat"}, {"CASHMERE_JACKET", "Cashmere Jacket"}, {"SATIN_TROUSERS", "Satin Trousers"}, {"OXFORD_SHOES", "Oxford Shoes"}};
		net.minecraft.world.item.Item[] items = {net.minecraft.world.item.Items.LEATHER_HELMET, net.minecraft.world.item.Items.LEATHER_CHESTPLATE,
			net.minecraft.world.item.Items.LEATHER_LEGGINGS, net.minecraft.world.item.Items.LEATHER_BOOTS};
		java.util.Random r = new java.util.Random();
		int i = r.nextInt(4);
		ItemStack s = new ItemStack(items[i]);
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
		tag.putString("id", pieces[i][0]);
		tag.putString("uuid", java.util.UUID.randomUUID().toString());
		s.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
		s.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(hex != null ? Integer.parseInt(hex, 16) : r.nextInt(0x1000000)));
		s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(pieces[i][1]));
		show(mc, s, true);
	}

	static void show(Minecraft mc, ItemStack stack) {
		show(mc, stack, false);
	}

	/** @param animate the chest reveal even when the setting turns it off (the test command) */
	private static void show(Minecraft mc, ItemStack stack, boolean animate) {
		Analysis a = Analysis.of(stack);
		if (a == null) return;
		if (!animate) RevealScreen.back = null; // a real purchase: the game, after
		if (animate || ColorViewer.config.animation) mc.gui.setScreen(new RevealScreen(stack, a));
		else {
			ColorViewer.chat(Lines.text(stack.getHoverName().getString(), Lines.WHITE));
			for (Component c : Lines.of(a)) mc.gui.hud.getChat().addClientSystemMessage(c);
		}
	}
}
