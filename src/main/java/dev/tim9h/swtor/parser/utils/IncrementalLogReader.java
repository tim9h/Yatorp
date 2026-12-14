package dev.tim9h.swtor.parser.utils;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

import dev.tim9h.swtor.parser.TailCursor;

public final class IncrementalLogReader {

	private static final Charset CHARSET = Charset.forName("windows-1252");

	private static final int READ_BUFFER_SIZE = 8 * 1024;

	public void readAvailable(Path path, TailCursor cursor, Consumer<String> lineConsumer,
			LongConsumer oversizedLineConsumer) throws IOException {
		Objects.requireNonNull(path);
		Objects.requireNonNull(cursor);
		Objects.requireNonNull(lineConsumer);
		Objects.requireNonNull(oversizedLineConsumer);
		if (!cursor.activePath().equals(path)) {
			throw new IllegalArgumentException("Path does not match the active tail cursor");
		}

		try (var channel = FileChannel.open(path, StandardOpenOption.READ)) {
			if (channel.size() < cursor.byteOffset()) {
				cursor.resetAfterTruncation();
			}
			channel.position(cursor.byteOffset());
			var buffer = ByteBuffer.allocate(READ_BUFFER_SIZE);
			while (channel.read(buffer) > 0) {
				buffer.flip();
				while (buffer.hasRemaining()) {
					var value = buffer.get();
					var bytePosition = cursor.byteOffset();
					cursor.advanceOffset();
					if (value == '\n') {
						if (cursor.isDiscardingOversizedLine()) {
							cursor.finishDiscardingOversizedLine();
						} else {
							emitLine(cursor, lineConsumer);
						}
					} else if (!cursor.isDiscardingOversizedLine()) {
						if (cursor.partialLineLength() == TailCursor.MAX_LINE_BYTES) {
							cursor.startDiscardingOversizedLine();
							oversizedLineConsumer.accept(bytePosition);
						} else {
							cursor.appendPartialLineByte(value);
						}
					}
				}
				buffer.clear();
			}
		}
	}

	private void emitLine(TailCursor cursor, Consumer<String> lineConsumer) {
		var lineLength = cursor.partialLineLength();
		if (lineLength > 0 && cursor.partialLineByte(lineLength - 1) == '\r') {
			lineLength--;
		}
		var lineBytes = new byte[lineLength];
		for (var index = 0; index < lineLength; index++) {
			lineBytes[index] = cursor.partialLineByte(index);
		}
		cursor.clearPartialLine();
		lineConsumer.accept(new String(lineBytes, CHARSET));
	}
}
