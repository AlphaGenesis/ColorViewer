package dev.colorviewer;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import dev.colorviewer.core.Catalog;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Locale;
import java.util.function.Supplier;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ColorViewer implements ClientModInitializer {
	static final Logger LOG = LoggerFactory.getLogger("colorviewer");
	static volatile Catalog catalog = Catalog.EMPTY;
	static Config config = new Config();
	/** Screen to open on the next tick: the chat screen closes right after a command runs. */
	private static Supplier<Screen> pending;
	private static boolean testReveal;
	private static String testHex;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

	@Override
	public void onInitializeClient() {
		config = Config.load();
		config.apply();
		Collection.load();
		refresh(false, false);

		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			// The info window on every screen but ours (a profile viewer shows pieces too); the rest in containers.
			if (screen instanceof PanelScreen || screen instanceof RevealScreen) return;
			InfoPanel.reset();
			InfoPanel.compare = false;
			// Over a piece, Tab only compares: it does not also move the screen's focus.
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> {
				if (e.key() != InputConstants.KEY_TAB) return true;
				InfoPanel.compare = true;
				ItemStack over = InfoPanel.hovered(s);
				return over == null || InfoPanel.analysis(over) == null;
			});
			ScreenKeyboardEvents.afterKeyRelease(screen).register((s, e) -> {
				if (e.key() == InputConstants.KEY_TAB) InfoPanel.compare = false;
			});
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, dt) -> {
				if (s instanceof AbstractContainerScreen<?> cs) Highlight.draw(cs, g);
				InfoPanel.draw(s, g, mx, my);
			});
			if (screen instanceof AbstractContainerScreen<?> cs) {
				Reveal.opened(cs);
				Scan.opened(cs);
				ScreenEvents.afterTick(screen).register(s -> {
					Scan.read(cs);
					Profiles.menu(cs);
				});
				ScreenEvents.remove(screen).register(s -> Scan.closed(cs));
			}
			// The info window can be dragged and resized: clicks on it never reach what is under it.
			ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> !InfoPanel.press(e));
			ScreenMouseEvents.allowMouseDrag(screen).register((s, e, dx, dy) -> !InfoPanel.drag(e));
			ScreenMouseEvents.allowMouseRelease(screen).register((s, e) -> !InfoPanel.release());
		});

		// After the other mods' lines, so SeymourAnalyzer's "Hex:" line is there to go under.
		Identifier late = Identifier.fromNamespaceAndPath("colorviewer", "after_others");
		ItemTooltipCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, late);
		ItemTooltipCallback.EVENT.register(late, (stack, context, flag, lines) -> {
			InfoPanel.tooltip(stack);
			Analysis a = InfoPanel.analysis(stack);
			Lines.tooltip(a, lines);
			java.util.List<Component> with = Lines.kind(a, lines, false); // above the hex line when it is there already; else when the tooltip shows
			if (with != lines) {
				lines.clear();
				lines.addAll(with);
			}
		});

		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) Profiles.chat(message);
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			Highlight.waypoints(mc);
			if (pending != null) {
				Supplier<Screen> p = pending;
				pending = null;
				mc.gui.setScreen(p.get());
			}
			if (testReveal && mc.gui.screen() == null) {
				testReveal = false;
				Reveal.test(mc, testHex);
			}
			Reveal.tick(mc);
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> {
			LiteralArgumentBuilder<FabricClientCommandSource> root = ClientCommands.literal("colorviewer")
				.executes(c -> open(HomeScreen::new)) // the ColorViewer menu opens on its home tiles
				.then(ClientCommands.literal("config").executes(c -> open(SettingsScreen::new)))
				.then(ClientCommands.literal("help").executes(c -> open(HelpScreen::new)))
				.then(ClientCommands.literal("sets").executes(c -> open(() -> SetsScreen.categories(SetsScreen.db))))
				.then(ClientCommands.literal("missing").executes(c -> open(BountyScreen::new)))
				.then(ClientCommands.literal("hexpedia").executes(c -> open(HexpediaScreen::new)))
				.then(ClientCommands.literal("locate").then(ClientCommands.argument("hex", StringArgumentType.word()).executes(c -> {
					// One hex (or a 0x0x0x pattern), as Find pieces reads a list: yours lit at once, the others wherever you open them.
					var want = dev.colorviewer.core.ListMatch.parse(StringArgumentType.getString(c, "hex"));
					if (want.isEmpty()) chat(Lines.text("Not a hex: try /cv locate 7D7D7D or /cv locate 0x0x0x.", Lines.WARN));
					else Highlight.find(want);
					return 1;
				})))
				.then(ClientCommands.literal("clear").executes(c -> {
					Highlight.clear();
					chat(Lines.text("Highlight cleared.", Lines.GRAY));
					return 1;
				}))
				.then(ClientCommands.literal("test").then(ClientCommands.literal("reveal").executes(c -> testReveal(null))
					.then(ClientCommands.argument("hex", StringArgumentType.word()).executes(c -> testReveal(StringArgumentType.getString(c, "hex"))))))
				.then(ClientCommands.literal("refresh").executes(c -> {
					refresh(true, true);
					return 1;
				}))
				.then(ClientCommands.literal("scan")
					.then(ClientCommands.literal("start").executes(c -> open(ScanScreen::new)))
					.then(ClientCommands.literal("stop").executes(c -> {
						Scan.stop();
						return 1;
					})));
			// /cv for short: a redirect alone would not run without a sub-command.
			dispatcher.register(ClientCommands.literal("cv").executes(c -> open(HomeScreen::new)).redirect(dispatcher.register(root)));
		});
	}

	/** The chat screen closes right after the command: the reveal shows on the next tick. */
	private static int testReveal(String hex) {
		if (hex != null && !hex.matches("[0-9A-Fa-f]{6}")) {
			chat(Lines.text("Give the colour as 6 hex digits, e.g. /colorviewer test reveal 1C1C1C", Lines.WARN));
			return 0;
		}
		testHex = hex == null ? null : hex.toUpperCase(Locale.ROOT);
		testReveal = true;
		return 1;
	}

	static int open(Supplier<Screen> screen) {
		pending = screen;
		return 1;
	}

	/** Loads the colour list off the main thread (network, else cache). */
	static void refresh(boolean force, boolean tell) {
		String ua = "ColorViewer/" + FabricLoader.getInstance().getModContainer("colorviewer").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("dev");
		Thread t = new Thread(() -> {
			Catalog c = Catalog.load(Config.DIR, HTTP, force, ua);
			catalog = c;
			if (Minecraft.getInstance() != null) Minecraft.getInstance().execute(InfoPanel::invalidate);
			LOG.info("ColorViewer: {} targets, {} sets", c.targets().size(), c.sets().size());
			if (tell) Minecraft.getInstance().execute(() -> chat(c.loaded()
				? Lines.text("Colour list ready: " + c.targets().size() + " colours, " + c.sets().size() + " sets.", Lines.GOOD)
				: Lines.text("Colour list could not be loaded (offline and no cache).", Lines.WARN)));
		}, "ColorViewer catalog");
		t.setDaemon(true);
		t.start();
	}

	static void chat(Component c) {
		Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Lines.text("[ColorViewer] ", 0xFF8C42).append(c));
	}
}
