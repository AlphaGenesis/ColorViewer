package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class SheetTest {
	static final List<List<Sheet.Cell>> ROWS = List.of(List.of(Sheet.Cell.of("Hex"), Sheet.Cell.of("ΔE")),
		List.of(Sheet.hex("0B2E0A"), new Sheet.Cell("14.33", "FFA500")),
		List.of(Sheet.hex("FFFD02"), Sheet.Cell.of("<&>")));

	@Test
	void tabSeparatedRows() {
		assertEquals("Hex\tΔE\n#0B2E0A - 0x2x0x\t14.33\n#FFFD02 - FxFx0x\t<&>", Sheet.tsv(ROWS));
	}

	@Test
	void htmlKeepsFillsReadableTextOnTheLeft() {
		String h = Sheet.html(ROWS);
		assertTrue(h.contains("<td style=\"text-align:left;background-color:#0B2E0A;color:#FFFFFF\">#0B2E0A - 0x2x0x</td>"), h); // dark: white text
		assertTrue(h.contains("style=\"text-align:left;background-color:#FFFD02;color:#000000\">"), h); // light: black text
		assertTrue(h.contains("<td style=\"text-align:left\">&lt;&amp;&gt;</td>"), h);
	}

	@Test
	void numbersAsTheComputerWritesThem() {
		Locale was = Locale.getDefault(Locale.Category.FORMAT);
		try {
			Locale.setDefault(Locale.Category.FORMAT, Locale.FRANCE);
			assertEquals("3,01", Sheet.number(3.01, 2, null).text()); // "3.01" would be 3 January in a French sheet
			assertEquals("0,80", Sheet.number(0.8, 2, null).text());
			assertEquals("51", Sheet.number(51, 0, null).text());
			Locale.setDefault(Locale.Category.FORMAT, Locale.US);
			assertEquals("3.01", Sheet.number(3.01, 2, null).text());
		} finally {
			Locale.setDefault(Locale.Category.FORMAT, was);
		}
	}

	@Test
	void cfHtmlOffsetsPointAtTheFragment() {
		byte[] b = Sheet.cfHtml("<table>Δ</table>");
		String s = new String(b, StandardCharsets.UTF_8);
		int from = Integer.parseInt(s.replaceAll("(?s).*StartFragment:(\\d+).*", "$1")), to = Integer.parseInt(s.replaceAll("(?s).*EndFragment:(\\d+).*", "$1"));
		int start = Integer.parseInt(s.replaceAll("(?s).*StartHTML:(\\d+).*", "$1")), end = Integer.parseInt(s.replaceAll("(?s).*EndHTML:(\\d+).*", "$1"));
		assertEquals("<table>Δ</table>", new String(b, from, to - from, StandardCharsets.UTF_8));
		assertEquals("<html><body><!--StartFragment--><table>Δ</table><!--EndFragment--></body></html>", new String(b, start, end - start, StandardCharsets.UTF_8));
		assertEquals(0, b[b.length - 1]);
	}
}
