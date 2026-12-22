package dev.fenruko.modhide.log;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.apache.logging.log4j.core.filter.Filterable;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.message.SimpleMessage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

import dev.fenruko.modhide.HideRules;
import dev.fenruko.modhide.ModHide;

/** Sits in front of an appender and only lets events through that do not give away hidden mods. */
final class GuardedAppender extends AbstractAppender {
	private static final StackWalker STACK_WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
	/** Classes between the code that wants to log something and this appender. */
	private static final List<String> LOGGING_CLASSES = List.of("org.apache.logging.", "org.slf4j.", "org.apache.commons.logging.",
			"java.", "jdk.", "sun.", "com.mojang.logging.", "net.fabricmc.loader.impl.util.log.", "net.minecraft.server.LoggedPrintStream",
			"net.minecraft.server.DebugLoggedPrintStream", "dev.fenruko.modhide.log.");

	/** Method name to mixin class, for the methods that mods have added to a class of the game. */
	private static final ClassValue<Map<String, String>> MERGED_METHODS = new ClassValue<>() {
		@Override
		protected Map<String, String> computeValue(Class<?> type) {
			Map<String, String> mixins = new HashMap<>();

			try {
				for (Method method : type.getDeclaredMethods()) {
					MixinMerged merged = method.getAnnotation(MixinMerged.class);
					if (merged != null) mixins.put(method.getName(), merged.mixin().replace('/', '.'));
				}
			} catch (LinkageError e) {
				// refers to classes that are not there, so its methods cannot be listed
			}

			return mixins;
		}
	};

	private final Appender delegate;

	GuardedAppender(Appender delegate) {
		super(delegate.getName(), null, delegate.getLayout(), delegate.ignoreExceptions(), Property.EMPTY_ARRAY);
		this.delegate = delegate;
	}

	@Override
	public void append(LogEvent event) {
		if (delegate instanceof Filterable filterable && filterable.isFiltered(event)) return;

		LogEvent clean;

		try {
			clean = sanitize(event, ModHide.rules());
		} catch (RuntimeException e) {
			ModHide.reportProblem("log filter", e);
			return; // rather lose a line than leak one
		}

		if (clean != null) delegate.append(clean);
	}

	private static @Nullable LogEvent sanitize(LogEvent event, HideRules rules) {
		if (!rules.log()) return event;

		LogSanitizer sanitizer = new LogSanitizer(rules);
		if (sanitizer.matches(event.getLoggerName()) || sanitizer.matches(event.getThreadName())) return null;
		if (isLoggedByHiddenMod(rules)) return null;

		String message = event.getMessage().getFormattedMessage();
		String cleanMessage = message == null ? "" : sanitizer.sanitizeMessage(message);
		if (cleanMessage == null) return null;

		Throwable thrown = event.getThrown();
		String trace = thrown == null ? null : print(thrown);
		boolean cleanTrace = trace == null || !sanitizer.matches(trace);
		if (cleanTrace && cleanMessage.equals(message)) return event;

		Log4jLogEvent.Builder builder = new Log4jLogEvent.Builder(event);

		if (!cleanTrace) {
			trace = sanitizer.sanitizeMessage(trace);
			if (trace == null) return null;
			cleanMessage += "\n" + trace;
			builder.setThrown(null);
		}

		return builder.setMessage(new SimpleMessage(cleanMessage)).build();
	}

	/** Catches messages that do not mention the mod, from loggers that are not named after it. */
	private static boolean isLoggedByHiddenMod(HideRules rules) {
		return STACK_WALKER.walk(frames -> frames
				.filter(frame -> LOGGING_CLASSES.stream().noneMatch(frame.getClassName()::startsWith))
				.findFirst()).filter(frame -> isHiddenCode(frame, rules)).isPresent();
	}

	private static boolean isHiddenCode(StackWalker.StackFrame frame, HideRules rules) {
		if (rules.hidesClass(frame.getDeclaringClass())) return true;
		if (!frame.getClassName().startsWith("net.minecraft.") && !frame.getClassName().startsWith("com.mojang.")) return false;

		String mixin = MERGED_METHODS.get(frame.getDeclaringClass()).get(frame.getMethodName());
		return mixin != null && rules.packages().contains(mixin.substring(0, Math.max(0, mixin.lastIndexOf('.'))));
	}

	private static String print(Throwable thrown) {
		StringWriter writer = new StringWriter();
		thrown.printStackTrace(new PrintWriter(writer));
		return writer.toString().replace("\r\n", "\n").stripTrailing();
	}
}
