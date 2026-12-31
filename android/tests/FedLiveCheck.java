package org.orion.radar;

import java.io.InputStream;
import java.net.URL;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import javax.net.ssl.HttpsURLConnection;

/** One direct public HTTPS read, no credentials, no content output or retention.
 * Host-side source compatibility check; not a substitute for Android runtime tests. */
public final class FedLiveCheck {
    public static void main(String[] args) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection) new URL(FedRss.URL).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setUseCaches(false);
        c.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml");
        LongSupplier clock = () -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
        long deadline = clock.getAsLong() + 15000;
        try {
            PublicFeedRead.checkDeadline(() -> true, clock, deadline);
            int status = c.getResponseCode();
            if (status != 200) throw new IllegalStateException("Fed HTTP " + status);
            PublicFeedRead.checkDeadline(() -> true, clock, deadline);
            try (InputStream input = new PublicFeedRead(c.getInputStream(), () -> true, clock, deadline)) {
                var rows = FedRss.parse(input, Instant.now());
                PublicFeedRead.checkDeadline(() -> true, clock, deadline);
                if (rows.isEmpty()) throw new IllegalStateException("No validated items");
                System.out.println("Fed HTTPS 200; production parser accepted live RSS; item count=" + rows.size());
            }
        } finally {
            c.disconnect();
        }
    }
}
