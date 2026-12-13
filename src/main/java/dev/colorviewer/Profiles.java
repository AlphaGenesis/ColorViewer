package dev.colorviewer;

import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;

/**
 * Your SkyBlock profiles, as Hypixel names them: the one you play, from its chat line on joining (or switching) or the tab
 * list's "Profile:" line, and all of them from the /profiles menu. The scan saves into one of them.
 */
final class Profiles {
	private static final Pattern PLAYING = Pattern.compile("(?:You are playing on profile|Your profile was changed to): ([A-Za-z0-9]+)");
	private static final Pattern NAMED = Pattern.compile("^Profile: ([A-Za-z0-9]+)");
	/** The profile played now, null until seen. */
	static String current;

	private Profiles() {}

	static void chat(Component message) {
		Matcher m = PLAYING.matcher(plain(message.getString()));
		if (m.find()) current = remember(m.group(1));
	}

	/** Every tick of an open container: in the /profiles menu, each profile's item. */
	static void menu(AbstractContainerScreen<?> screen) {
		if (!screen.getTitle().getString().contains("Profile")) return;
		for (Slot slot : screen.getMenu().slots) {
			Matcher m = NAMED.matcher(plain(slot.getItem().getHoverName().getString()));
			if (m.find()) remember(m.group(1));
		}
	}

	/** The tab list's "Profile: Apple" line, when Hypixel shows it: the profile played. */
	static void tabList() {
		var connection = Minecraft.getInstance().getConnection();
		if (connection == null) return;
		for (PlayerInfo p : connection.getListedOnlinePlayers()) {
			Component name = p.getTabListDisplayName();
			Matcher m = name == null ? null : NAMED.matcher(plain(name.getString()).strip());
			if (m != null && m.find()) current = remember(m.group(1));
		}
	}

	/** Your profiles: those Hypixel showed, and those with a collection. */
	static List<String> all() {
		TreeSet<String> out = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		out.addAll(ColorViewer.config.profiles);
		out.addAll(Collection.profiles());
		return List.copyOf(out);
	}

	private static String remember(String profile) {
		if (Collection.valid(profile) && ColorViewer.config.profiles.add(profile)) ColorViewer.config.save();
		return profile;
	}

	private static String plain(String s) {
		return s.replaceAll("§.", "");
	}
}
