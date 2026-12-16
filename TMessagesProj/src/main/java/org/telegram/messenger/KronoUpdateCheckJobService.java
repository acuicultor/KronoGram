package org.telegram.messenger;

import android.app.job.JobParameters;
import android.app.job.JobService;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Native JobScheduler background service that periodically checks GitHub Releases
 * for new KronoGram versions (configurable, default 6 hours, when network is available)
 * and posts a system notification even if the user has not opened the app.
 */
public class KronoUpdateCheckJobService extends JobService {

    private final AtomicBoolean stopped = new AtomicBoolean(false);

    @Override
    public boolean onStartJob(JobParameters params) {
        stopped.set(false);
        if (KronoConfig.isPlayBuild()) {
            jobFinished(params, false);
            return false;
        }
        final String source = params != null && params.getJobId() == KronoUpdater.UPDATE_CATCHUP_JOB_ID
                ? "job_catchup"
                : "job_periodic";
        KronoUpdater.runBackgroundUpdateCheck(
                getApplicationContext(),
                source,
                stopped,
                needsReschedule -> {
                    try {
                        jobFinished(params, needsReschedule && !stopped.get());
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                }
        );
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        stopped.set(true);
        return true;
    }
}
