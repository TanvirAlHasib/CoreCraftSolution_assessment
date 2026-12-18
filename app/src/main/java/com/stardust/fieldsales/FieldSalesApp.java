package com.stardust.fieldsales;

import android.app.Application;

import com.google.firebase.FirebaseApp;
import com.stardust.fieldsales.data.local.SessionManager;
import com.stardust.fieldsales.sync.NetworkMonitor;
import com.stardust.fieldsales.sync.SyncScheduler;
import com.stardust.fieldsales.util.NotificationHelper;

/**
 * Application entry point that initializes Firebase (when google-services.json is present),
 * registers notification channels, and enables instant reconnect sync for Reps.
 */
public class FieldSalesApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this);
        }

        NotificationHelper.ensureChannels(this);
        NetworkMonitor.register(this);

        SessionManager session = new SessionManager(this);
        if (session.isLoggedIn() && session.isRep()) {
            SyncScheduler.schedulePeriodicSync(this);
        }
    }
}
