package dev.colorviewer;

import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.Widgets.Tile;
import dev.colorviewer.core.Kind;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * /colorviewer scan start: pick the profile the scan saves to (one of yours, as Hypixel showed them: the one you play is
 * chosen), tick what the export should keep, then start it.
 */
final class ScanScreen extends PanelScreen {
	private static final int TILES_Y = 84;
	private final Set<Kind> picked = EnumSet.noneOf(Kind.class);
	/** The profile the scan saves to; none until picked, unless the one played is known. */
	private String profile;

	ScanScreen() {
		super("ColorViewer · Scan");
		picked.addAll(ColorViewer.config.exportKinds);
	}

	private static String describe(Kind k) {
		return switch (k) {
			case SEYMOUR -> "Velvet, Cashmere, Satin, Oxford";
			case OG_FAIRY -> "Purple half of the Fairy cycle";
			case FAIRY -> "Fairy armor shades";
			case BLEACHED -> "Colour removed: no value";
			case CRYSTAL -> "16 Crystal shades";
			case GLITCHED -> "Kept another armor's colour";
			case SPOOK -> "Great Spook shades";
			case EXOTIC -> "Any other odd colour";
		};
	}

	@Override
	protected int section() {
		return 4;
	}

	@Override
	protected void build() {
		// Your profiles: the one you play is picked; there is no other way to name one.
		Profiles.tabList();
		if (profile == null) profile = Profiles.current;
		Dropdown pick = drop(new Dropdown(14, TOOL_Y, 150, null, () -> "Profile · " + (profile == null ? "pick one" : profile), false)).width(170);
		pick.head("Saved to the profile");
		if (Profiles.all().isEmpty()) pick.head("none seen yet: join SkyBlock");
		for (String p : Profiles.all()) pick.radio(p, null, () -> p.equals(profile), () -> profile = p);
		Kind[] kinds = Kind.values();
		for (int i = 0; i < kinds.length; i++) {
			Kind k = kinds[i];
			int w = (pw - 28 - 8) / 2; // two columns across the panel
			addRenderableWidget(new Tile(14 + (i % 2) * (w + 8), TILES_Y + (i / 2) * 42, w, 36, k.label, describe(k), 0xFF000000 | k.rgb,
				() -> picked.contains(k), () -> {
					if (!picked.remove(k)) picked.add(k);
				}));
		}
		// The toolbar's right: tick all, none, then start.
		addRenderableWidget(new TextButton(pw - 14 - 108 - 6 - 50 - 4 - 40, TOOL_Y, 40, 20, "All", Look.GHOST, null, () -> picked.addAll(EnumSet.allOf(Kind.class))));
		addRenderableWidget(new TextButton(pw - 14 - 108 - 6 - 50, TOOL_Y, 50, 20, "None", Look.GHOST, null, picked::clear));
		addRenderableWidget(new TextButton(pw - 14 - 108, TOOL_Y, 108, 20, "Start the scan", Look.PRIMARY, null, () -> {
			if (picked.isEmpty() || !Collection.valid(profile)) return;
			ColorViewer.config.exportKinds = EnumSet.copyOf(picked);
			ColorViewer.config.save();
			Scan.start(picked, profile);
			onClose();
		}));
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		Ui.text(g, Ui.t("WHAT THE EXPORT KEEPS", Ui.LABEL), 14, TILES_Y - 12, Ui.DIM);
		// Under the tiles: what is missing before a scan, else what it will do.
		boolean ok = Collection.valid(profile) && !picked.isEmpty();
		String note = Profiles.all().isEmpty() ? "No profile seen yet: join SkyBlock, or open /profiles, and they show in Profile."
			: !Collection.valid(profile) ? "Pick the profile you scan, in Profile."
			: Scan.running() ? "A scan is running (" + Scan.size() + " pieces): starting again clears it."
			: picked.isEmpty() ? "Tick at least one type." : picked.size() + " / " + Kind.values().length + " types · saved to " + profile;
		Ui.text(g, Ui.fit(note, Ui.SMALL, pw - 28), 14, TILES_Y + 4 * 42 + 4, !ok || Scan.running() ? Ui.BAD_TEXT : Ui.MUTED);
	}
}
