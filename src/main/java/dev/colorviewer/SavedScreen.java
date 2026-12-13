package dev.colorviewer;

import static dev.colorviewer.BountyScreen.LX;
import static dev.colorviewer.BountyScreen.LY;
import static dev.colorviewer.BountyScreen.ROW;

import dev.colorviewer.Config.Saved;
import dev.colorviewer.core.Catalog;
import dev.colorviewer.core.Piece;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;

/**
 * Set builder › Saved sets: every set you saved, its pieces' colours (red: missing); a click opens it, "Locate" outlines its
 * pieces in your containers and lists in the chat where each one is (the menu closes to show it), "×" unsaves it.
 */
final class SavedScreen extends PanelScreen {
	/** The database shown, null for all of them. */
	static Db only;
	private int scroll;
	private EditBox search;

	SavedScreen() {
		super("ColorViewer · Saved sets");
	}

	@Override
	protected int section() {
		return 0;
	}

	@Override
	protected int sub() {
		return SetsScreen.dbs().size();
	}

	@Override
	protected String title() {
		return "Set builder › Saved sets";
	}

	@Override
	protected String status() {
		int n = list().size(), all = SavedSets.all().size();
		return n == all ? all + (all == 1 ? " set" : " sets") : n + " of " + all;
	}

	private int rows() {
		return BountyScreen.visible(this);
	}

	@Override
	protected void build() {
		search = addRenderableWidget(BountyScreen.search(s -> scroll = 0));
		BountyScreen.dbDrop(this, LX + BountyScreen.SEARCH_W + 6, () -> only, d -> only = d);
	}

	@Override
	protected void changed() {
		scroll = 0;
	}

	private List<Saved> list() {
		return SavedSets.all().stream().filter(s -> (only == null || s.db() == only) && BountyScreen.matches(search.getValue(), "", s.name())).toList();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		List<Saved> list = list();
		frame(g);
		BountyScreen.searchFrame(g, search);
		BountyScreen.listFrame(g, this, new String[] {"PIECES", "SET", "DATABASE"}, new int[] {LX + 8, LX + 60, LX + 270}, -1);
		if (list.isEmpty()) {
			String why = SavedSets.all().isEmpty() ? "Nothing yet: open a set in the set builder and press Save set." : "Nothing matches.";
			Ui.text(g, Ui.fit(why, Ui.SMALL, pw - 48), LX + 10, LY + 6, Ui.MUTED);
		}
		for (int i = scroll; i < Math.min(list.size(), scroll + rows()); i++) {
			Saved s = list.get(i);
			int y = LY + (i - scroll) * ROW;
			if (mx >= LX && mx < pw - 14 && my >= y && my < y + ROW) Ui.round(g, LX + 3, y, pw - 34, ROW, 3, Ui.ROW_HOVER);
			// Its four slots: the piece's colour, or an empty red square where none is.
			int sx = LX + 8;
			for (String slot : Catalog.SLOTS) {
				String uuid = s.pieces().get(slot);
				Piece p = uuid == null ? null : Collection.get(uuid);
				if (p != null) Ui.swatch(g, sx, y + 3, 10, 10, p.hex());
				else if (s.wanted().containsKey(slot)) Ui.panel(g, sx, y + 3, 10, 10, 2, Ui.BAD_BG, Ui.BAD);
				sx += 12;
			}
			Ui.text(g, Ui.fit(s.name(), Ui.BODY, 200), LX + 60, y + 4, Ui.TEXT);
			int c = s.db().rgb();
			int cw = Ui.chip(g, s.db().label.toUpperCase(Locale.ROOT), LX + 270, y + 3, c, Ui.soft(c), Ui.edge(c));
			long missing = s.wanted().keySet().stream().filter(slot -> s.pieces().get(slot) == null || !Collection.has(s.pieces().get(slot))).count();
			Ui.text(g, Ui.t(missing == 0 ? "complete" : missing + " missing", Ui.SMALL), LX + 276 + cw, y + 4, missing == 0 ? Ui.GOOD_TEXT : Ui.BAD_TEXT);
			BountyScreen.removeButton(g, pw, y, mx, my);
			boolean any = !pieces(s).isEmpty(), over = any && overLocate(mx, my, y);
			Ui.panel(g, LOCATE_X, y + 2, LOCATE_W, 12, 3, over ? Ui.ACCENT_SOFT : Ui.GHOST, over ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
			Ui.textMiddle(g, Ui.t("Locate", Ui.SMALL), LOCATE_X + LOCATE_W / 2f, y + 8, !any ? Ui.HINT : over ? Ui.ACCENT : Ui.SOFT);
		}
		Ui.scrollbar(g, pw - 21, LY, rows() * ROW - 2, scroll, rows(), list.size(), v -> scroll = v);
	}

	/** Left of the "×": Locate. */
	private static final int LOCATE_W = 44, LOCATE_X = W - 14 - 26 - 6 - LOCATE_W;

	private static boolean overLocate(double x, double y, int rowY) {
		return x >= LOCATE_X && x < LOCATE_X + LOCATE_W && y >= rowY + 2 && y < rowY + 14;
	}

	/** The pieces of a saved set still in your collection. */
	private static List<Piece> pieces(Saved s) {
		return s.pieces().values().stream().map(Collection::get).filter(java.util.Objects::nonNull).toList();
	}

	@Override
	protected boolean clicked(double x, double y) {
		if (y < LY || x < LX || x >= pw - 14) return false;
		int i = scroll + (int) ((y - LY) / ROW);
		List<Saved> list = list();
		if (i >= list.size() || i >= scroll + rows()) return false;
		Saved s = list.get(i);
		if (BountyScreen.overRemove(pw, x, y, LY + (i - scroll) * ROW)) {
			SavedSets.remove(s);
			return true;
		}
		if (overLocate(x, y, LY + (i - scroll) * ROW)) {
			if (pieces(s).isEmpty()) return true;
			Highlight.show(pieces(s));
			onClose(); // the chat says where each piece is; your containers outline them
			return true;
		}
		// Open it in the set builder, on its category.
		SetsScreen.db = s.db();
		SetsScreen.tab = s.category();
		SetsScreen.creating = false;
		SetsScreen.selected = s.category() == null ? null
			: SetsScreen.setsOf(s.db(), s.category()).stream().filter(a -> a.name().equals(s.base())).findFirst().orElse(null);
		SetsScreen.slotAt.put(s.db() + "/" + s.base(), SavedSets.of(s.db(), s.base()).indexOf(s)); // that copy, of the set's
		minecraft.gui.setScreen(new SetsScreen());
		return true;
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		scroll = Math.max(0, Math.min(Math.max(0, list().size() - rows()), scroll - (int) Math.signum(amount) * 3));
		return true;
	}
}
