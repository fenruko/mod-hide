package dev.fenruko.modhide.log;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.fenruko.modhide.HideRules;
import dev.fenruko.modhide.ModHide;

/** Removes mentions of hidden mods from log text. Text that cannot be cleaned up convincingly is dropped entirely. */
public final class LogSanitizer {
	/** The start of a log entry in all common layouts: {@code [12:34:56] [Render thread/INFO]: }. */
	private static final Pattern ENTRY_PREFIX = Pattern.compile("(?m)^\\[[^\\]\\r\\n]*\\d\\d:\\d\\d:\\d\\d[^\\]\\r\\n]*\\] (?:\\[[^\\r\\n]*?/[A-Z]+\\])?(?: ?\\([^)\\r\\n]*\\))?:? ?");
	private static final Pattern NON_FABRIC_HEADER = Pattern.compile("Found (\\d+) non-fabric mods?:");
	/** Logged when a mod optionally supports another mod that is not installed. Does not tell which mod, but is a strong hint. */
	private static final String MISSING_MIXIN_TARGET = "Error loading class: ";
	private static final int MAX_WORDS_IN_LIST_ITEM = 4;

	private final HideRules rules;

	public LogSanitizer(HideRules rules) {
		this.rules = rules;
	}

	public boolean matches(@Nullable String text) {
		return rules.text().matches(text);
	}

	/** Cleans the message of one log entry. Returns null if the whole entry has to go. */
	public @Nullable String sanitizeMessage(String message) {
		String modList = ModListText.rewrite(message, rules::hidesMod);
		if (modList != null) return modList;
		if (message.startsWith(MISSING_MIXIN_TARGET) && hidesOtherMods()) return null;
		if (!matches(message)) return message;

		String nonFabricList = sanitizeNonFabricList(message);
		if (nonFabricList != null) return nonFabricList.isEmpty() ? null : nonFabricList;

		List<String> kept = new ArrayList<>();

		for (String line : message.split("\n", -1)) {
			String clean = sanitizeLine(line);

			if (clean != null) {
				kept.add(clean);
			} else if (kept.isEmpty() || !Character.isWhitespace(line.charAt(0))) {
				return null; // the headline or e.g. a "Caused by" is about a hidden mod
			}
		}

		return String.join("\n", kept);
	}

	private boolean hidesOtherMods() {
		return rules.modIds().stream().anyMatch(id -> !id.equals(ModHide.MOD_ID));
	}

	/** Cleans the full content of a log file. */
	public String sanitizeLog(String content) {
		StringBuilder out = new StringBuilder(content.length());
		Matcher prefix = ENTRY_PREFIX.matcher(content);
		boolean found = prefix.find();
		String head = found ? content.substring(0, prefix.start()) : content;
		appendEntry(out, "", head);

		while (found) {
			String prefixText = prefix.group();
			int bodyStart = prefix.end();
			found = prefix.find();
			appendEntry(out, prefixText, content.substring(bodyStart, found ? prefix.start() : content.length()));
		}

		return out.toString();
	}

	private void appendEntry(StringBuilder out, String prefix, String body) {
		if (matches(prefix)) return;
		String end = body.endsWith("\r\n") ? "\r\n" : body.endsWith("\n") ? "\n" : "";
		String clean = sanitizeMessage(body.substring(0, body.length() - end.length()));
		if (clean != null) out.append(prefix).append(clean).append(end);
	}

	private @Nullable String sanitizeNonFabricList(String message) {
		Matcher header = NON_FABRIC_HEADER.matcher(message);
		if (!header.lookingAt()) return null;

		List<String> kept = message.substring(header.end()).lines().filter(line -> !line.isBlank() && !matches(line)).toList();
		if (kept.isEmpty()) return "";
		return "Found " + kept.size() + " non-fabric mod" + (kept.size() != 1 ? "s" : "") + ":\n" + String.join("\n", kept);
	}

	private @Nullable String sanitizeLine(String line) {
		if (!matches(line)) return line;
		String shortened = removeFromLists(line);
		return shortened == null || matches(shortened) ? null : shortened;
	}

	/** Takes hidden mods out of enumerations like {@code Reloading ResourceManager: vanilla, some-mod} or {@code [a, b]}. */
	private @Nullable String removeFromLists(String line) {
		String result = line;

		// Bracketed lists, innermost and last first, so that earlier positions stay valid.
		for (int open = line.length() - 1; open >= 0; open--) {
			if (open >= result.length()) continue;
			char c = result.charAt(open);
			if (c != '[' && c != '{' && c != '(') continue;
			char closing = c == '[' ? ']' : c == '{' ? '}' : ')';
			int close = result.indexOf(closing, open);
			if (close < 0) continue;
			result = removeFromList(result, open + 1, close);
			if (result == null) return null;
		}

		if (!matches(result)) return result;
		int colon = result.lastIndexOf(": ");
		return colon < 0 ? null : removeFromList(result, colon + 2, result.length());
	}

	private @Nullable String removeFromList(String line, int start, int end) {
		List<String> items = List.of(line.substring(start, end).split(", ", -1));
		if (items.size() < 2) return line;
		if (items.stream().anyMatch(item -> item.trim().split("\\s+").length > MAX_WORDS_IN_LIST_ITEM)) return line;

		List<String> kept = items.stream().filter(item -> !matches(item)).toList();
		if (kept.size() == items.size()) return line;
		if (kept.isEmpty()) return null;

		String before = replaceLastNumber(line.substring(0, start), items.size(), kept.size());
		return before + String.join(", ", kept) + line.substring(end);
	}

	/** Keeps texts like {@code Found 3 packs: a, b, c} consistent. */
	private static String replaceLastNumber(String text, int from, int to) {
		Matcher matcher = Pattern.compile("(?<![\\w.])" + from + "(?![\\w.])").matcher(text);
		int position = -1;
		while (matcher.find()) position = matcher.start();
		return position < 0 ? text : text.substring(0, position) + to + text.substring(position + Integer.toString(from).length());
	}
}
