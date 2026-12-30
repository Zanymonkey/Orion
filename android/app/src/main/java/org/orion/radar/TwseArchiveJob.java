package org.orion.radar;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;
import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

/** Independent opt-in collection; no editorial feed, no private network payload. */
public final class TwseArchiveJob extends JobService {
    private ExecutorService worker;
    private volatile long generation;

    @Override public boolean onStartJob(JobParameters params) {
        if (!TwseArchiveRefresh.enabled(this)) return false;
        final long run = ++generation;
        worker = Executors.newSingleThreadExecutor();
        worker.execute(() -> {
            try {
                collect(this, TwseQuoteActivity::fetch, Clock.systemUTC(),
                        () -> generation == run && !Thread.currentThread().isInterrupted());
            } finally {
                // A stopped job must not claim completion for a newer invocation.
                try {
                    PublicFeedCycle.finish(() -> generation == run,
                            () -> OrionWidget.renderAll(this), () -> jobFinished(params, false));
                } catch (RuntimeException unavailable) {
                    android.util.Log.w("ORION", "Local archive completion failed");
                }
            }
        });
        worker.shutdown();
        return true;
    }

    static void collect(Context context, TwseQuoteActivity.QuoteReader reader, Clock clock,
                        BooleanSupplier active) {
        TwseArchiveRefresh.refresh(context, reader, clock, active);
    }

    @Override public boolean onStopJob(JobParameters params) {
        generation++;
        if (worker != null) worker.shutdownNow();
        return false; // Next periodic opportunity, never an extra retry of a reserved session.
    }

    @Override public void onDestroy() {
        generation++;
        if (worker != null) worker.shutdownNow();
        super.onDestroy();
    }
}
