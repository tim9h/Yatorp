package dev.tim9h.swtor.parser;

import java.nio.file.Path;
import java.time.LocalTime;
import java.util.Objects;

public final class TailCursor {

	public static final int MAX_LINE_BYTES = 64 * 1024;

	public enum Status {
		STARTING,
		WAITING_FOR_DIRECTORY,
		WAITING_FOR_FILE,
		TAILING,
		STOPPED,
		FAILED
	}

	private Path activePath;

	private long byteOffset;

	private final byte[] partialLine = new byte[MAX_LINE_BYTES];

	private int partialLineLength;

	private boolean discardingOversizedLine;

	private LocalTime lastLineTime;

	private volatile Status status = Status.STARTING;

	public TailCursor(Path activePath, long byteOffset) {
		this.activePath = activePath;
		if (byteOffset < 0) {
			throw new IllegalArgumentException("byteOffset must be non-negative");
		}
		this.byteOffset = byteOffset;
	}

	public Path activePath() {
		return activePath;
	}

	public long byteOffset() {
		return byteOffset;
	}

	public LocalTime lastLineTime() {
		return lastLineTime;
	}

	public void lastLineTime(LocalTime lastLineTime) {
		this.lastLineTime = lastLineTime;
	}

	public Status status() {
		return status;
	}

	public void status(Status status) {
		this.status = Objects.requireNonNull(status);
	}

	public void switchTo(Path newPath, long initialOffset) {
		activePath = Objects.requireNonNull(newPath);
		if (initialOffset < 0) {
			throw new IllegalArgumentException("initialOffset must be non-negative");
		}
		byteOffset = initialOffset;
		clearPartialLine();
		lastLineTime = null;
	}

	public void advanceOffset() {
		byteOffset++;
	}

	public void resetAfterTruncation() {
		byteOffset = 0;
		clearPartialLine();
		lastLineTime = null;
	}

	public boolean isDiscardingOversizedLine() {
		return discardingOversizedLine;
	}

	public void startDiscardingOversizedLine() {
		partialLineLength = 0;
		discardingOversizedLine = true;
	}

	public void discardUntilNextDelimiter() {
		partialLineLength = 0;
		discardingOversizedLine = true;
	}

	public void finishDiscardingOversizedLine() {
		discardingOversizedLine = false;
		partialLineLength = 0;
	}

	public int partialLineLength() {
		return partialLineLength;
	}

	public byte partialLineByte(int index) {
		if (index < 0 || index >= partialLineLength) {
			throw new IndexOutOfBoundsException(index);
		}
		return partialLine[index];
	}

	public void appendPartialLineByte(byte value) {
		if (partialLineLength == MAX_LINE_BYTES) {
			throw new IllegalStateException("partial line capacity exceeded");
		}
		partialLine[partialLineLength++] = value;
	}

	public void clearPartialLine() {
		partialLineLength = 0;
		discardingOversizedLine = false;
	}
}
