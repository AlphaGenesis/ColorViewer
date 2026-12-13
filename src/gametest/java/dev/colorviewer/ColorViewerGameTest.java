package dev.colorviewer;

import dev.colorviewer.core.Catalog.ArmorSet;
import dev.colorviewer.core.Cleanliness;
import dev.colorviewer.core.Kind;
import dev.colorviewer.core.SetBuilder.Pick;
import dev.colorviewer.core.Piece;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;

/** Screenshots of every screen with sample pieces: settings, scan, sets, the info window and the Seymour reveal. */
public class ColorViewerGameTest implements FabricClientGameTest {
	/** The reveal animations take a minute: only with gradlew runClientGameTest -Preveal. */
	static final boolean REVEAL = Boolean.getBoolean("colorviewer.reveal");
	static ItemStack piece(net.minecraft.world.item.Item item, String id, String name, String hex, Map<String, Object> extra) {
		ItemStack s = new ItemStack(item);
		CompoundTag tag = new CompoundTag();
		tag.putString("id", id);
		tag.putString("uuid", java.util.UUID.randomUUID().toString());
		tag.putLong("timestamp", 1_569_000_000_000L);
		extra.forEach((k, v) -> {
			if (v instanceof Integer i) tag.putInt(k, i);
			else if (v instanceof String str) tag.putString(k, str);
			else if (v instanceof CompoundTag c) tag.put(k, c);
		});
		s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		s.set(DataComponents.DYED_COLOR, new DyedItemColor(Integer.parseInt(hex, 16)));
		s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
		return s;
	}

	/** A point of a menu screen, in panel units, in window pixels (the screen starts right of the sidebar). */
	static double[] at(ClientGameTestContext ctx, double px, double py) {
		return ctx.computeOnClient(mc -> {
			double k = mc.getWindow().getGuiScale();
			int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
			int total = PanelScreen.W + PanelScreen.SIDE;
			float s = Math.min(PanelScreen.uiScale(), Math.min((w - 8) / (float) total, (h - 8) / (float) PanelScreen.H));
			return new double[] {(Math.round((w - total * s) / 2f + PanelScreen.SIDE * s) + px * s) * k, (Math.round((h - PanelScreen.H * s) / 2f) + py * s) * k};
		});
	}

	/** What Windows' clipboard holds: the sheet's coloured copy is there as HTML too. */
	interface Clip extends com.sun.jna.Library {
		Clip I = com.sun.jna.Native.load("user32", Clip.class);

		boolean IsClipboardFormatAvailable(int format);

		int RegisterClipboardFormatA(String name);
	}

	/** A left click at a point of a menu screen, in panel units. */
	/** A click on the selection bar's button i (the actions, then Clear), where it was last drawn. */
	static void clickBar(ClientGameTestContext ctx, int i) {
		double[] p = ctx.computeOnClient(mc -> {
			SelectionBar b = ((PanelScreen) mc.gui.screen()).bar;
			return new double[] {b.left + b.bx[i] + b.bw[i] / 2.0, b.top + 13};
		});
		click(ctx, p[0], p[1]);
	}

