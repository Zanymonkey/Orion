package org.orion.radar;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Schedule the same deduplicated fetch used by the app and widget. */
public final class PublicAlertRefresh extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        if (params != null && params.getJobId() == RadarWatch.JOB) {
            if (RadarWatch.restore(this)) OrionWidget.requestRefresh(this);
        } else if (LocalAlertNotifications.enabled(this)) OrionWidget.requestRefresh(this);
        return false;
    }
    @Override public boolean onStopJob(JobParameters params) { return false; }
}
