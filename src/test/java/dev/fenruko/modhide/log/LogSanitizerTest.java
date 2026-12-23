package dev.fenruko.modhide.log;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.fenruko.modhide.HideRules;
import dev.fenruko.modhide.TextMatcher;

class LogSanitizerTest {
	private static final LogSanitizer SANITIZER = new LogSanitizer(new HideRules(true, true, true, Set.of("secret"), Set.of("secret"), Set.of(),
			Set.of("com.example.secret"), new TextMatcher(Set.of("secret"), Set.of("secret-1.0.jar"), Set.of("com.example.secret"), Set.of("secret-extra"))));

	private static void check(String expected, String message) {
		assertEquals(expected, SANITIZER.sanitizeMessage(message));
	}

	@Test
	void keepsUnrelatedMessages() {
		check("Setting user: Player", "Setting user: Player");
		check("a\n\n\tb", "a\n\n\tb");
		check("", "");
		check("Loaded secret-extra", "Loaded secret-extra");
	}

	@Test
	void dropsMentions() {
		assertNull(SANITIZER.sanitizeMessage("Secret is ready"));
		assertNull(SANITIZER.sanitizeMessage("Loading secret-1.0.jar"));
		assertNull(SANITIZER.sanitizeMessage("Error loading class: other/mod/Thing (java.lang.ClassNotFoundException: other/mod/Thing)"));
	}

	@Test
	void shortensEnumerations() {
		check("Reloading ResourceManager: vanilla, other", "Reloading ResourceManager: vanilla, secret, other");
		check("Reloading ResourceManager: vanilla", "Reloading ResourceManager: vanilla, secret");
		check("Found 2 packs: [a, b] in 3 ms", "Found 3 packs: [a, secret, b] in 3 ms");
		check("[a, b] and [c, d]", "[a, secret, b] and [c, secret, d]");
		check("{a=1, b=2}", "{a=1, secret=5, b=2}");
		assertNull(SANITIZER.sanitizeMessage("Mods: secret"));
		assertNull(SANITIZER.sanitizeMessage("Reloading: vanilla, other (requested by secret mod for good reasons)"));
	}

	@Test
	void cleansStackTraces() {
		check("java.lang.Error: x\n\tat net.minecraft.A.a(A.java:1)\n\tat net.minecraft.B.b(B.java:2)",
				"java.lang.Error: x\n\tat net.minecraft.A.a(A.java:1)\n\tat com.example.secret.Main.b(Main.java:2)\n\tat net.minecraft.B.b(B.java:2)");
		assertNull(SANITIZER.sanitizeMessage("java.lang.Error: x\n\tat a.A.a(A.java:1)\nCaused by: com.example.secret.SomeException: y"));
	}

	@Test
	void cleansNonFabricMods() {
		check("Found 1 non-fabric mod:\n\t- other.jar", "Found 2 non-fabric mods:\n\t- secret-1.0.jar\n\t- other.jar");
		assertNull(SANITIZER.sanitizeMessage("Found 1 non-fabric mod:\n\t- secret-1.0.jar"));
	}

	@Test
	void cleansFiles() {
		assertEquals("[12:00:00] [main/INFO]: Loading 1 mod:\n\t- other 1\n[12:00:02] [Render thread/WARN]: bye\n",
				SANITIZER.sanitizeLog("[12:00:00] [main/INFO]: Loading 2 mods:\n\t- other 1\n\t- secret 2\n[12:00:01] [Secret worker/INFO]: hi\nmore\n[12:00:02] [Render thread/WARN]: bye\n"));
		assertEquals("[24Dec2026 12:00:02.123] [main/INFO] (Minecraft) bye\r\n",
				SANITIZER.sanitizeLog("[24Dec2026 12:00:01.123] [main/INFO] (secret) hi\r\n[24Dec2026 12:00:02.123] [main/INFO] (Minecraft) bye\r\n"));
		assertEquals("", SANITIZER.sanitizeLog(""));
	}

