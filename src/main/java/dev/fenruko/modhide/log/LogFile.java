package dev.fenruko.modhide.log;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.UnaryOperator;

import org.apache.logging.log4j.core.appender.FileManager;
import org.apache.logging.log4j.core.appender.OutputStreamManager;
import org.apache.logging.log4j.core.appender.RandomAccessFileManager;
import org.apache.logging.log4j.core.appender.rolling.RollingFileManager;
import org.jspecify.annotations.Nullable;

/**
 * A log file that Log4j currently has open.
 *
 * <p>The file is modified through Log4j's own handle. Using a second handle would leave Log4j's write position beyond the new
 * end of the file, and the next log line would be preceded by a block of zeros.
 */
record LogFile(OutputStreamManager manager, Path path, FileChannel channel) {
	/** Empty if the manager does not write to a file, but for example to the console. */
	static Optional<LogFile> of(OutputStreamManager manager) throws IOException {
		String name = fileName(manager);
		if (name == null) return Optional.empty();

		for (Class<?> type = manager.getClass(); type != null; type = type.getSuperclass()) {
			for (Field field : type.getDeclaredFields()) {
				if (field.getType() != RandomAccessFile.class && !OutputStream.class.isAssignableFrom(field.getType())) continue;

				try {
					field.setAccessible(true);
					Object handle = field.get(manager);
					if (handle instanceof RandomAccessFile file) return Optional.of(new LogFile(manager, Path.of(name), file.getChannel()));
					if (handle instanceof FileOutputStream file) return Optional.of(new LogFile(manager, Path.of(name), file.getChannel()));
				} catch (IllegalAccessException e) {
					throw new IOException(e);
				}
			}
		}

		throw new IOException("Unsupported log writer " + manager.getClass().getName());
	}

	private static @Nullable String fileName(OutputStreamManager manager) {
		if (manager instanceof RollingFileManager rolling) return rolling.getFileName();
		if (manager instanceof RandomAccessFileManager file) return file.getFileName();
		if (manager instanceof FileManager file) return file.getFileName();
		return null;
	}

	void rewrite(UnaryOperator<String> operation) {
		synchronized (manager) { // blocks all writes
			try {
				manager.flush();
				String content = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
				String changed = operation.apply(content);
				if (changed.equals(content)) return;

				channel.truncate(0);
				channel.position(0);
				ByteBuffer buffer = ByteBuffer.wrap(changed.getBytes(StandardCharsets.UTF_8));
				while (buffer.hasRemaining()) channel.write(buffer);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}
	}
}
