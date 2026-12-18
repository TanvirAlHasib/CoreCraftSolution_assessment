package com.stardust.fieldsales.sync;

import android.content.Context;

import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/**
 * Schedules {@link SyncWorker} with {@link NetworkType#CONNECTED} constraints so offline
 * check-ins and orders upload automatically as soon as connectivity returns, or immediately
 * when the rep taps "Sync now".
 */
public class SyncScheduler {
    private static final String UNIQUE_ONE_TIME_SYNC = "field_sales_immediate_sync";
    private static final String UNIQUE_PERIODIC_SYNC = "field_sales_periodic_sync";

    private static Constraints connectedConstraints() {
        return new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
    }

    /**
     * Enqueues a connected one-time sync with exponential backoff.
     *
     * @param replaceExisting {@code true} when triggered manually via "Sync now" so a backed-off
     *                        worker runs immediately; {@code false} after saving offline items.
     */
    public static void enqueueSync(Context context, boolean replaceExisting) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setConstraints(connectedConstraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();

        ExistingWorkPolicy policy = replaceExisting
                ? ExistingWorkPolicy.REPLACE
                : ExistingWorkPolicy.APPEND_OR_REPLACE;

        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(UNIQUE_ONE_TIME_SYNC, policy, request);
    }

    /**
     * Registers a lightweight periodic sync safety net every 15 minutes while connected.
     */
    public static void schedulePeriodicSync(Context context) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                SyncWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(connectedConstraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();

        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniquePeriodicWork(
                        UNIQUE_PERIODIC_SYNC,
                        ExistingPeriodicWorkPolicy.KEEP,
                        request
                );
    }

    public static void cancelAll(Context context) {
        WorkManager wm = WorkManager.getInstance(context.getApplicationContext());
        wm.cancelUniqueWork(UNIQUE_ONE_TIME_SYNC);
        wm.cancelUniqueWork(UNIQUE_PERIODIC_SYNC);
    }
}
