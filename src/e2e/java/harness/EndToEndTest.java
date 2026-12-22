package harness;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.blaze3d.platform.InputConstants;
import com.terraformersmc.modmenu.ModMenu;
import com.terraformersmc.modmenu.gui.ModsScreen;
import com.terraformersmc.modmenu.gui.widget.ModListWidget;
import dev.fenruko.modhide.gui.HideScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.MixinEnvironment;

/**
 * Plays through the use of the mod in the real game.
 *
 * <p>Results go to a separate file, because the log filter removes messages about the hidden mods.
 */
public final class EndToEndTest implements FabricClientGameTest {
	private static final Path DIR = FabricLoader.getInstance().getGameDir();
	private static final Path REPORT = DIR.resolve("report.txt");
	private static final Pattern HIDDEN_NAMES = Pattern.compile("(?i)secret[-_ ]?sauce(?![-_ ]?extra)|com[./]example[./]sauce|gravy|pepper|mod[-_ ]?hide");
	/** What the decoy tells a server when it is not hidden. */
	private static final List<String> LEAKS = List.of("secret-sauce:ping", "gravy:drip", "secret-sauce:heat", "secret-sauce:spicy",
			"mod:secret-sauce", "gravy:protocol", "vanilla:secret-sauce:1.2.3", "UNDERSTOOD");

	private ClientGameTestContext context;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		String phase = System.getProperty("modhide.e2e.phase");
		report("=== " + phase);

