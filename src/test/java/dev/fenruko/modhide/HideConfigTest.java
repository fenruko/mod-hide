package dev.fenruko.modhide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HideConfigTest {
	@TempDir
	Path dir;

	@Test
	void hidesItselfByDefault() throws IOException {
		HideConfig config = HideConfig.load(dir.resolve("missing.properties"));
		assertTrue(config.hideSelf && config.hideFromLog && config.hideFromModList && config.hideFromServers);
		assertEquals(Set.of(), config.hiddenMods);
	}

	@Test
	void survivesSavingAndLoading() throws IOException {
		Path file = dir.resolve("config/a.properties");
		HideConfig config = new HideConfig();
		config.hideFromServers = false;
		config.hiddenMods.addAll(Set.of("b-mod", "a_mod"));
		assertTrue(config.setUnlockPhrase(" sésame = open "));
		config.save(file);
		config.save(file);

		HideConfig loaded = HideConfig.load(file);
		assertTrue(loaded.hideSelf);
		assertFalse(loaded.hideFromServers);
		assertEquals(Set.of("a_mod", "b-mod"), loaded.hiddenMods);
		assertEquals("sésame = open", loaded.unlockPhrase);
	}

	@Test
	void toleratesManualEdits() throws IOException {
		Path file = dir.resolve("a.properties");
		Files.writeString(file, "hiddenMods= a , ,b,\nunlockPhrase=x\nhideSelf=maybe\nunknown=1\n");
		HideConfig config = HideConfig.load(file);
		assertEquals(Set.of("a", "b"), config.hiddenMods);
		assertEquals(HideConfig.DEFAULT_PHRASE, config.unlockPhrase);
		assertTrue(config.hideSelf);
	}
}
