package dev.fenruko.modhide.log;

import java.io.IOException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractOutputStreamAppender;
import org.apache.logging.log4j.core.config.AppenderRef;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.impl.Log4jContextFactory;

import dev.fenruko.modhide.HideRules;
import dev.fenruko.modhide.ModHide;

/** Installs the log filter and cleans up what was logged before it was in place. */
public final class LogGuard {
	private static final String AREA = "log";
	private static final Set<LoggerContext> LISTENING = Collections.newSetFromMap(new IdentityHashMap<>());

	private LogGuard() { }

	/** Puts a {@link GuardedAppender} in front of every appender. */
	public static synchronized void install() {
		Set<LoggerContext> contexts = contexts();
		if (contexts.isEmpty()) ModHide.reportProblem(AREA, new IllegalStateException("Log4j is not in use"));

		for (LoggerContext context : contexts) {
			guard(context.getConfiguration());

			if (LISTENING.add(context)) {
				context.addPropertyChangeListener(event -> {
					if (LoggerContext.PROPERTY_CONFIG.equals(event.getPropertyName())) install();
				});
			}
		}
	}

	/** Rewrites the current log files according to the current rules. */
	public static synchronized void scrubFiles() {
		HideRules rules = ModHide.rules();
		if (!rules.log()) return;
		LogSanitizer sanitizer = new LogSanitizer(rules);

		for (LoggerContext context : contexts()) {
			for (Appender appender : context.getConfiguration().getAppenders().values()) {
				if (!(appender instanceof AbstractOutputStreamAppender<?> fileAppender)) continue;

				try {
					LogFile.of(fileAppender.getManager()).ifPresent(file -> file.rewrite(sanitizer::sanitizeLog));
				} catch (IOException | RuntimeException e) {
					ModHide.reportProblem(AREA, e);
				}
			}
		}
	}

	private static Set<LoggerContext> contexts() {
		Set<LoggerContext> contexts = new LinkedHashSet<>();
		if (LogManager.getContext(false) instanceof LoggerContext context) contexts.add(context);
		if (LogManager.getFactory() instanceof Log4jContextFactory factory) contexts.addAll(factory.getSelector().getLoggerContexts());
		return contexts;
	}

	private static void guard(Configuration configuration) {
		Set<LoggerConfig> loggers = new LinkedHashSet<>(configuration.getLoggers().values());
		loggers.add(configuration.getRootLogger());
		Map<Appender, GuardedAppender> guards = new IdentityHashMap<>();

		for (LoggerConfig logger : loggers) {
			for (Appender appender : Set.copyOf(logger.getAppenders().values())) {
				if (appender instanceof GuardedAppender) continue;

				GuardedAppender guarded = guards.computeIfAbsent(appender, GuardedAppender::new);
				guarded.start();
				AppenderRef reference = logger.getAppenderRefs().stream().filter(ref -> ref.getRef().equals(appender.getName())).findFirst().orElse(null);
				logger.removeAppender(appender.getName());
				logger.addAppender(guarded, reference == null ? null : reference.getLevel(), reference == null ? null : reference.getFilter());
			}
		}
	}
}
