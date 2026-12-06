package dev.colorviewer;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Where the ColorViewer menu opens: a tile per section of the sidebar, with a line about it, its numbers in colour. */
final class HomeScreen extends PanelScreen {
	private static final int COLS = 3, GAP = 10, TOP = 44;

	/** A short line per section of MENU, in its order, worked out when drawn. */
	private final List<Supplier<Component>> tiles = List.of(
		() -> {
			int done = (int) SavedSets.all().stream().filter(SavedSets::complete).count(), todo = ready(0);
			if (done + todo == 0) return plain(ColorViewer.catalog.sets().size() + " sets");
			return stat(done, "complete", SetsScreen.COMPLETE).append(plain(" · ")).append(stat(todo, "to build", SetsScreen.COMPLETABLE));
		},
		() -> ready(1) > 0 ? stat(ready(1), ready(1) == 1 ? "fade ready" : "fades ready", Ui.ACCENT) : plain("Fades of 4 pieces"),
		() -> stat(BountyScreen.rows(null).size(), "wanted", Ui.GOLD),
		() -> stat(Collection.all().size(), Collection.all().size() == 1 ? "piece" : "pieces", 0xFF60A5FA),
		() -> Scan.running() ? stat(Scan.size(), "pieces · running", Ui.GOOD) : plain("Chests and backpacks"),
		() -> plain("Tags and options"));

	HomeScreen() {
		super("ColorViewer");
	}

	/** A number that stands out (bold, in its colour), then what it counts. */
	private static MutableComponent stat(int n, String what, int argb) {
		return Ui.t(String.valueOf(n), Ui.BOLD).copy().withStyle(st -> st.withColor(argb & 0xFFFFFF)).append(plain(" " + what));
	}

	private static MutableComponent plain(String s) {
		return Component.literal(s).withStyle(st -> st.withColor(Ui.MUTED & 0xFFFFFF).withBold(false));
	}

	@Override
	protected void build() {}

	private int tileW() {
		return (pw - 28 - GAP * (COLS - 1)) / COLS;
	}

	private int tileH() {
		int rows = (tiles.size() + COLS - 1) / COLS;
		return (ph - TOP - 16 - GAP * (rows - 1)) / rows;
	}

	private int at(double x, double y) {
		for (int i = 0; i < tiles.size(); i++) {
			int tx = 14 + i % COLS * (tileW() + GAP), ty = TOP + i / COLS * (tileH() + GAP);
			if (x >= tx && x < tx + tileW() && y >= ty && y < ty + tileH()) return i;
		}
		return -1;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		int over = at(mx, my), w = tileW(), h = tileH();
		for (int i = 0; i < tiles.size(); i++) {
			int x = 14 + i % COLS * (w + GAP), y = TOP + i / COLS * (h + GAP);
			boolean on = i == over;
			Ui.panel(g, x, y, w, h, 10, on ? Ui.ROW_HOVER : Ui.CARD, on ? Ui.ACCENT_EDGE : Ui.CARD_EDGE);
			if (on) Ui.accent(g, x + 1, y + 1, w - 2, 3, 0); // the chosen tile's top edge lights up
			// The icon on a soft hexagon, then the title and its line.
			Ui.hexagon(g, x + w / 2f, y + h / 2f - 18, 22, on ? Ui.ACCENT_SOFT : Ui.GHOST);
			icon(g, i, x + w / 2f - 16, y + h / 2f - 34, 2);
			Ui.textCenter(g, Ui.t(MENU[i], Ui.BOLD), x + w / 2f, y + h / 2f + 14, on ? Ui.TEXT : Ui.SOFT);
			Ui.textCenter(g, tiles.get(i).get(), x + w / 2f, y + h / 2f + 28, Ui.DIM);
		}
	}

	@Override
	protected boolean clicked(double x, double y) {
		int i = at(x, y);
		if (i < 0) return false;
		minecraft.gui.setScreen(open(i));
		return true;
	}
}
