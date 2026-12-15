package org.telegram.messenger;

import android.app.job.JobParameters;
import android.app.job.JobService;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Native JobScheduler background service that periodically checks GitHub Releases
 * for new KronoGram versions (every 12 hours when network is available) and posts
 * a system notification even if the user has not opened the app.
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
        KronoUpdater.runBackgroundUpdateCheck(
                getApplicationContext(),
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
