package dev.fenruko.modhide;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TextMatcherTest {
	private static final TextMatcher MATCHER = new TextMatcher(List.of("sodium", "my-cool-mod", "My Cool Mod", "ab"),
			List.of("thing-1.2.jar", "cool.mixins.json"), List.of("com.example.cool"), List.of("sodium-extra", "Sodium Extra", "minecraft", "abc"));

	@ParameterizedTest
	@ValueSource(strings = {"sodium", "Loaded Sodium!", "(sodium)", "sodium:channel", "SodiumClientMod", "initSodium", "my_cool_mod", "MyCoolMod",
			"MYCOOLMOD", "mycoolmod.json", "thing-1.2.jar", "/mods/thing-1.2.jar", "cool.mixins.json:FooMixin", "at com.example.cool.Main.run(Main.java:3)",
			"com/example/cool/Main", "knot//com.example.cool.Main", "sodium-extra needs sodium", "sodium sodium-extra", "- sodium 0.6.0"})
	void matches(String text) {
		assertEquals(true, MATCHER.matches(text));
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "sodiumlike", "psodium", "sodium-extra", "Sodium Extra 1.0", "sodium_extra:x", "SodiumExtraClient", "my cool", "ab abc",
			"com.example.other.Main", "com.example", "com.example.cooler.Main", "thing-1.2xjar", "minecraft"})
	void doesNotMatch(String text) {
		assertEquals(false, MATCHER.matches(text));
	}
}
