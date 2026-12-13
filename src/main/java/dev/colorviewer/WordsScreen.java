package dev.colorviewer;

import static dev.colorviewer.BountyScreen.HEAD_Y;
import static dev.colorviewer.BountyScreen.LX;
import static dev.colorviewer.BountyScreen.LY;
import static dev.colorviewer.BountyScreen.ROW;

import dev.colorviewer.Widgets.Look;
import dev.colorviewer.Widgets.TextButton;
import dev.colorviewer.core.HexPattern;
import dev.colorviewer.core.Kind;
import dev.colorviewer.core.Piece;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * List › Words: your Seymour pieces whose hex has a word, six letters first; at the right, the words you added to look for
 * ("×" takes one off). The toolbar: a word to add, and whether fake words (digits for letters: D3CAD3) count.
 */
final class WordsScreen extends PanelScreen {
	/** The pieces' card and its columns; the card of your words. */
	private static final int LW = 384, C_HEX = LX + 138, C_WORD = LX + 194, C_WHERE = LX + 286, RX = LX + LW + 8, RW = W - 14 - RX;
	private static final int ROWS = (H - 12 - LY) / ROW;
	private int scroll, wordScroll;
	private EditBox box;

	WordsScreen() {
		super("ColorViewer · Words");
	}

	@Override
	protected int section() {
		return 2;
	}

	@Override
	protected int sub() {
		return 2;
	}

	@Override
	protected String title() {
		return "List › Words";
	}

	/** A piece and the word in its hex. */
	private record Row(Piece piece, HexPattern.Word word) {}

	private static List<Row> list() {
		return Collection.all().stream().filter(p -> p.kind() == Kind.SEYMOUR && p.hex().length() == 6).map(p -> new Row(p, HexPattern.word(p.hex())))
			.filter(r -> r.word() != null).sorted(Comparator.comparingInt((Row r) -> -r.word().word().length()).thenComparing(r -> r.word().fake())
				.thenComparing(r -> r.word().word())).toList();
	}

	@Override
	protected String status() {
		List<Row> list = list();
		long fake = list.stream().filter(r -> r.word().fake()).count();
		return list.size() + (list.size() == 1 ? " piece" : " pieces") + (fake > 0 ? " · " + fake + " fake" : "");
	}

	@Override
	protected void build() {
		box = new EditBox(font, LX + 8, TOOL_Y + 6, 100, 10, Component.literal("word"));
		box.setBordered(false);
		box.setMaxLength(6);
		box.setTextColor(Ui.TEXT);
		box.setHint(Component.literal("Your word…").withStyle(st -> st.withColor(Ui.DIM)));
		addRenderableWidget(box);
		addRenderableWidget(new TextButton(LX + 122, TOOL_Y, 46, 20, "Add", Look.PRIMARY, null, this::add));
		addRenderableWidget(new TextButton(pw - 14 - 110, TOOL_Y, 110, 20, () -> "Fake words: " + (ColorViewer.config.fakeWords ? "on" : "off"), Look.TOGGLE,
			() -> ColorViewer.config.fakeWords, () -> {
				ColorViewer.config.fakeWords = !ColorViewer.config.fakeWords;
				SettingsScreen.save();
				scroll = 0;
			}));
	}

