package dev.fenruko.modhide.log;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * Rewrites the "Loading N mods" tree that Fabric Loader prints, so that it reads as if the hidden mods were never there:
 * bundled mods go with their parent, the count is corrected and the branches are redrawn.
 */
final class ModListText {
	private static final Pattern HEADER = Pattern.compile("Loading (\\d+) mods?:(\\r?\\n)");
	private static final Pattern NODE = Pattern.compile("\\t(?:-|((?:   \\| |     )*)   (?:\\|--|\\\\--)) (\\S+)([^\\r\\n]*)");
	private static final int INDENT_WIDTH = 5;

	private ModListText() { }

	private static final class Node {
		final int level;
		final String id;
		final String version;
		final List<Node> children = new ArrayList<>();

		Node(int level, String id, String version) {
			this.level = level;
			this.id = id;
			this.version = version;
		}
	}

	/** Returns null if the text is not a mod list. */
	static @Nullable String rewrite(String text, Predicate<String> hidden) {
		Matcher header = HEADER.matcher(text);
		if (!header.lookingAt()) return null;

		Node root = new Node(-1, "", "");
		List<Node> path = new ArrayList<>(List.of(root));
		Set<String> idsBefore = new HashSet<>();
		Matcher line = NODE.matcher(text);
		int end = header.end();

		while (line.region(end, text.length()).lookingAt()) {
			int level = line.group(1) == null ? 0 : line.group(1).length() / INDENT_WIDTH + 1;
			if (level > path.size() - 1) break; // not a tree printed by Fabric Loader

			Node node = new Node(level, line.group(2), line.group(3));
			path.subList(level + 1, path.size()).clear();
			path.get(level).children.add(node);
			path.add(node);
			idsBefore.add(node.id);

			end = line.end();
			if (end < text.length() && text.charAt(end) == '\n') end++;
			else break;
		}

		prune(root, hidden);
		Set<String> idsAfter = new HashSet<>();
		StringBuilder out = new StringBuilder();
		print(root, new ArrayList<>(), out, idsAfter);

		int count = Integer.parseInt(header.group(1)) - (idsBefore.size() - idsAfter.size());
		boolean endsWithNewline = end > 0 && text.charAt(end - 1) == '\n';
		if (!endsWithNewline && !out.isEmpty()) out.setLength(out.length() - 1);
		return "Loading " + count + " mod" + (count != 1 ? "s" : "") + ":" + header.group(2) + out + text.substring(end);
	}

	private static void prune(Node node, Predicate<String> hidden) {
		node.children.removeIf(child -> hidden.test(child.id));
		node.children.forEach(child -> prune(child, hidden));
	}

	private static void print(Node node, List<Boolean> lastAtLevel, StringBuilder out, Set<String> ids) {
		for (int i = 0; i < node.children.size(); i++) {
			Node child = node.children.get(i);
			boolean last = i == node.children.size() - 1;
			ids.add(child.id);
			out.append('\t');

			if (child.level == 0) {
				out.append('-');
			} else {
				for (int level = 1; level < child.level; level++) out.append(lastAtLevel.get(level) ? "     " : "   | ");
				out.append(last ? "   \\--" : "   |--");
			}

			out.append(' ').append(child.id).append(child.version).append('\n');
			lastAtLevel.add(last);
			print(child, lastAtLevel, out, ids);
			lastAtLevel.removeLast();
		}
	}
}
