package dev.colorviewer;

import dev.colorviewer.core.Kind;
import dev.colorviewer.core.Piece;
import dev.colorviewer.core.SetExport;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** /colorviewer scan: records the pieces of every container opened, writes them to a file on stop. */
final class Scan {
	private record Row(Analysis a, String where, long at) {}

	private static boolean on;
	/** The profile the scan saves to. */
	private static String profile;
	private static Set<Kind> kinds = EnumSet.noneOf(Kind.class);
	private static final Map<String, Row> ROWS = new LinkedHashMap<>();
	/** Pieces new to this scan in the container open now, per kind, announced when it closes. */
	private static final Map<Kind, Integer> FRESH = new EnumMap<>(Kind.class);
	/** Stacks of the open container already read (by identity: a changed slot holds a new stack object). */
	private static final Set<ItemStack> DONE = Collections.newSetFromMap(new IdentityHashMap<>());

	private Scan() {}

	static boolean running() {
		return on;
	}

	static int size() {
		return ROWS.size();
	}

	/** The pieces of the scan running now, for the set builder. */
	static List<Piece> pieces() {
		List<Piece> out = new ArrayList<>();
		ROWS.values().forEach(r -> out.add(r.a().piece(r.where())));
		return out;
	}

	static void start(Set<Kind> wanted, String profile) {
		on = true;
		Scan.profile = profile;
		Collection.use(profile);
		kinds = EnumSet.copyOf(wanted);
		ROWS.clear();
		FRESH.clear();
		ColorViewer.chat(Lines.text("Scan of " + profile + " started: open your chests, backpacks, ender chest, wardrobe…", Lines.WHITE));
		// How to stop it, a click away.
		ColorViewer.chat(Lines.text("To stop the scan: ", Lines.GRAY).append(Lines.text("/colorviewer scan stop", 0x60A5FA)
			.withStyle(s -> s.withUnderlined(true).withClickEvent(new ClickEvent.RunCommand("/colorviewer scan stop"))
				.withHoverEvent(new HoverEvent.ShowText(Lines.text("Click to stop the scan and save it", Lines.GRAY))))));
	}

	/** The chest of the world the container open now is (null: a menu, an ender chest, a backpack…). */
	private static net.minecraft.core.BlockPos at;

