package com.stardust.fieldsales.util;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shared application-wide executors for keeping Room database and network I/O off the main thread.
 */
public class AppExecutors {
    /** Single-thread executor serializing local Room writes cleanly. */
    public static final ExecutorService DB = Executors.newSingleThreadExecutor();

    /** Pool for Firebase / network operations initiated outside WorkManager. */
    public static final ExecutorService IO = Executors.newFixedThreadPool(3);

    /** Main-thread handler for delivering async callbacks back to UI components. */
    public static final Handler MAIN = new Handler(Looper.getMainLooper());
}