	static void click(ClientGameTestContext ctx, double px, double py) {
		double[] p = at(ctx, px, py);
		ctx.getInput().setCursorPos(p[0], p[1]);
		ctx.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT); // 0 before 26.3, 1 since
		ctx.waitTicks(5);
	}

	/** The scroll bar drawn around x, held at its thumb and dragged below its end: its list at the last row. */
	static void dragBar(ClientGameTestContext ctx, double x) {
		Ui.Bar b = ctx.computeOnClient(mc -> Ui.BARS.stream().filter(o -> o.over(x, o.y() + 1)).findFirst().orElseThrow(() -> new AssertionError("No scroll bar at " + x + ": " + Ui.BARS)));
		double[] from = at(ctx, x, b.top() + 3), to = at(ctx, x, b.y() + b.h() + 20);
		ctx.getInput().setCursorPos(from[0], from[1]);
		ctx.getInput().holdMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(2);
		ctx.getInput().setCursorPos(to[0], to[1]);
		ctx.waitTicks(2);
		ctx.getInput().releaseMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> {
			Ui.Bar now = Ui.BARS.stream().filter(o -> o.over(x, o.y() + 1)).findFirst().orElseThrow();
			if (now.first() != now.total() - now.shown()) throw new AssertionError("Dragged to its end, the list is at " + now);
		});
	}

	/** A profile of its own with 400 Seymour pieces: the counts (99+), the colours of Smart fade, the scroll bars; then saved sets that broke or moved. */
	static void many(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			Collection.use("Many");
			java.util.Random r = new java.util.Random(7);
			List<Piece> all = new ArrayList<>();
			for (int i = 0; i < 400; i++) all.add(new Piece("m" + i, "X", "Velvet Top Hat", String.format("%06X", r.nextInt(0x1000000)),
				dev.colorviewer.core.Catalog.SLOTS.get(i % 4), Kind.SEYMOUR, "Chest", 0, null));
			all.add(new Piece("young", "YOUNG_DRAGON_BOOTS", "Young Dragon Boots", "", "BOOTS", Kind.BLEACHED, "Backpack", 0, Cleanliness.Badge.CER));
			for (String hex : new String[] {"FACADE", "D3CAD3", "C0FFEE", "12BEEF"}) all.add(new Piece(hex, "X", "Velvet Top Hat", hex, "HELMET", Kind.SEYMOUR, "Chest", 0, null));
			for (String s : new String[] {"STRONG_DRAGON_CHESTPLATE", "STRONG_DRAGON_LEGGINGS", "STRONG_DRAGON_BOOTS", "OLD_DRAGON_CHESTPLATE", "OLD_DRAGON_BOOTS"})
				all.add(new Piece(s, s, s, "000000", s.substring(s.lastIndexOf('_') + 1), Kind.EXOTIC, "Wardrobe", 0, null));
			Collection.merge(all);
			ColorViewer.config.builderMaxDe = 10;
			java.util.Arrays.fill(FadeScreen.colours, null);
			java.util.Arrays.fill(FadeScreen.custom, false);
			FadeScreen.at = 0;
			FadeScreen.family = 4;
			FadeScreen.dir = 0;
		});
		ctx.setScreen(FadeScreen::new);
		ctx.waitTicks(10);
		ctx.takeScreenshot("many-custom");
		click(ctx, 149, 126); // the first hexagon, then the bin
		ctx.runOnClient(mc -> {
			if (FadeScreen.colours[0] == null) throw new AssertionError("The first hexagon picked nothing");
			FadeScreen.at = 1; // the longest name in the header
		});
		ctx.takeScreenshot("many-picked");
		click(ctx, 430, 250);
		ctx.runOnClient(mc -> {
			if (java.util.Arrays.stream(FadeScreen.colours).anyMatch(java.util.Objects::nonNull)) throw new AssertionError("The bin left " + List.of(FadeScreen.colours));
			FadeScreen.smartTab = true;
		});
		ctx.setScreen(FadeScreen::new);
		ctx.waitTicks(10);
		ctx.takeScreenshot("many-smart");
		click(ctx, 285, 99); // the blues
		dragBar(ctx, 374);
		ctx.takeScreenshot("many-smart-blues");
		ctx.setScreen(CollectionScreen::new);
		ctx.waitTicks(10);
		dragBar(ctx, PanelScreen.W - 20);
		ctx.takeScreenshot("many-collection");
		// A Bleached piece has no colour: its saved set opens (in 3D too), and "Saved" (panel 290, 303) takes it off.
		ctx.runOnClient(mc -> {
			FadeScreen.smartTab = false;
			ArmorSet young = ColorViewer.catalog.sets().stream().filter(s -> s.name().startsWith("Young Dragon")).findFirst().orElseThrow();
			ColorViewer.config.saved.put("Many", new ArrayList<>(List.of(new Config.Saved(Db.BLEACHED, young.category(), young.name(), Map.of("BOOTS", "DDE4F0"), Map.of("BOOTS", "young"), 0, young.name()))));
			SetsScreen.db = Db.BLEACHED;
			SetsScreen.tab = young.category();
			SetsScreen.selected = young;
			SetsScreen.view3d = true;
		});
		ctx.setScreen(SetsScreen::new);
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> SetsScreen.view3d = false);
		ctx.waitTicks(2);
		ctx.takeScreenshot("bleached-saved");
		click(ctx, 290, 303);
		ctx.runOnClient(mc -> {
			if (!SavedSets.all().isEmpty()) throw new AssertionError("The Bleached set is still saved: " + SavedSets.all());
			// Exotic: Strong Dragon saved with its three pieces, Old Dragon with two free ones.
			if (SetsScreen.bestMatch(Db.EXOTIC) < 1) throw new AssertionError("No exotic set built");
			SetsScreen.db = Db.EXOTIC;
			SetsScreen.selected = null;
		});
		ctx.setScreen(SetsScreen::new);
		ctx.waitTicks(10);
		// A set clicked stays under the mouse: the same row again is the same set.
		for (int row = 0; row < 3; row++) {
			click(ctx, 80, 76 + row * 13);
			ArmorSet first = ctx.computeOnClient(mc -> SetsScreen.selected);
			click(ctx, 80, 76 + row * 13);
			ctx.runOnClient(mc -> {
				if (first == null || !first.equals(SetsScreen.selected)) throw new AssertionError("The list moved: " + first + " then " + SetsScreen.selected);
			});
		}
		ctx.takeScreenshot("sets-order");
		// A piece deleted then scanned again does not fill its set by itself.
		ctx.runOnClient(mc -> {
			Piece boots = Collection.get("STRONG_DRAGON_BOOTS");
			Collection.remove(boots.uuid());
			Collection.merge(List.of(boots));
			if (SavedSets.all().stream().anyMatch(s -> s.pieces().containsValue(boots.uuid()))) throw new AssertionError("The set took its piece back: " + SavedSets.all());
		});
		// Words: one added with the keyboard finds its piece, fake words off hides it, "×" takes the word off.
		ctx.setScreen(WordsScreen::new);
		ctx.waitTicks(5);
		click(ctx, 60, 49);
		ctx.getInput().typeChars("coffee");
		ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER);
		ctx.waitTicks(2);
		ctx.takeScreenshot("words");
		ctx.runOnClient(mc -> {
			if (!ColorViewer.config.words.contains("COFFEE") || !"Fake COFFEE".equals(dev.colorviewer.core.HexPattern.of("C0FFEE"))) throw new AssertionError("Words: " + ColorViewer.config.words);
		});
		click(ctx, 500, 49);
		ctx.takeScreenshot("words-no-fake");
		ctx.runOnClient(mc -> {
			if (!"FEE".equals(dev.colorviewer.core.HexPattern.of("C0FFEE"))) throw new AssertionError("Fake words still count");
		});
		click(ctx, 500, 49);
		click(ctx, 539, 94);
		ctx.runOnClient(mc -> {
			if (!ColorViewer.config.words.isEmpty() || !ColorViewer.config.fakeWords) throw new AssertionError("Words left: " + ColorViewer.config.words);
			Collection.use("Apple");
			ColorViewer.config.builderMaxDe = 5;
		});
		ctx.setScreen(() -> null);
	}

	/** An export pasted by someone else in Custom fade gives these pieces: the same slots, hexes and kinds. */
	static void readsBack(String export, List<Piece> pieces) {
		java.util.function.Function<List<Piece>, List<String>> said = l -> l.stream().filter(p -> p.hex().length() == 6).map(p -> p.slot() + " " + p.hex() + " " + p.kind()).sorted().toList();
		List<String> read = said.apply(dev.colorviewer.core.ListMatch.pieces(export)), want = said.apply(pieces);
		if (want.isEmpty() || !read.equals(want)) throw new AssertionError("Read back " + read + ", exported " + want + " from:\n" + export);
	}

	/** Custom fade with someone's list pasted: their pieces alone, then both lists, then a fade saved with one of theirs, left to buy. */
	static void theirList(ClientGameTestContext ctx) {
		String export = ctx.computeOnClient(mc -> {
			// Four reds that make a fade; grey boots that end your grey ramp, and a chestplate closer to its colour (727272) than yours; an exotic helmet.
			List<dev.colorviewer.core.SetExport.Listed> list = new ArrayList<>();
			String[] slots = {"Helmet", "Chestplate", "Leggings", "Boots"};
			List<dev.colorviewer.core.FadePlan.Slot> reds = dev.colorviewer.core.FadePlan.gradient("5A0A0A", "F08080", 5, List.of());
			for (int j = 0; j < 4; j++) list.add(new dev.colorviewer.core.SetExport.Listed(slots[j], reds.get(j).want(), "Closest : Strong Dragon Helmet | ΔE 0.80 | ABS 2"));
			list.add(new dev.colorviewer.core.SetExport.Listed("Boots", "838383", "Closest : Iron | ΔE 1.20 | ABS 4"));
			list.add(new dev.colorviewer.core.SetExport.Listed("Chestplate", "737373", "Closest : Iron | ΔE 3.20 | ABS 14"));
			list.add(new dev.colorviewer.core.SetExport.Listed("Helmet", "3A86FF", "Kind : Exotic | CLEAN"));
			mc.keyboardHandler.setClipboard("nothing to read here");
			java.util.Arrays.fill(FadeScreen.colours, null);
			java.util.Arrays.fill(FadeScreen.custom, false);
			FadeScreen.at = 3;
			FadeScreen.family = 0;
			return dev.colorviewer.core.SetExport.listing(list);
		});
		ctx.setScreen(FadeScreen::new);
		ctx.waitTicks(5);
		// Import list ▾ (panel 502, 45) › Paste their list (480, 79): nothing in the clipboard is a piece, then their export.
		click(ctx, 502, 45);
		ctx.takeScreenshot("import-menu");
		click(ctx, 480, 79);
		ctx.takeScreenshot("import-nothing");
		ctx.runOnClient(mc -> {
			if (!FadeScreen.theirs.isEmpty() || FadeScreen.whose != 0) throw new AssertionError("Read pieces in nothing: " + FadeScreen.theirs);
			mc.keyboardHandler.setClipboard(export);
		});
		click(ctx, 502, 45);
		click(ctx, 480, 79);
		ctx.takeScreenshot("import-theirs");
		ctx.runOnClient(mc -> {
			if (FadeScreen.theirs.size() != 7 || FadeScreen.whose != 1) throw new AssertionError("Their list: " + FadeScreen.whose + " " + FadeScreen.theirs);
			FadeScreen.smartTab = true;
			FadeScreen.dir = 0;
		});
		ctx.setScreen(FadeScreen::new);
		ctx.waitTicks(5);
		ctx.takeScreenshot("import-theirs-smart");
		// Both lists (480, 143): your grey helmet and leggings, their chestplate and boots.
		click(ctx, 502, 45);
		ctx.takeScreenshot("import-menu-lists");
		click(ctx, 480, 143);
		click(ctx, 300, 300); // closes it
		ctx.takeScreenshot("import-both-smart");
		// Three fades listed, two of them with your same greys. The first row (250, 118) saved three times over, with a double click:
		// none takes a piece of another, so two are saved.
		int saved = ctx.computeOnClient(mc -> SavedSets.all().size());
		for (int i = 1; i < 4; i++) {
			click(ctx, 250, 118);
			click(ctx, 406, 250);
			click(ctx, 406, 250);
			ctx.takeScreenshot("import-smart-saved-" + i);
		}
		ctx.runOnClient(mc -> {
			List<Config.Saved> fades = List.copyOf(SavedSets.all().subList(saved, SavedSets.all().size()));
			List<String> taken = fades.stream().flatMap(s -> s.wanted().entrySet().stream().map(w -> w.getKey() + " " + s.pieces().getOrDefault(w.getKey(), w.getValue()))).toList();
			if (fades.size() != 2 || taken.size() != 8 || new java.util.HashSet<>(taken).size() != 8) throw new AssertionError("Fades saved in a row: " + fades);
			if (!"Saved".equals(PanelScreen.toast)) throw new AssertionError("A fade saved with your own pieces says: " + PanelScreen.toast);
			fades.forEach(s -> {
				SavedSets.remove(s);
				ColorViewer.config.custom.removeIf(c -> c.name().equals(s.name()));
			});
			if (FadeScreen.whose != 2) throw new AssertionError("Both lists not picked: " + FadeScreen.whose);
			FadeScreen.smartTab = false;
			FadeScreen.family = dev.colorviewer.core.FadePlan.GREYS;
			FadeScreen.colours[0] = "6A6A6A";
			FadeScreen.colours[3] = "838383";
		});
		ctx.setScreen(FadeScreen::new);
		ctx.waitTicks(5);
		ctx.takeScreenshot("import-both");
		click(ctx, 60, 147); // the chestplate, the longest name next to the tabs
		ctx.takeScreenshot("import-both-chest");
		click(ctx, 60, 225); // back to the boots
		click(ctx, 406, 250); // save: the icon under the preview
		ctx.takeScreenshot("import-saved");
		ctx.runOnClient(mc -> {
			// Saved with your two pieces; their two on the Wanted list, each in its very hex, and not offered to another fade.
			Config.Saved s = SavedSets.all().getLast();
			if (!s.pieces().equals(Map.of("HELMET", "u3", "LEGGINGS", "u5"))) throw new AssertionError("Saved: " + s);
			List<String> wanted = BountyScreen.rows(null).stream().filter(r -> r.set().equals(s.name())).map(r -> r.slot() + " " + r.hex()).toList();
			if (!wanted.equals(List.of("CHESTPLATE 737373", "BOOTS 838383"))) throw new AssertionError("Their pieces on the Wanted list: " + wanted);
			List<String> left = FadeScreen.offered().map(Piece::hex).toList();
			if (left.size() != 4 || left.contains("737373") || left.contains("838383")) throw new AssertionError("Offered: " + left);
		});
		// Your other boots picked (149, 126), then saved: your helmet and leggings are the first fade's, so this one has only what is left.
		click(ctx, 149, 126);
		ctx.takeScreenshot("import-after-save");
		click(ctx, 406, 250);
		ctx.runOnClient(mc -> {
			Map<String, String> pieces = SavedSets.all().getLast().pieces();
			if (SavedSets.all().size() != saved + 2 || !pieces.equals(Map.of("CHESTPLATE", "u4", "BOOTS", "u6"))) throw new AssertionError("Saved after another: " + SavedSets.all());
		});
		ctx.setScreen(BountyScreen::new);
		ctx.waitTicks(5);
		ctx.takeScreenshot("import-wanted");
		// As it was, for what follows.
		ctx.runOnClient(mc -> {
			for (int i = 0; i < 2; i++) {
				String name = SavedSets.all().getLast().name();
				SavedSets.remove(SavedSets.all().getLast());
				ColorViewer.config.custom.removeIf(c -> c.name().equals(name));
			}
			FadeScreen.theirs = List.of();
			FadeScreen.whose = 0;
			java.util.Arrays.fill(FadeScreen.colours, null);
		});
	}

	/** Changes the settings as the Settings screen does. */
	static void set(ClientGameTestContext ctx, java.util.function.Consumer<Config> change) {
		ctx.runOnClient(mc -> {
			change.accept(ColorViewer.config);
			SettingsScreen.save();
		});
	}

	/** A screen without slots showing this stack and its tooltip, as a profile viewer. */
	static void viewer(ClientGameTestContext ctx, ItemStack stack, String shot) {
		ctx.setScreen(() -> new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.literal("viewer")) {
			@Override
			public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float dt) {
				super.extractRenderState(g, mx, my, dt);
				g.item(stack, width / 2, height / 2);
				g.setTooltipForNextFrame(font, stack, width / 2, height / 2);
			}
		});
		ctx.waitTicks(10);
		ctx.takeScreenshot(shot);
	}

	@Override
	public void runTest(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			if (new Config().cie76 || dev.colorviewer.core.ColorMath.ciede2000 == ColorViewer.config.cie76) throw new AssertionError("CIEDE2000 is not the default");
		});
		set(ctx, c -> c.cie76 = true); // the numbers below are CIE76's
		// Windowed 1280×720: fits a screen even with Windows scaling above 100 % (a 1920×1080 window spills off it).
		ctx.getInput().resizeWindow(1280, 720);
		ctx.waitTicks(10);
		ctx.waitFor(mc -> ColorViewer.catalog.loaded(), 1200);
		ctx.runOnClient(mc -> {
			List<Piece> pool = new ArrayList<>();
			String[][] p = {{"HELMET", "Velvet Top Hat", "FFFD02"}, {"CHESTPLATE", "Cashmere Jacket", "FAF708"}, {"LEGGINGS", "Satin Trousers", "FFFF00"},
				{"HELMET", "Velvet Top Hat", "6A6A6A"}, {"CHESTPLATE", "Cashmere Jacket", "707070"}, {"LEGGINGS", "Satin Trousers", "777777"}, {"BOOTS", "Oxford Shoes", "7D7D7D"}};
			for (int i = 0; i < p.length; i++) pool.add(new Piece("u" + i, "X", p[i][1], p[i][2], p[i][0], Kind.SEYMOUR, "Ender Chest (1/9)", 0, null));
			// The newest piece, its name too long for the list: hovering it shows it whole.
			pool.add(new Piece("long", "X", "Generals Armor Of The Resistance Chestplate", "123456", "CHESTPLATE", Kind.EXOTIC, "Backpack 12", 1, null));
			// Exotic Strong Dragon pieces near black: the cleanest within reach wins (the CER boots over the closer-to-modified ones).
			Cleanliness.Badge[] clean = {Cleanliness.Badge.HYPERCLEAN, Cleanliness.Badge.CLEAN, Cleanliness.Badge.NONE, Cleanliness.Badge.CER};
			String[][] x = {{"CHESTPLATE", "STRONG_DRAGON_CHESTPLATE", "Strong Dragon Chestplate", "000000"}, {"LEGGINGS", "STRONG_DRAGON_LEGGINGS", "Strong Dragon Leggings", "030303"},
				{"BOOTS", "STRONG_DRAGON_BOOTS", "Strong Dragon Boots", "000000"}, {"BOOTS", "STRONG_DRAGON_BOOTS", "Strong Dragon Boots", "080808"}};
			for (int i = 0; i < x.length; i++) pool.add(new Piece("x" + i, x[i][1], x[i][2], x[i][3], x[i][0], Kind.EXOTIC, "Wardrobe", 0, clean[i]));
			// A crystal chestplate: the Crystal kind is offered, with its sixteen colours.
			pool.add(new Piece("cr", "SPEEDSTER_CHESTPLATE", "Speedster Chestplate", "46085E", "CHESTPLATE", Kind.CRYSTAL, "Wardrobe", 0, Cleanliness.Badge.CLEAN));
			Collection.use("Apple"); // the first profile chosen takes the collection from before profiles
			Collection.merge(pool);
			// Saved: Celeste (none of its pieces: all missing), Pure Yellow (its three pieces, the boots missing).
			ColorViewer.config.saved.clear();
			ColorViewer.config.custom.clear();
			ColorViewer.config.custom.add(new Config.Custom(Db.SEYMOUR, "Sunset", Map.of("HELMET", "FFD700", "CHESTPLATE", "FF8C00", "LEGGINGS", "FF4500", "BOOTS", "8B0000")));
			for (String n : new String[] {"Celeste", "Pure Yellow"}) {
				ArmorSet set = ColorViewer.catalog.sets().stream().filter(s -> s.name().equals(n)).findFirst().orElseThrow();
				List<Pick> picks = SetsScreen.match(Db.SEYMOUR, set, SetsScreen.pool(Db.SEYMOUR, null));
				SavedSets.toggle(Db.SEYMOUR, set.category(), set, picks, k -> n.equals("Pure Yellow") && k.piece() != null && k.dE() <= 5);
			}
		});
		for (int scale : new int[] {2, 3}) {
			ctx.runOnClient(mc -> {
				mc.options.guiScale().set(scale);
				mc.resizeGui();
			});
			ctx.setScreen(HomeScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("home-gui" + scale);
			ctx.setScreen(() -> SetsScreen.categories(Db.SEYMOUR));
			ctx.waitTicks(10);
			ctx.takeScreenshot("categories-gui" + scale);
			ctx.setScreen(SettingsScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("settings-gui" + scale);
			ctx.setScreen(ScanScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("scan-gui" + scale);
			ctx.runOnClient(mc -> {
				SetsScreen.db = Db.SEYMOUR;
				SetsScreen.tab = "Pure";
				SetsScreen.selected = ColorViewer.catalog.sets().stream().filter(s -> s.name().equals("Pure Yellow")).findFirst().orElse(null);
			});
			ctx.setScreen(SetsScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("sets-gui" + scale);
			ctx.runOnClient(mc -> {
				// Exotic: Strong Dragon in black, the cleanest pieces first.
				SetsScreen.db = Db.EXOTIC;
				SetsScreen.tab = "Combat";
				SetsScreen.selected = ColorViewer.catalog.sets().stream().filter(s -> s.name().startsWith("Strong Dragon")).findFirst().orElse(null);
			});
			ctx.setScreen(SetsScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("exotic-gui" + scale);
			ctx.runOnClient(mc -> {
				SetsScreen.db = Db.SEYMOUR;
				SetsScreen.tab = SetsScreen.CUSTOM;
				SetsScreen.creating = true;
			});
			ctx.setScreen(SetsScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("custom-new-gui" + scale);
			ctx.runOnClient(mc -> {
				SetsScreen.creating = false;
				SetsScreen.selected = SetsScreen.setsOf(Db.SEYMOUR, SetsScreen.CUSTOM).getFirst();
			});
			ctx.setScreen(SetsScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("custom-set-gui" + scale);
			ctx.setScreen(SavedScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("saved-gui" + scale);
			ctx.runOnClient(mc -> {
				// Yellow helmet (owned) to a boots colour on the wheel.
				FadeScreen.smartTab = false;
				FadeScreen.at = 3;
				FadeScreen.custom[3] = true;
				FadeScreen.colours[0] = "FFFD02";
				FadeScreen.colours[3] = "AD1F1F";
			});
			ctx.setScreen(FadeScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("fade-gui" + scale);
			ctx.runOnClient(mc -> {
				SetsScreen.db = Db.SEYMOUR;
				SetsScreen.tab = "Combat";
				SetsScreen.selected = ColorViewer.catalog.sets().stream().filter(s -> s.name().startsWith("Strong Dragon")).findFirst().orElse(null);
				if (!Bounty.has(Db.SEYMOUR, SetsScreen.selected.name(), "CHESTPLATE", SetsScreen.selected.slotHex().get("CHESTPLATE")))
					Bounty.toggle(Db.SEYMOUR, SetsScreen.selected.name(), "CHESTPLATE", "Cashmere Jacket", SetsScreen.selected.slotHex().get("CHESTPLATE"), dev.colorviewer.core.Grade.Tier.T1);
			});
			ctx.setScreen(SetsScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("sets-3p-gui" + scale);
			ctx.setScreen(BountyScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("bounty-gui" + scale);
			ctx.runOnClient(mc -> CollectionScreen.sort = scale == 3 ? 1 : 0); // at gui 3, by rarity
			ctx.setScreen(CollectionScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("collection-gui" + scale);
		}
		ctx.runOnClient(mc -> CollectionScreen.sort = 0);
		ctx.setScreen(CollectionScreen::new);
		ctx.waitTicks(5);
		// Over the first row's name (panel units 60, 90): its tooltip if it is cut.
		double[] name = at(ctx, 60, 90);
		ctx.getInput().setCursorPos(name[0], name[1]);
		ctx.waitTicks(5);
		ctx.takeScreenshot("collection-cut-name");
		// The profile at the sidebar's bottom (panel -68, 308) lists your profiles above it.
		ctx.runOnClient(mc -> ColorViewer.config.profiles.add("Lemon"));
		click(ctx, -68, 308);
		ctx.takeScreenshot("profile-menu");
		click(ctx, 300, 200); // closes it
		// Wanted: your entries, then your sets' empty slots. T0 of the first row toggled, then its hex typed in place.
		ctx.setScreen(BountyScreen::new);
		ctx.waitTicks(5);
		click(ctx, 234, 94);
		click(ctx, 180, 94);
		ctx.takeScreenshot("wanted-edit");
		// T1 on a set's empty slot (third row: Celeste's helmet) makes it an entry; Export ▾ (panel 500, 49) › Save as text
		// (450, 105) twice: one file; then the first row ticked and copied as a sheet from the selection bar.
		ctx.setScreen(BountyScreen::new);
		ctx.waitTicks(5);
		click(ctx, 249, 126);
		ctx.runOnClient(mc -> {
			if (Bounty.all().stream().noneMatch(e -> e.set().equals("Celeste") && e.wants(dev.colorviewer.core.Grade.Tier.T1)))
				throw new AssertionError("No Celeste entry: " + Bounty.all());
		});
		click(ctx, 500, 49);
		ctx.takeScreenshot("wanted-export-menu");
		click(ctx, 450, 105);
		click(ctx, 500, 49);
		click(ctx, 450, 105);
		click(ctx, 100, 94);
		clickBar(ctx, 0);
		ctx.takeScreenshot("wanted-exported");
		ctx.runOnClient(mc -> {
			String[] rows = mc.keyboardHandler.getClipboard().split("\n");
			String line = "(Helmet|Chestplate|Leggings|Boots)\t#[0-9A-F]{6} - ([0-9A-F]x){3}"; // "Boots	#EABAFA - ExBxFx"
			if (rows.length != 2 || !rows[0].equals("Piece\tHex") || !rows[1].matches(line)) throw new AssertionError("Wanted sheet: " + String.join(" / ", rows));
			// The text: the same lines, every row in the list's order, without the header.
			try {
				String text = java.nio.file.Files.readString(Exports.DIR.resolve("wanted-apple.txt"));
				List<String> want = BountyScreen.rows(null).stream().map(r -> r.slot() + " " + r.hex()).toList();
				if (!text.lines().allMatch(l -> l.matches(line)) || !dev.colorviewer.core.ListMatch.parse(text).stream().map(w -> w.slot() + " " + w.hex()).toList().equals(want))
					throw new AssertionError("Wanted text, for " + want + ":\n" + text);
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
			BountyScreen.selected.clear();
		});
		// The first row ticked again and taken off with the selection bar's Remove (its third button).
		int[] entries = new int[1];
		ctx.runOnClient(mc -> entries[0] = Bounty.all().size());
		click(ctx, 100, 94);
		ctx.takeScreenshot("wanted-selected");
		clickBar(ctx, 2);
		ctx.runOnClient(mc -> {
			if (Bounty.all().size() != entries[0] - 1 || !BountyScreen.selected.isEmpty()) throw new AssertionError("Remove: " + Bounty.all());
		});
		// Collection: its menus (Tags, Sort); two rows ticked, copied to sell as a sheet from the selection bar (the header, then
		// a row each); then all of it as text from Export ▾, the sets' missing pieces after.
		ctx.runOnClient(mc -> CollectionScreen.selected.clear());
		ctx.setScreen(CollectionScreen::new);
		ctx.waitTicks(5);
		click(ctx, 280, 49);
		ctx.takeScreenshot("collection-tags");
		click(ctx, 380, 49);
		ctx.takeScreenshot("collection-sort");
		click(ctx, 300, 200); // closes it
		click(ctx, 100, 94);
		click(ctx, 100, 110);
		ctx.takeScreenshot("collection-selected");
		clickBar(ctx, 0);
		ctx.runOnClient(mc -> {
			String[] rows = mc.keyboardHandler.getClipboard().split("\n");
			if (rows.length != 3 || !rows[0].equals("Name\tBid\tPiece\tHex\tClosest\tΔE\tABS\tTags") || !rows[1].startsWith("\t\t") || rows[1].split("\t", -1).length != 8)
				throw new AssertionError("Sheet: " + mc.keyboardHandler.getClipboard());
			if (System.getProperty("os.name", "").startsWith("Windows") && !Clip.I.IsClipboardFormatAvailable(Clip.I.RegisterClipboardFormatA("HTML Format")))
				throw new AssertionError("Sheet: no coloured copy (HTML) on the clipboard");
			// Its numbers are written the computer's way ("3,01" in French): the game must not have changed that.
			if (!java.util.Locale.getDefault(java.util.Locale.Category.FORMAT).getLanguage().equals(System.getProperty("user.language.format", System.getProperty("user.language"))))
				throw new AssertionError("Sheet: numbers in " + java.util.Locale.getDefault(java.util.Locale.Category.FORMAT) + ", not the computer's");
			readsBack(mc.keyboardHandler.getClipboard(), Collection.all().stream().filter(p -> CollectionScreen.selected.contains(p.uuid())).toList());
			CollectionScreen.selected.clear();
		});
		click(ctx, 500, 49);
		click(ctx, 450, 105);
		ctx.runOnClient(mc -> {
			try (var files = java.nio.file.Files.list(Exports.DIR)) {
				List<String> names = files.map(f -> f.getFileName().toString()).toList();
				if (!names.contains("wanted-apple.txt") || names.stream().filter(n -> n.startsWith("wanted")).count() != 1)
					throw new AssertionError("Exports: " + names);
				String text = java.nio.file.Files.readString(Exports.DIR.resolve("collection-apple.txt"));
				if (!text.startsWith("1. ") || !text.contains("Closest : ") || !text.contains("MISSING FOR YOUR SETS")) throw new AssertionError(text);
				readsBack(text, SetsScreen.dbs().stream().flatMap(d -> SetsScreen.pool(d, null).stream()).toList()); // those of no saved set: the list hides the others
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
			mc.keyboardHandler.setClipboard("Helmet | #FFFD02 | FxFx0x\nLF boots 7x7x7x");
		});
		// Compare: the list in the clipboard pasted (panel 500, 49), each line with your closest piece.
		ctx.setScreen(CompareScreen::new);
		ctx.waitTicks(5);
		click(ctx, 500, 49);
		// By ΔE: the exact hit, then the pattern's (no ΔE; FxFx0x, FFFD02's own, is no line); both picked, then the Sort menu opened.
		click(ctx, 250, 95);
		click(ctx, 250, 113);
		ctx.takeScreenshot("compare");
		click(ctx, 220, 49);
		ctx.takeScreenshot("compare-sort");
		ctx.runOnClient(mc -> {
			if (CompareScreen.wants.size() != 2) throw new AssertionError("Compare: " + CompareScreen.wants);
			java.util.Set<String> picked = new java.util.HashSet<>();
			((CompareScreen) mc.gui.screen()).picked.forEach(p -> picked.add(p.hex()));
			if (!picked.equals(java.util.Set.of("FFFD02", "7D7D7D"))) throw new AssertionError("Compare picked: " + picked);
			Bounty.Entry e = Bounty.all().getFirst();
			mc.keyboardHandler.setClipboard(e.slot() + " | #" + e.hex() + "\nHelmet 123456");
			SettingsScreen.lookup = "FFFD02";
		});
		// Compare to Bounty (tab at 120, 49): what someone sells, one of the two lines in your Bounty.
		ctx.setScreen(CompareScreen::new);
		ctx.waitTicks(5);
		click(ctx, 120, 49);
		click(ctx, 500, 49);
		ctx.takeScreenshot("compare-bounty");
		ctx.runOnClient(mc -> {
			String status = ((CompareScreen) mc.gui.screen()).status();
			if (!"1 of 2 you need".equals(status)) throw new AssertionError("Compare to Bounty: " + status);
			CompareScreen.vsBounty = false;
		});
		ctx.setScreen(SettingsScreen::new);
		ctx.waitTicks(5);
		ctx.takeScreenshot("settings-lookup");
		click(ctx, 500, 49); // the formula's menu: CIEDE2000, then both shown
		ctx.takeScreenshot("settings-formula");
		click(ctx, 400, 87);
		click(ctx, 400, 122);
		click(ctx, 440, 310);
		ctx.takeScreenshot("settings-ciede2000");
		ctx.runOnClient(mc -> {
			if (ColorViewer.config.cie76 || !dev.colorviewer.core.ColorMath.ciede2000 || !ColorViewer.config.bothDe) throw new AssertionError("CIEDE2000 and both picked, not used");
			ColorViewer.config.bothDe = false;
		});
		click(ctx, -100, 274); // the sidebar's: CIE76 again
		ctx.runOnClient(mc -> {
			if (!ColorViewer.config.cie76 || dev.colorviewer.core.ColorMath.ciede2000) throw new AssertionError("CIE76 picked in the sidebar, not used");
		});
		click(ctx, 85, 49); // Gamble: the first style is the one already on; then the bin right of the lookup
		click(ctx, 395, 203);
		ctx.takeScreenshot("settings-cleared");
		ctx.runOnClient(mc -> {
			if (!SettingsScreen.lookup.isEmpty()) throw new AssertionError("The lookup still has " + SettingsScreen.lookup);
		});

		try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
			ctx.waitTicks(20);
			// /cv is /colorviewer, alone and with what comes after it.
			Map.of("cv", HomeScreen.class, "cv config", SettingsScreen.class, "colorviewer", HomeScreen.class).forEach((command, screen) -> {
				ctx.setScreen(() -> null);
				ctx.runOnClient(mc -> mc.player.connection.sendCommand(command));
				ctx.waitTicks(5);
				ctx.runOnClient(mc -> {
					if (!screen.isInstance(mc.gui.screen())) throw new AssertionError("/" + command + " opened " + mc.gui.screen());
				});
			});
			ItemStack perfect = piece(Items.LEATHER_HELMET, "VELVET_TOP_HAT", "Velvet Top Hat", "000000", Map.of());
			ItemStack seymour = piece(Items.LEATHER_CHESTPLATE, "CASHMERE_JACKET", "Cashmere Jacket", "1C1C1C", Map.of());
			CompoundTag ench = new CompoundTag();
			ench.putInt("protection", 5);
			ItemStack exotic = piece(Items.LEATHER_LEGGINGS, "SPEEDSTER_LEGGINGS", "Speedster Leggings", "3A86FF",
				Map.of("modifier", "fierce", "enchantments", ench, "hot_potato_count", 10));
			ItemStack fade = piece(Items.LEATHER_BOOTS, "OXFORD_SHOES", "Oxford Shoes", "058F96", Map.of());
			ItemStack bleached = piece(Items.LEATHER_CHESTPLATE, "SPEEDSTER_CHESTPLATE", "Speedster Chestplate", "A06540",
				Map.of("modifier", "light", "rarity_upgrades", 1));
			if (REVEAL) {
				ctx.setScreen(() -> new RevealScreen(perfect, Analysis.of(perfect)));
				ctx.waitTicks(22);
				ctx.takeScreenshot("reveal-shaking"); // its lid cracked open on another colour
				ctx.waitTicks(74);
				ctx.takeScreenshot("reveal-opening");
				ctx.waitTicks(80);
				ctx.takeScreenshot("reveal-perfect");
				ctx.setScreen(() -> new RevealScreen(seymour, Analysis.of(seymour)));
				ctx.waitTicks(105);
				ctx.takeScreenshot("reveal-t0");
				ctx.setScreen(() -> new RevealScreen(fade, Analysis.of(fade)));
				ctx.waitTicks(105);
				ctx.takeScreenshot("reveal-fade");
				ctx.setScreen(() -> new RevealScreen(bleached, Analysis.of(bleached)));
				ctx.waitTicks(105);
				ctx.takeScreenshot("reveal-bleached");
			}
			// A screen without slots, as a profile viewer: the card of the piece whose tooltip shows; above the "Hex:" line another
			// mod shows (here its lore), a line of its kind.
			ItemStack viewed = bleached.copy();
			viewed.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(List.of(net.minecraft.network.chat.Component.literal("Hex: #A06540"))));
			viewer(ctx, viewed, "viewer-card");
			// A Seymour card: by each formula, with both, with the others close (Shift); then a word's.
			ItemStack yellow = piece(Items.LEATHER_HELMET, "VELVET_TOP_HAT", "Velvet Top Hat", "FFFD02", Map.of());
			viewer(ctx, yellow, "card-cie76");
			set(ctx, c -> c.cie76 = false);
			viewer(ctx, yellow, "card-ciede2000");
			set(ctx, c -> c.bothDe = true);
			viewer(ctx, yellow, "card-both");
			ctx.getInput().holdShift();
			viewer(ctx, yellow, "card-shift");
			ctx.getInput().releaseShift();
			set(ctx, c -> {
				c.cie76 = true;
				c.bothDe = false;
			});
			viewer(ctx, piece(Items.LEATHER_HELMET, "VELVET_TOP_HAT", "Velvet Top Hat", "D3CAD3", Map.of()), "card-word");
			// The hex line another mod shows ends in the piece's kind.
			ctx.runOnClient(mc -> {
				List<net.minecraft.network.chat.Component> lines = Lines.kind(Analysis.of(bleached), List.of(net.minecraft.network.chat.Component.literal("Speedster Chestplate"),
					net.minecraft.network.chat.Component.literal("Hex: #A06540")), false);
				if (!lines.get(1).getString().equals("BLEACHED") || !lines.get(2).getString().equals("Hex: #A06540")) throw new AssertionError("Lines: " + lines);
				if (Lines.kind(Analysis.of(bleached), lines, true) != lines) throw new AssertionError("The kind's line went in twice");
				// An exotic: its colour too.
				String ex = Lines.kind(Analysis.of(exotic), List.of(net.minecraft.network.chat.Component.literal("Speedster Leggings"),
					net.minecraft.network.chat.Component.literal("Hex: #3A86FF")), false).get(1).getString();
				if (!ex.startsWith("EXOTIC - ")) throw new AssertionError("Exotic line: " + ex);
			});
			ItemStack black = piece(Items.LEATHER_BOOTS, "SPEEDSTER_BOOTS", "Speedster Boots", "000000", Map.of());
			viewer(ctx, black, "card-exotic");
			if (REVEAL) {
				ctx.setScreen(() -> new RevealScreen(black, Analysis.of(black)));
				ctx.waitTicks(105);
				ctx.takeScreenshot("reveal-exotic-named");
			}
			// The other styles: half-way, then stopped on the piece's own colour (under the pointer, the marker), its card over them.
			for (RevealScreen.Style st : REVEAL ? new RevealScreen.Style[] {RevealScreen.Style.ROULETTE, RevealScreen.Style.CASE, RevealScreen.Style.COLOUR} : new RevealScreen.Style[0]) {
				String shot = "reveal-" + st.name().toLowerCase(java.util.Locale.ROOT);
				ctx.runOnClient(mc -> ColorViewer.config.gamble = st);
				ctx.setScreen(() -> new RevealScreen(seymour, Analysis.of(seymour)));
				ctx.waitTicks(40);
				ctx.takeScreenshot(shot);
				ctx.runOnClient(mc -> {
					long tiers = java.util.Arrays.stream(((RevealScreen) mc.gui.screen()).grades).filter(java.util.Objects::nonNull).map(g -> g.tier()).distinct().count();
					if (tiers < 2) throw new AssertionError(st + ": the colours going by are all of one tier");
				});
				ctx.waitTicks(90);
				ctx.runOnClient(mc -> {
					RevealScreen r = (RevealScreen) mc.gui.screen();
					if (r.landed() != r.target) throw new AssertionError(st + " stopped on " + r.landed() + ", not " + r.target);
				});
				ctx.waitTicks(20);
				ctx.takeScreenshot(shot + "-end");
			}
			ctx.runOnClient(mc -> ColorViewer.config.gamble = RevealScreen.Style.CHEST);
			// In a world the pieces are drawn: the grey boots as the end, the helmets to start from (6A6A6A: all 4 owned).
			ctx.runOnClient(mc -> {
				FadeScreen.at = 0;
				FadeScreen.custom[0] = false;
				FadeScreen.family = dev.colorviewer.core.FadePlan.GREYS;
				FadeScreen.colours[0] = null;
				FadeScreen.colours[3] = "7D7D7D";
				FadeScreen.dir = 1; // the grey ramp gets lighter from the helmet down
			});
			ctx.setScreen(FadeScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("fade-buildable"); // not chosen: its number in green, outlined (6A6A6A: a whole fade)
			ctx.runOnClient(mc -> FadeScreen.colours[0] = "6A6A6A");
			ctx.setScreen(FadeScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("fade-owned");
			ctx.runOnClient(mc -> FadeScreen.smartTab = true);
			ctx.setScreen(FadeScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("fade-smart");
			// Both directions: every fade Custom would check is listed; the buckets all fit the card.
			ctx.runOnClient(mc -> FadeScreen.dir = 0);
			ctx.setScreen(FadeScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("fade-range");
			// Copy (panel 445, 250): "/armor hexes: …", helmet to boots.
			click(ctx, 445, 250);
			ctx.runOnClient(mc -> {
				String copied = mc.keyboardHandler.getClipboard();
				if (!copied.matches("/armor hexes: [0-9A-F]{6}( [0-9A-F]{6}){3}")) throw new AssertionError("Copied: " + copied);
			});
			// The 3D view: you in the fade's pieces, turned by dragging; then the tags' dropdown (panel 284, 45) open over it.
			ctx.runOnClient(mc -> FadeScreen.view3d = true);
			ctx.setScreen(FadeScreen::new);
			ctx.waitTicks(20);
			ctx.takeScreenshot("fade-3d");
			click(ctx, 284, 45);
			ctx.takeScreenshot("fade-tags");
			click(ctx, 300, 300); // closes it
			ctx.runOnClient(mc -> FadeScreen.view3d = false);
			ctx.runOnClient(mc -> {
				// Yellow to dark green: the middle colours worked out, missing in red.
				FadeScreen.smartTab = false;
				FadeScreen.at = 3;
				FadeScreen.custom[3] = true;
				FadeScreen.colours[0] = "FFFD02";
				FadeScreen.colours[3] = "1E5A1E";
			});
			ctx.setScreen(FadeScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("fade-custom");
			// The leggings' colour picked: the chestplate between the helmet and them, the boots kept.
			ctx.runOnClient(mc -> FadeScreen.colours[2] = "0000FF");
			ctx.setScreen(FadeScreen::new);
			ctx.waitTicks(10);
			click(ctx, 470, 250); // Copy, right of the bin
			ctx.takeScreenshot("fade-pinned");
			ctx.runOnClient(mc -> {
				String copied = mc.keyboardHandler.getClipboard();
				if (!copied.matches("/armor hexes: FFFD02 [0-9A-F]{6} 0000FF 1E5A1E")) throw new AssertionError("Copied: " + copied);
				FadeScreen.colours[2] = null;
			});
			// Crystal, no helmet: its palette instead of the wheel, the leggings snapped to a crystal colour; "Save set" (panel 520, 309) keeps it in Crystal's Custom sets.
			ctx.runOnClient(mc -> {
				FadeScreen.type = Db.CRYSTAL;
				FadeScreen.slotsOn[0] = false;
				FadeScreen.at = 3;
				FadeScreen.custom[3] = true;
				FadeScreen.colours[1] = "46085E";
				FadeScreen.colours[3] = "FCF3FF";
			});
			ctx.setScreen(FadeScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("fade-crystal");
			click(ctx, 390, 45); // the kind's button: its list
			ctx.takeScreenshot("fade-type-menu");
			click(ctx, 300, 200); // closes it
			click(ctx, 406, 250); // save: the icon under the preview
			ctx.takeScreenshot("fade-saved");
			ctx.runOnClient(mc -> {
				if (ColorViewer.config.custom.stream().noneMatch(c -> c.db() == Db.CRYSTAL && c.name().equals("Fade 460 → FCF") && !c.slotHex().containsKey("HELMET")))
					throw new AssertionError("The crystal fade was not saved in Crystal's custom sets: " + ColorViewer.config.custom);
				FadeScreen.type = Db.SEYMOUR;
				FadeScreen.slotsOn[0] = true;
			});
			theirList(ctx);
			// In a world the icons are drawn: the home tiles and the set builder's pieces.
			ctx.setScreen(HomeScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("home-world");
			ctx.runOnClient(mc -> {
				SetsScreen.db = Db.SEYMOUR;
				SetsScreen.tab = "Pure";
				SetsScreen.selected = ColorViewer.catalog.sets().stream().filter(s -> s.name().equals("Pure Yellow")).findFirst().orElse(null);
			});
			ctx.setScreen(SetsScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("sets-world");
			// The 3D view of the set (the button at its top right): you, in its pieces.
			ctx.runOnClient(mc -> SetsScreen.view3d = true);
			ctx.setScreen(SetsScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("sets-3d");
			ctx.runOnClient(mc -> SetsScreen.view3d = false);
			// Locate on a piece seen in a chest of the world: a waypoint there, kept until cleared; then one in front of you, shown.
			ctx.runOnClient(mc -> {
				Highlight.clear();
				Highlight.show(List.of(new Piece("w", "X", "Waypoint Jacket", "123456", "CHESTPLATE", Kind.SEYMOUR, "Chest (5, 64, -3)", 0, null)));
				if (ColorViewer.config.waypoints.size() != 1 || ColorViewer.config.waypoints.getFirst().x() != 5 || ColorViewer.config.waypoints.getFirst().z() != -3)
					throw new AssertionError("Waypoints: " + ColorViewer.config.waypoints);
				Highlight.clear();
				net.minecraft.core.BlockPos ahead = net.minecraft.core.BlockPos.containing(mc.player.getEyePosition().add(mc.player.getLookAngle().scale(5)));
				ColorViewer.config.waypoints.add(new Config.Waypoint(ahead.getX(), ahead.getY(), ahead.getZ(), "Waypoint Jacket"));
			});
			ctx.setScreen(() -> null);
			ctx.waitTicks(10);
			ctx.takeScreenshot("waypoint");
			ctx.runOnClient(mc -> Highlight.clear());
			ctx.runOnClient(mc -> {
				SetsScreen.db = Db.EXOTIC;
				SetsScreen.tab = "Combat";
				SetsScreen.selected = ColorViewer.catalog.sets().stream().filter(s -> s.name().startsWith("Strong Dragon")).findFirst().orElse(null);
			});
			ctx.setScreen(SetsScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("exotic-world");
			// "Save set" (panel 290, 303): saved at once as copy 1, named after its colour; then "+" (panel 320, 101) for another copy.
			click(ctx, 290, 303);
			ctx.takeScreenshot("exotic-saved");
			click(ctx, 320, 101);
			ctx.takeScreenshot("exotic-plus");
			// Best Match (panel 514, 49), the toolbar's right: the Seymour sets your pieces complete, saved; then the exotic Strong Dragon in black.
			ctx.setScreen(() -> SetsScreen.categories(Db.SEYMOUR));
			ctx.waitTicks(5);
			click(ctx, 450, 49);
			ctx.takeScreenshot("sets-settings");
			click(ctx, 300, 200); // closes it
			click(ctx, 514, 49);
			ctx.takeScreenshot("best-match");
			ctx.runOnClient(mc -> {
				if (SetsScreen.bestMatch(Db.EXOTIC) < 1 || SavedSets.all().stream().noneMatch(s -> s.db() == Db.EXOTIC && s.name().startsWith("Strong Dragon") && SavedSets.complete(s)))
					throw new AssertionError("Best Match built no exotic Strong Dragon set");
			});
			ctx.setScreen(SavedScreen::new);
			ctx.waitTicks(10);
			ctx.takeScreenshot("best-match-saved");
			// Locate (panel 502, 112) on Pure Yellow (second row): its pieces outlined, where they are in the chat, the menu closed.
			click(ctx, 502, 112);
			ctx.waitTicks(10);
			ctx.takeScreenshot("locate");
			ctx.setScreen(() -> null);
			many(ctx);
			ctx.runOnClient(mc -> {
				mc.player.getInventory().setItem(9, exotic);
				mc.player.getInventory().setItem(10, seymour);
			});
			ctx.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			ctx.waitTicks(5);
			double[] at = ctx.computeOnClient(mc -> {
				InventoryScreen s = (InventoryScreen) mc.gui.screen();
				Slot slot = s.getMenu().slots.stream().filter(x -> x.getItem() == exotic || x.getItem().getHoverName().getString().equals("Speedster Leggings")).findFirst().orElseThrow();
				double k = mc.getWindow().getGuiScale();
				return new double[] {(s.leftPos + slot.x + 8) * k, (s.topPos + slot.y + 8) * k};
			});
			ctx.getInput().setCursorPos(at[0], at[1]);
			ctx.waitTicks(5);
			ctx.takeScreenshot("info-window");
		}
	}
}