	/** A container opens: the chest, barrel or shulker box looked at when its title is one of theirs. */
	static void opened(AbstractContainerScreen<?> screen) {
		Minecraft mc = Minecraft.getInstance();
		String title = screen.getTitle().getString();
		at = null;
		if (!(title.equals("Chest") || title.equals("Large Chest") || title.equals("Barrel") || title.contains("Shulker Box"))) return;
		if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit && mc.level != null) {
			net.minecraft.world.level.block.Block b = mc.level.getBlockState(hit.getBlockPos()).getBlock();
			if (b instanceof net.minecraft.world.level.block.ChestBlock || b instanceof net.minecraft.world.level.block.BarrelBlock
				|| b instanceof net.minecraft.world.level.block.ShulkerBoxBlock) at = hit.getBlockPos();
		}
	}

	/** Every tick of an open container: items arrive a few ticks after the screen opens. */
	static void read(AbstractContainerScreen<?> screen) {
		if (!on) return;
		String where = screen.getTitle().getString() + (at == null ? "" : " (" + at.getX() + ", " + at.getY() + ", " + at.getZ() + ")"); // where Locate finds it
		for (Slot slot : screen.getMenu().slots) {
			if (!DONE.add(slot.getItem())) continue;
			Analysis a = Analysis.of(slot.getItem());
			if (a == null || a.kind() == null || !kinds.contains(a.kind()) || a.read().uuid().isEmpty()) continue;
			// The player's own inventory shows in every container; it keeps the name "Inventory".
			String place = slot.container == Minecraft.getInstance().player.getInventory() ? "Inventory" : where;
			if (ROWS.put(a.read().uuid(), new Row(a, place, System.currentTimeMillis())) != null) continue;
			FRESH.merge(a.kind(), 1, Integer::sum);
			Db db = Db.of(a.kind());
			if (db != null && a.read().hex() != null && a.read().hex().length() == 6) {
				for (Bounty.Entry e : Bounty.found(db, a.read().name(), a.read().slot(), a.read().hex()))
					ColorViewer.chat(Lines.text("Bounty list: found " + e.piece() + " for " + e.set() + " (#" + a.read().hex() + "), taken off.", Lines.GOOD));
			}
		}
	}

	static void closed(AbstractContainerScreen<?> screen) {
		DONE.clear();
		if (!on || FRESH.isEmpty()) return;
		int n = FRESH.values().stream().mapToInt(Integer::intValue).sum();
		ColorViewer.chat(Lines.text("+" + n + "  ", Lines.GOOD).append(counts(FRESH)).append(Lines.text("   (" + ROWS.size() + " in this scan)", Lines.DIM)));
		FRESH.clear();
	}

	/** "3 Seymour · 1 Exotic · 1 Bleached", each kind in its colour. */
	private static MutableComponent counts(Map<Kind, Integer> byKind) {
		MutableComponent c = Lines.text("", Lines.WHITE);
		boolean first = true;
		for (Map.Entry<Kind, Integer> e : byKind.entrySet()) {
			if (!first) c.append(Lines.text(" · ", Lines.DIM));
			c.append(Lines.text(e.getValue() + " " + e.getKey().label, e.getKey().rgb));
			first = false;
		}
		return c;
	}

	static void stop() {
		if (!on) {
			ColorViewer.chat(Lines.text("No scan is running. Start one with /colorviewer scan start", Lines.GRAY));
			return;
		}
		on = false;
		// One file per type scanned and profile, "seymour-orange.txt": each new scan writes it again. A type with no piece gets none (an empty one from before goes).
		Path dir = Config.DIR.resolve("scans");
		List<String> written = new ArrayList<>();
		try {
			Files.createDirectories(dir);
			for (Kind k : kinds) {
				Path file = dir.resolve(k.label.toLowerCase(java.util.Locale.ROOT).replace(' ', '_') + "-" + profile.toLowerCase(java.util.Locale.ROOT) + ".txt");
				List<Row> rows = ROWS.values().stream().filter(r -> r.a().kind() == k).toList();
				if (rows.isEmpty()) {
					if (Files.exists(file) && Files.readString(file).isBlank()) Files.delete(file);
					continue;
				}
				Files.writeString(file, export(rows), StandardCharsets.UTF_8);
				written.add(file.getFileName().toString());
			}
		} catch (Exception e) {
			ColorViewer.LOG.warn("ColorViewer: scan not written", e);
			ColorViewer.chat(Lines.text("The scan file could not be written: " + e.getMessage(), Lines.WARN));
			return;
		}
		Collection.use(profile); // the screens may have switched to another profile meanwhile
		Collection.merge(pieces());
		Map<Kind, Integer> all = new EnumMap<>(Kind.class);
		ROWS.values().forEach(r -> all.merge(r.a().kind(), 1, Integer::sum));
		ColorViewer.chat(Lines.text(ROWS.size() + " pieces saved to " + profile + (all.isEmpty() ? "." : ": "), Lines.WHITE).append(counts(all)));
		ColorViewer.chat(Lines.text("[Open the folder]", 0x60A5FA).withStyle(s -> s.withUnderlined(true).withClickEvent(new ClickEvent.OpenFile(dir))
			.withHoverEvent(new HoverEvent.ShowText(Lines.text(written.isEmpty() ? "No file: no piece scanned" : String.join(", ", written), Lines.GRAY)))));
	}

	/** Seymour pieces by set (see SetExport), then the other kinds: "Speedster Leggings - #000000 (Pure Black)". */
	private static String export(List<Row> rows) {
		List<SetExport.Graded> seymour = new ArrayList<>();
		Map<Kind, StringBuilder> others = new EnumMap<>(Kind.class);
		for (Row r : rows) {
			Analysis a = r.a();
			String hex = a.read().hex();
			if (a.grade() != null) seymour.add(new SetExport.Graded(hex, a.read().slot(), a.grade()));
			else others.computeIfAbsent(a.kind(), k -> new StringBuilder()).append(clean(a.read().name())).append(" - ")
				.append(hex == null ? "no colour" : "#" + hex).append(a.named() == null ? "" : " (" + a.named().name() + ")").append('\n');
		}
		StringBuilder b = new StringBuilder(SetExport.text(seymour, ColorViewer.catalog));
		others.forEach((k, lines) -> b.append(b.isEmpty() ? "" : "\n").append(k.label).append('\n').append(lines));
		return b.toString();
	}

	private static String clean(String s) {
		return s.replaceAll("§.", "").replace('\t', ' ').replace('\n', ' ');
	}
}
