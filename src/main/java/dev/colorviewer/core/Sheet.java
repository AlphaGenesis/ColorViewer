package dev.colorviewer.core;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * A table to paste in Google Sheets: as tab-separated text, and as an HTML table whose cells keep their fill (the text on
 * it black or white, whichever reads), every text on the left.
 */
public final class Sheet {
	/** A cell: its text and its fill (a hex, null for none). */
	public record Cell(String text, String fill) {
		public static Cell of(String text) {
			return new Cell(text, null);
		}
	}

	private Sheet() {}

	/** A hex cell: "#0B2E0A - 0x2x0x" on its own colour (a piece with no colour: as it is). */
	public static Cell hex(String hex) {
		return hex.length() != 6 ? Cell.of(hex) : new Cell("#" + hex + " - " + HexPattern.axbxcx(hex), hex);
	}

	/**
	 * A number Google Sheets reads as one, so its column sorts: written the way this computer writes them ("3,01" in
	 * French), since "3.01" is a date (3 January) there and "0.80" a text.
	 * shortcut: assumes the sheet's locale (File › Settings) is the computer's; if it is not, ask which one to write for.
	 */
	public static Cell number(double value, int decimals, String fill) {
		return new Cell(String.format(Locale.getDefault(Locale.Category.FORMAT), "%." + decimals + "f", value), fill);
	}

	public static String tsv(List<List<Cell>> rows) {
		return rows.stream().map(r -> r.stream().map(Cell::text).collect(Collectors.joining("\t"))).collect(Collectors.joining("\n"));
	}

	public static String html(List<List<Cell>> rows) {
		StringBuilder b = new StringBuilder("<table>");
		for (List<Cell> r : rows) {
			b.append("<tr>");
			for (Cell c : r) {
				b.append("<td style=\"text-align:left"); // numbers too, like the text
				if (c.fill() != null) b.append(";background-color:#").append(c.fill()).append(";color:").append(ColorMath.lab(c.fill())[0] > 55 ? "#000000" : "#FFFFFF");
				b.append("\">").append(c.text().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")).append("</td>");
			}
			b.append("</tr>");
		}
		return b.append("</table>").toString();
	}

	/** Windows' "HTML Format" of a fragment: a header saying where the page and the fragment start and end, in UTF-8 bytes. */
	public static byte[] cfHtml(String fragment) {
		String head = "Version:0.9\r\nStartHTML:%010d\r\nEndHTML:%010d\r\nStartFragment:%010d\r\nEndFragment:%010d\r\n";
		String pre = "<html><body><!--StartFragment-->", post = "<!--EndFragment--></body></html>";
		int start = String.format(Locale.ROOT, head, 0, 0, 0, 0).length(), from = start + utf8(pre), to = from + utf8(fragment);
		return (String.format(Locale.ROOT, head, start, to + utf8(post), from, to) + pre + fragment + post + "\0").getBytes(StandardCharsets.UTF_8);
	}

	private static int utf8(String s) {
		return s.getBytes(StandardCharsets.UTF_8).length;
	}
}