	private void add() {
		String word = box.getValue().toUpperCase(Locale.ROOT);
		if (!HexPattern.spells(word)) {
			toast("3 to 6 letters a hex can spell: A to G, I, L, O, S, T, Z");
			return;
		}
		ColorViewer.config.words.add(word);
		SettingsScreen.save();
		box.setValue("");
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (!box.isFocused() || !e.isConfirmation()) return super.keyPressed(e);
		add();
		return true;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		frame(g);
		Ui.panel(g, LX, TOOL_Y, 116, 20, 8, Ui.FIELD, box.isFocused() ? Ui.ACCENT_EDGE : Ui.FIELD_EDGE);
		Ui.panel(g, LX, HEAD_Y, LW, ph - 10 - HEAD_Y, 9, Ui.CARD, Ui.CARD_EDGE);
		Ui.panel(g, RX, HEAD_Y, RW, ph - 10 - HEAD_Y, 9, Ui.CARD, Ui.CARD_EDGE);
		String[] heads = {"PIECE", "HEX", "WORD", "LOCATION", "YOUR WORDS"};
		int[] xs = {LX + 8, C_HEX, C_WORD, C_WHERE, RX + 10};
		for (int i = 0; i < heads.length; i++) Ui.text(g, Ui.t(heads[i], Ui.LABEL), xs[i], HEAD_Y + 6, Ui.DIM);
		Ui.hline(g, LX + 6, LY - 3, LW - 12, Ui.CARD_EDGE);
		Ui.hline(g, RX + 6, LY - 3, RW - 12, Ui.CARD_EDGE);
		List<Row> list = list();
		if (list.isEmpty()) Ui.wrap(g, "None of your Seymour pieces has a word in its hex.", Ui.SMALL, LX + LW / 2f, LY + 40, LW - 40, Ui.MUTED);
		for (int i = scroll; i < Math.min(list.size(), scroll + ROWS); i++) {
			Row r = list.get(i);
			Piece p = r.piece();
			int y = LY + (i - scroll) * ROW;
			if (mx >= LX && mx < LX + LW && my >= y && my < y + ROW) Ui.round(g, LX + 3, y, LW - 6, ROW, 6, Ui.ROW_HOVER);
			Ui.swatch(g, LX + 8, y + 3, 10, 10, p.hex());
			Ui.text(g, Ui.fit(p.name(), Ui.BODY, C_HEX - LX - 26), LX + 22, y + 4, Ui.TEXT);
			Ui.text(g, Ui.t("#" + p.hex(), Ui.BOLD), C_HEX, y + 4, Ui.SOFT);
			Ui.tag(g, r.word().toString(), C_WORD, y + 3, Ui.GOOD);
			if (p.where() != null) Ui.text(g, Ui.fit(p.where(), Ui.SMALL, LX + LW - 12 - C_WHERE), C_WHERE, y + 4, Ui.DIM);
		}
		Ui.scrollbar(g, LX + LW - 7, LY, ROWS * ROW - 2, scroll, ROWS, list.size(), v -> scroll = v);
		List<String> words = List.copyOf(ColorViewer.config.words);
		if (words.isEmpty()) Ui.wrap(g, "None yet: add words to find in your hexes. 3 counts as E, 0 as O, 1 as I or L…", Ui.SMALL, RX + RW / 2f, LY + 8, RW - 20, Ui.MUTED);
		for (int i = wordScroll; i < Math.min(words.size(), wordScroll + ROWS); i++) {
			int y = LY + (i - wordScroll) * ROW;
			boolean over = mx >= RX && mx < RX + RW && my >= y && my < y + ROW, x = over && mx >= RX + RW - 26;
			if (over) Ui.round(g, RX + 3, y, RW - 6, ROW, 6, Ui.ROW_HOVER);
			Ui.text(g, Ui.t(words.get(i), Ui.BODY), RX + 10, y + 4, Ui.TEXT);
			if (over) Ui.icon(g, "×", RX + RW - 17, y + 8, x ? Ui.BAD_TEXT : Ui.MUTED);
		}
		Ui.scrollbar(g, RX + RW - 7, LY, ROWS * ROW - 2, wordScroll, ROWS, words.size(), v -> wordScroll = v);
	}

	@Override
	protected boolean clicked(double x, double y) {
		int i = wordScroll + (int) Math.floor((y - LY) / ROW);
		List<String> words = List.copyOf(ColorViewer.config.words);
		if (y < LY || x < RX + RW - 26 || x >= RX + RW || i >= Math.min(words.size(), wordScroll + ROWS)) return false;
		ColorViewer.config.words.remove(words.get(i));
		SettingsScreen.save();
		wordScroll = Math.clamp(wordScroll, 0, Math.max(0, words.size() - 1 - ROWS));
		return true;
	}

	@Override
	protected boolean scrolled(double x, double y, double amount) {
		int by = (int) Math.signum(amount) * 3;
		if (x >= RX) wordScroll = Math.clamp(wordScroll - by, 0, Math.max(0, ColorViewer.config.words.size() - ROWS));
		else scroll = Math.clamp(scroll - by, 0, Math.max(0, list().size() - ROWS));
		return true;
	}
}
