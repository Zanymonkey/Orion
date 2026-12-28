package org.orion.radar;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/** Reject a cancelled or late body, including a late end-of-stream. */
final class PublicFeedRead extends FilterInputStream {
    private final BooleanSupplier active;
    private final LongSupplier clock;
    private final long deadline;

    PublicFeedRead(InputStream input, BooleanSupplier active, LongSupplier clock, long deadline) {
        super(input);
        this.active = active;
        this.clock = clock;
        this.deadline = deadline;
    }

    static void checkDeadline(BooleanSupplier active, LongSupplier clock, long deadline) throws IOException {
        if (!active.getAsBoolean() || Thread.currentThread().isInterrupted()
                || clock.getAsLong() >= deadline) throw new IOException("Public feed interrupted or late");
    }

    private void check() throws IOException {
        checkDeadline(active, clock, deadline);
    }

    @Override public int read() throws IOException {
        check();
        int result = in.read();
        check();
        if (result < -1 || result > 255) throw new IOException("Invalid public feed byte");
        return result;
    }

    @Override public int read(byte[] b, int off, int len) throws IOException {
        check();
        int result = in.read(b, off, len);
        check();
        if (result < -1 || result > len) throw new IOException("Invalid public feed read length");
        if (len > 0 && result == 0) throw new IOException("Public feed made no progress");
        return result;
    }
}
