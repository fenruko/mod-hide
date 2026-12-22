package dev.fenruko.modhide;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

/**
 * Finds mentions of hidden mods in free text.
 *
 * <p>Names match regardless of case and separators ({@code my-mod}, {@code My Mod}, {@code MyModClient}), but only as whole
 * words. A mention that is part of the longer name of a visible mod ({@code sodium} in {@code sodium-extra}) is not a match.
 */
public final class TextMatcher {
	private static final int MIN_NAME_LENGTH = 3;
	private static final int MIN_CAMEL_CASE_LENGTH = 4;
	private static final String WORD_START = "(?<![A-Za-z0-9])";
	private static final String WORD_END = "(?![A-Za-z0-9])";
	private static final String CAMEL_START = "(?:" + WORD_START + "|(?-i:(?<=[a-z0-9])(?=[A-Z])))";
	private static final String CAMEL_END = "(?-i:(?![a-z0-9]))";
	/** Dotted or slashed names, such as classes in stack traces. */
	private static final Pattern QUALIFIED_NAME = Pattern.compile("[A-Za-z_]\\w*(?:[./][A-Za-z_]\\w*)+");
	/** Names that would match lines unrelated to any mod. */
	private static final Set<String> TOO_GENERIC = Set.of("minecraft", "java", "fabric", "fabricloader", "mixin");

	private final @Nullable Pattern hidden;
	private final @Nullable Pattern visible;
	private final Set<String> packages;

	public TextMatcher(Collection<String> names, Collection<String> files, Collection<String> packages, Collection<String> visibleNames) {
		Stream<String> namePatterns = names.stream().map(TextMatcher::namePattern);
		Stream<String> filePatterns = files.stream().map(file -> WORD_START + Pattern.quote(file) + WORD_END);
		this.hidden = anyOf(Stream.concat(namePatterns, filePatterns));
		this.packages = Set.copyOf(packages);

		Pattern hidden = this.hidden;
		this.visible = hidden == null ? null : anyOf(visibleNames.stream().filter(name -> hidden.matcher(name).find()).map(TextMatcher::namePattern));
	}

	public boolean matches(@Nullable String text) {
		return text != null && !text.isEmpty() && (matchesName(text) || matchesPackage(text));
	}

	private boolean matchesName(String text) {
		if (hidden == null) return false;
		Matcher matcher = hidden.matcher(text);
		if (!matcher.find()) return false;
		if (visible == null) return true;

		List<int[]> visibleSpans = new ArrayList<>();
		Matcher visibleMatcher = visible.matcher(text);
		for (int from = 0; from <= text.length() && visibleMatcher.find(from); from = visibleMatcher.start() + 1) {
			visibleSpans.add(new int[] {visibleMatcher.start(), visibleMatcher.end()});
		}

		do {
			int start = matcher.start();
			int end = matcher.end();
			boolean partOfVisibleName = visibleSpans.stream().anyMatch(span -> span[0] <= start && span[1] >= end && span[1] - span[0] > end - start);
			if (!partOfVisibleName) return true;
		} while (matcher.start() < text.length() && matcher.find(matcher.start() + 1));

		return false;
	}

	private boolean matchesPackage(String text) {
		if (packages.isEmpty()) return false;
		Matcher matcher = QUALIFIED_NAME.matcher(text);

		while (matcher.find()) {
			String name = matcher.group().replace('/', '.');

			for (int end = name.length(); end > 0; end = name.lastIndexOf('.', end - 1)) {
				if (packages.contains(name.substring(0, end))) return true;
			}
		}

		return false;
	}

	private static @Nullable String namePattern(String name) {
		List<String> words = Stream.of(name.split("[^\\p{L}\\p{N}]+")).filter(word -> !word.isEmpty()).toList();
		int length = words.stream().mapToInt(String::length).sum();
		if (length < MIN_NAME_LENGTH || TOO_GENERIC.contains(String.join("", words).toLowerCase(java.util.Locale.ROOT))) return null;

		boolean camelCase = length >= MIN_CAMEL_CASE_LENGTH;
		return words.stream().map(Pattern::quote).collect(Collectors.joining("[^\\p{L}\\p{N}\\n]{0,3}",
				camelCase ? CAMEL_START : WORD_START, camelCase ? CAMEL_END : WORD_END));
	}

	private static @Nullable Pattern anyOf(Stream<@Nullable String> patterns) {
		Set<String> alternatives = patterns.filter(java.util.Objects::nonNull)
				.sorted(Comparator.comparingInt(String::length).reversed()) // prefer the longest alternative
				.collect(Collectors.toCollection(LinkedHashSet::new));
		return alternatives.isEmpty() ? null : Pattern.compile(String.join("|", alternatives), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	}
}
