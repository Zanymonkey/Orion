package org.orion.radar;

import android.app.job.JobParameters;
import android.app.job.JobService;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Independent of the hosted radar, widget presence, and editorial alerts. */
public final class FedDirectJob extends JobService {
    private ExecutorService worker;
    private volatile long generation;
    @Override public boolean onStartJob(JobParameters params) {
        if (!FedDirect.enabled(FedDirect.prefs(this).getAll())) return false;
        long run = ++generation;
        worker = Executors.newSingleThreadExecutor();
        worker.execute(() -> {
            try {
                java.util.function.BooleanSupplier current = () -> run == generation && !Thread.currentThread().isInterrupted();
                FedDirect.refresh(FedDirect.prefs(this), () -> FedDirect.fetch(current), Instant::now, current);
            } finally {
                PublicFeedCycle.finish(() -> generation == run, () -> OrionWidget.renderAll(this), () -> jobFinished(params, false));
            }
        });
        worker.shutdown();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params) {
        generation++;
        if (worker != null) worker.shutdownNow();
        return false;
    }
    @Override public void onDestroy() {
        generation++;
        if (worker != null) worker.shutdownNow();
        super.onDestroy();
    }
}