		try {
			if (!phase.startsWith("compat")) {
				MixinEnvironment.getCurrentEnvironment().audit();
				pass("all mixins apply");
			}

			switch (phase) {
			case "setup" -> setup();
			case "restart" -> restart();
			case "compatVisible" -> compatVisible();
			case "compatHidden" -> compatHidden();
			default -> throw new AssertionError(phase);
			}

			report("PHASE PASSED");
		} catch (Throwable t) {
			StringWriter trace = new StringWriter();
			t.printStackTrace(new PrintWriter(trace));
			report("FAILED " + trace);
			throw t;
		}
	}

	/** First start: nothing is configured, then the user hides a mod. */
	private void setup() {
		String log = log();
		check(!Pattern.compile("(?i)mod[-_ ]?hide").matcher(log).find(), "hides itself from the log without any configuration");
		check(log.contains("- secret-sauce 1.2.3") && log.contains("pepper-lib") && log.contains("CHATTER") && log.contains("ANONYMOUS") && log.contains("ANONYMOUS chatter from a mixin") && log.contains("Error loading class: not/installed"), "control: the decoy is in the log");
		check(!modIds().contains("modhide") && modIds().containsAll(Set.of("secret-sauce", "pepper-lib")), "mod list: only itself is hidden");
		int modsBefore = modIds().size();

		String seen = joinServer("control");
		for (String leak : LEAKS) check(seen.contains(leak), "control: the server sees " + leak);
		check(!seen.contains("modhide"), "the server does not see this mod");

		openSettings();
		context.takeScreenshot("settings");
		search("secret sauce");
		context.takeScreenshot("settings-search");
		clickRowButton(0);
		check(config().equals("secret-sauce"), "clicking the button hides the mod");
		clickRowText(0);
		check(config().isEmpty(), "clicking the row makes it visible again");
		clickRowButton(0);
		check(config().equals("secret-sauce"), "clicking the button hides the mod again");
		context.takeScreenshot("settings-hidden");
		context.clickScreenButton("gui.done");
		context.waitForScreen(ModsScreen.class);
		context.waitTicks(5);
		context.takeScreenshot("mod-list-hidden");
		checkModList();
		check(modIds().size() == modsBefore - 2, "mod count is reduced by the decoy and its library");
		check(findHidden(log()) == null, "the log is cleaned up while the game is running, found: " + findHidden(log()));
		checkLogTree();
		context.setScreen(TitleScreen::new);

		checkHiddenFromServer("after hiding");
		checkSingleplayer();

		// And back again
		openSettings();
		context.clickScreenButton("modhide.showAll");
		context.clickScreenButton("gui.done");
		context.waitForScreen(ModsScreen.class);
		check(modIds().size() == modsBefore, "\"Show all\" brings the mods back");
		context.setScreen(TitleScreen::new);
		check(joinServer("shown again").contains("secret-sauce:ping"), "the server sees the decoy again");

		openSettings();
		search("SECRET-SAUCE-1");
		context.clickScreenButton("modhide.hideAll");
		check(config().equals("secret-sauce"), "\"Hide all\" only affects the search result");
		context.clickScreenButton("gui.done");
		context.setScreen(TitleScreen::new);
	}

	/** Second start: everything has to be hidden from the very beginning. */
	private void restart() {
		context.takeScreenshot("title-screen");
		checkLog("after startup");
		checkLogTree();
		checkModList();
		for (int i = 1; i <= 3; i++) checkHiddenFromServer("join " + i);
		checkLog("after playing");

		// Even Fabric API can be hidden
		openSettings();
		context.clickScreenButton("modhide.hideAll");
		showOnly("gametest"); // the test framework has to be able to talk to the server
		context.clickScreenButton("gui.done");
		context.setScreen(TitleScreen::new);
		String seen = joinServer("everything hidden");
		check(!seen.contains("fabric:") && !seen.contains("c:version") && !seen.contains("secret-sauce") && !seen.contains("vanilla:"), "hiding Fabric API leaves no Fabric channels");
	}

	/** Real mods: shows what they give away, then hides all of them with one click. */
	private void compatVisible() {
		joinServer("real mods, visible");
		openSettings();
		context.clickScreenButton("modhide.hideAll");
		context.takeScreenshot("compat-settings");
		context.clickScreenButton("modhide.showAll");
		for (int row : new int[] {0, 1}) clickRowButton(row);
		check(!config().isEmpty(), "rows can be clicked with real mods: " + config());
		context.clickScreenButton("modhide.hideAll");
		showOnly("gametest"); // the test framework has to be able to talk to the server
		context.clickScreenButton("gui.done");
		context.waitTicks(5);
		context.takeScreenshot("compat-mod-list");
		context.setScreen(TitleScreen::new);
		report("hidden: " + config());
	}

	private void compatHidden() {
		context.takeScreenshot("compat-title-screen");
		// Without joining: the server has these mods as well, and rejects clients that seem to lack Fabric API.
		checkNoRealMods("all hidden, even Fabric API", "");
		openSettings();
		showOnly("fabric-api-");
		context.clickScreenButton("gui.done");
		context.setScreen(TitleScreen::new);
		checkNoRealMods("all hidden except Fabric API", joinServer("all hidden except Fabric API"));
	}

	private void showOnly(String filter) {
		search(filter);
		context.clickScreenButton("modhide.showAll");
	}

	private void checkNoRealMods(String name, String seen) {
		String log = log();
		Set<String> hidden = Set.of(config().split(","));
		StringBuilder leaks = new StringBuilder();

		for (String id : hidden) {
			String displayName = FabricLoader.getInstance().getModContainer(id).orElseThrow().getMetadata().getName();
			Pattern mention = Pattern.compile("(?i)(?<![a-z0-9])(" + Pattern.quote(id) + "|" + Pattern.quote(displayName) + ")(?![a-z0-9])");
			log.lines().filter(line -> mention.matcher(line).find()).limit(5).forEach(line -> leaks.append("\nlog, ").append(id).append(": ").append(line));
			seen.lines().filter(line -> mention.matcher(line).find()).forEach(line -> leaks.append("\nserver, ").append(id).append(": ").append(line));
			if (modIds().contains(id)) leaks.append("\nmod list, ").append(id);
		}

		report("visible: " + modIds());
		check(leaks.isEmpty(), name + ": " + hidden.size() + " real mods are hidden" + leaks);
	}

	private void checkLog(String when) {
		String log = log();
		check(findHidden(log) == null, "log " + when + ": no hidden names, found: " + findHidden(log));
		check(!log.contains("CHATTER") && !log.contains("ANONYMOUS") && !log.contains("not/installed"), "log " + when + ": no lines from the decoy");
		check(log.indexOf('\0') < 0, "log " + when + ": no zeros");
		check(log.lines().count() > 20, "log " + when + ": other lines are kept");
	}

	private void checkLogTree() {
		Matcher tree = Pattern.compile("Loading (\\d+) mods:\\R((?:\\t.*\\R)+)").matcher(log());
		check(tree.find(), "the mod tree is still in the log");
		Set<String> ids = new HashSet<>();
		tree.group(2).lines().forEach(line -> ids.add(line.replaceFirst("^[\\t |\\\\-]+", "").split(" ")[0]));
		check(ids.size() == Integer.parseInt(tree.group(1)), "the count in the log matches the tree: " + tree.group(1) + " = " + ids.size());
		check(ids.containsAll(Set.of("secret-sauce-extra", "condiment-lib", "modmenu", "fabric-api")), "visible mods are still in the tree");
	}

	private void checkModList() {
		Set<String> ids = modIds();
		check(!ids.contains("modhide") && !ids.contains("secret-sauce") && !ids.contains("pepper-lib"), "mod list: hidden mods are gone");
		check(ids.containsAll(Set.of("secret-sauce-extra", "condiment-lib", "modmenu", "fabric-api")), "mod list: visible mods are still there");
	}

	private void checkHiddenFromServer(String name) {
		String seen = joinServer(name);
		String found = findHidden(seen);
		check(found == null && !seen.contains("UNDERSTOOD"), "server view " + name + ": no trace of hidden mods, found: " + found);
		check(seen.contains("not understood"), "server view " + name + ": login query is answered like by a client without the mod");
		check(seen.contains("secret-sauce-extra") && seen.contains("minecraft:brand") && seen.contains("fabric:"), "server view " + name + ": visible mods still register");
	}

	private void checkSingleplayer() {
		ServerView.takeAll();

		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForServerboundPackets();
			check(ServerView.takeAll().contains("secret-sauce:ping"), "hidden mods keep working in singleplayer");
		}
	}

	private String joinServer(String name) {
		ServerView.takeAll();
		Properties properties = new Properties();
		properties.setProperty("online-mode", "false");
		properties.setProperty("sync-chunk-writes", "false");

		try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties)) {
			try (TestDedicatedServerConnection connection = server.connect()) {
				context.waitTicks(20);
				connection.waitForServerboundPackets();
			}
		}

		String seen = ServerView.takeAll();
		report("--- server view: " + name + "\n" + seen + "\n---");
		return seen;
	}

	private void openSettings() {
		context.setScreen(() -> new ModsScreen(new TitleScreen()));
		context.waitTicks(5);
		context.takeScreenshot("mod-list");
		click(context.computeOnClient(client -> center(client.gui.screen().children().stream()
				.filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow())));
		context.getInput().typeChars("modhide");
		context.waitForScreen(HideScreen.class);
		context.waitTicks(2);
		pass("typing the unlock phrase opens the settings");
	}

	private void search(String text) {
		click(context.computeOnClient(client -> center(client.gui.screen().children().stream()
				.filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow())));
		context.getInput().typeChars(text);
		context.waitTicks(3);
	}

	private void clickRowButton(int row) {
		click(context.computeOnClient(client -> center((AbstractWidget) rows(client.gui.screen()).get(row).children().getFirst())));
	}

	private void clickRowText(int row) {
		click(context.computeOnClient(client -> {
			AbstractWidget button = (AbstractWidget) rows(client.gui.screen()).get(row).children().getFirst();
			return new double[] {button.getX() - 60, button.getY() + button.getHeight() / 2.0};
		}));
	}

	private static List<? extends ContainerEventHandler> rows(ContainerEventHandler screen) {
		for (GuiEventListener child : screen.children()) {
			if (child instanceof ContainerObjectSelectionList<?> list && !(child instanceof ModListWidget)) return list.children();
		}

		throw new AssertionError("No list");
	}

	private static double[] center(AbstractWidget widget) {
		return new double[] {widget.getX() + widget.getWidth() / 2.0, widget.getY() + widget.getHeight() / 2.0};
	}

	/** A real click at a position in GUI coordinates. */
	private void click(double[] position) {
		double[] window = context.computeOnClient(client -> new double[] {
				position[0] * client.getWindow().getScreenWidth() / client.getWindow().getGuiScaledWidth(),
				position[1] * client.getWindow().getScreenHeight() / client.getWindow().getGuiScaledHeight()});
		context.getInput().setCursorPos(window[0], window[1]);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	private Set<String> modIds() {
		return context.computeOnClient(client -> Set.copyOf(ModMenu.MODS.keySet()));
	}

	private static String config() {
		Properties properties = new Properties();

		try (var reader = Files.newBufferedReader(DIR.resolve("config/modhide.properties"))) {
			properties.load(reader);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		return properties.getProperty("hiddenMods");
	}

	private static String log() {
		try {
			return Files.readString(DIR.resolve("logs/latest.log"));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static String findHidden(String text) {
		return text.lines().filter(line -> HIDDEN_NAMES.matcher(line).find()).findFirst().orElse(null);
	}

	private static void check(boolean condition, String what) {
		if (!condition) throw new AssertionError(what);
		pass(what.replaceFirst(", found: null$", ""));
	}

	private static void pass(String what) {
		report("ok   " + what);
	}

	private static void report(String line) {
		try {
			Files.writeString(REPORT, line + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
