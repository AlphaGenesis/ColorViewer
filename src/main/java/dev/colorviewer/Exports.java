package dev.colorviewer;

import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import dev.colorviewer.core.Sheet;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;

/**
 * The lists' text exports (collection, Bounty, Missing): config/colorviewer/exports/what-profile.txt ("missing-orange.txt"),
 * written again on each export, never a second file; and their tables copied for Google Sheets.
 */
final class Exports {
	static final Path DIR = Config.DIR.resolve("exports");

	private Exports() {}

	/** Writes the text and posts a link to the folder; the file's name, or null when it could not be written. */
	static String write(String what, String text) {
		String p = ColorViewer.config.profile;
		String name = what + "-" + (p == null ? "none" : p.toLowerCase(Locale.ROOT).replace(' ', '_')) + ".txt";
		try {
			Files.createDirectories(DIR);
			Files.writeString(DIR.resolve(name), text, StandardCharsets.UTF_8);
		} catch (Exception e) {
			ColorViewer.LOG.warn("ColorViewer: " + name + " not written", e);
			ColorViewer.chat(Lines.text(name + " could not be written: " + e.getMessage(), Lines.WARN));
			return null;
		}
		ColorViewer.chat(Lines.text("Exported to " + name + ". ", Lines.WHITE).append(Lines.text("[Open the folder]", 0x60A5FA)
			.withStyle(s -> s.withUnderlined(true).withClickEvent(new ClickEvent.OpenFile(DIR))
				.withHoverEvent(new HoverEvent.ShowText(Lines.text(DIR.toString(), Lines.GRAY))))));
		return name;
	}

	/** Copies a table: on Windows as HTML too, so Google Sheets keeps its colours and numbers; elsewhere as text alone. */
	static void copy(List<List<Sheet.Cell>> rows) {
		String text = Sheet.tsv(rows);
		if (!System.getProperty("os.name", "").startsWith("Windows") || !copyWindows(text, Sheet.cfHtml(Sheet.html(rows))))
			Minecraft.getInstance().keyboardHandler.setClipboard(text);
	}

	/** Win32's clipboard calls (JNA comes with Minecraft). */
	private interface User32 extends Library {
		User32 I = Native.load("user32", User32.class);

		boolean OpenClipboard(Pointer owner);

		Pointer GetActiveWindow();

		boolean EmptyClipboard();

		Pointer SetClipboardData(int format, Pointer data);

		boolean CloseClipboard();

		int RegisterClipboardFormatA(String name);
	}

	private interface Kernel32 extends Library {
		Kernel32 I = Native.load("kernel32", Kernel32.class);

		Pointer GlobalAlloc(int flags, long bytes);

		Pointer GlobalLock(Pointer mem);

		boolean GlobalUnlock(Pointer mem);
	}

	/** The text and the HTML on Windows' clipboard together, owned by the game's window; false when it failed. */
	private static boolean copyWindows(String text, byte[] html) {
		try {
			// The game's window (this thread's): Windows' own call, as Minecraft 26.3 no longer has GLFW.
			if (!User32.I.OpenClipboard(User32.I.GetActiveWindow())) return false;
			try {
				User32.I.EmptyClipboard();
				return User32.I.SetClipboardData(13 /* CF_UNICODETEXT */, global((text + "\0").getBytes(StandardCharsets.UTF_16LE))) != null
					& User32.I.SetClipboardData(User32.I.RegisterClipboardFormatA("HTML Format"), global(html)) != null;
			} finally {
				User32.I.CloseClipboard();
			}
		} catch (Throwable e) { // no JNA or no native access: the text alone, through the game
			ColorViewer.LOG.warn("ColorViewer: no coloured copy", e);
			return false;
		}
	}

	/** The bytes in movable global memory, as the clipboard takes them (it owns them once set). */
	private static Pointer global(byte[] data) {
		Pointer mem = Kernel32.I.GlobalAlloc(0x0002 /* GMEM_MOVEABLE */, data.length);
		Kernel32.I.GlobalLock(mem).write(0, data, 0, data.length);
		Kernel32.I.GlobalUnlock(mem);
		return mem;
	}
}