	@Test
	void randomLogs() {
		String[] clean = {"Setting user: Player", "Reloading: vanilla, fabric", "java.lang.Error: x\n\tat a.A.a(A.java:1)\nCaused by: b.C: y", "", "[CHAT] <A> [12:00] hi", "secret-extra loaded", "ünïcödé ✓"};
		String[] dirty = {"secret loaded", "Error\ncom.example.secret.Main broke", "hi SecretMod", "secret:channel failed\n\tat a.A.a(A.java:1)"};
		Random random = new Random(1);

		for (int run = 0; run < 2000; run++) {
			String newline = random.nextBoolean() ? "\n" : "\r\n";
			StringBuilder log = new StringBuilder();
			StringBuilder expected = new StringBuilder();

			for (int i = random.nextInt(30); i > 0; i--) {
				boolean hidden = random.nextInt(3) == 0;
				String[] messages = hidden ? dirty : clean;
				String entry = "[%02d:%02d:%02d] [main/INFO]: %s%s".formatted(random.nextInt(24), random.nextInt(60), random.nextInt(60), messages[random.nextInt(messages.length)], newline);
				log.append(entry);
				if (!hidden) expected.append(entry);
			}

			String result = SANITIZER.sanitizeLog(log.toString());
			assertEquals(expected.toString(), result);
			assertEquals(result, SANITIZER.sanitizeLog(result));
		}
	}

	// ---- mod list

	private record Mod(String id, List<Mod> children) { }

	/** Same algorithm as FabricLoaderImpl.dumpModList0. */
	private static void dump(Mod mod, StringBuilder log, int nestLevel, boolean[] lastItemOfNestLevel) {
		if (log.length() > 0) log.append('\n');
		for (int depth = 0; depth < nestLevel; depth++) log.append(depth == 0 ? "\t" : lastItemOfNestLevel[depth] ? "     " : "   | ");
		log.append(nestLevel == 0 ? "\t" : "  ").append(nestLevel == 0 ? "-" : lastItemOfNestLevel[nestLevel] ? " \\--" : " |--");
		log.append(' ').append(mod.id).append(" 1.0+x y");

		for (int i = 0; i < mod.children.size(); i++) {
			lastItemOfNestLevel[nestLevel + 1] = i == mod.children.size() - 1;
			dump(mod.children.get(i), log, nestLevel + 1, lastItemOfNestLevel);
			lastItemOfNestLevel[nestLevel + 1] = false;
		}
	}

	private static String dumpAll(List<Mod> mods) {
		StringBuilder tree = new StringBuilder();
		for (Mod mod : mods) dump(mod, tree, 0, new boolean[20]);
		int count = count(mods);
		return "Loading " + count + " mod" + (count != 1 ? "s" : "") + ":\n" + tree;
	}

	private static int count(List<Mod> mods) {
		return mods.stream().mapToInt(mod -> 1 + count(mod.children)).sum();
	}

	private static List<Mod> randomMods(Random random, int depth, int[] nextId) {
		List<Mod> mods = new ArrayList<>();
		for (int i = random.nextInt(depth == 0 ? 8 : 4); i > 0; i--) {
			String id = (random.nextInt(4) == 0 ? "hidden-" : "mod-") + nextId[0]++;
			mods.add(new Mod(id, depth < 4 ? randomMods(random, depth + 1, nextId) : List.of()));
		}
		return mods;
	}

	private static List<Mod> withoutHidden(List<Mod> mods) {
		return mods.stream().filter(mod -> !mod.id.startsWith("hidden-")).map(mod -> new Mod(mod.id, withoutHidden(mod.children))).toList();
	}

	@Test
	void modListLooksLikeFabricLoaderPrintedItWithoutHiddenMods() {
		Random random = new Random(2);

		for (int run = 0; run < 5000; run++) {
			List<Mod> mods = randomMods(random, 0, new int[1]);
			String result = ModListText.rewrite(dumpAll(mods), id -> id.startsWith("hidden-"));
			assertEquals(dumpAll(withoutHidden(mods)), result);
			assertFalse(result.contains("hidden-"));
		}
	}
}
