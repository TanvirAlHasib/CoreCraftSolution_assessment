package com.stardust.fieldsales.sync;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;

import androidx.annotation.NonNull;

import com.stardust.fieldsales.data.local.SessionManager;

/**
 * Listens for device network restoration via {@link ConnectivityManager} so that as soon as
 * connectivity returns after an offline period, {@link SyncScheduler} immediately triggers
 * {@link SyncWorker} to push pending work and pull any Manager product/price updates.
 */
public class NetworkMonitor {

    private static final String TAG = "FieldSalesNetwork";
    private static final long DEBOUNCE_MS = 3_000L;

    private static volatile boolean registered = false;
    private static volatile long lastTriggerMs = 0L;

    public static synchronized void register(Context context) {
        if (registered) return;
        Context appContext = context.getApplicationContext();
        ConnectivityManager cm =
                (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return;

        try {
            cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                    if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        return;
                    }
                    SessionManager session = new SessionManager(appContext);
                    if (!session.isLoggedIn() || !session.isRep()) {
                        return;
                    }
                    long now = System.currentTimeMillis();
                    if (now - lastTriggerMs < DEBOUNCE_MS) {
                        return;
                    }
                    lastTriggerMs = now;
                    Log.d(TAG, "Network restored for Rep; triggering immediate SyncWorker.");
                    SyncScheduler.enqueueSync(appContext, true);
                }
            });
            registered = true;
        } catch (Exception e) {
            Log.w(TAG, "Failed to register network callback: " + e.getMessage());
        }
    }
}
