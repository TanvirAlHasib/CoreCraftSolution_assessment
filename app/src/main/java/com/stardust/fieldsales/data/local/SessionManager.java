package com.stardust.fieldsales.data.local;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persists the authenticated user's profile and role locally so the rep can reopen the app
 * and continue working offline after their initial online login and data download.
 */
public class SessionManager {
    public static final String ROLE_REP = "REP";
    public static final String ROLE_MANAGER = "MANAGER";

    private static final String PREFS_NAME = "fieldsales_session";
    private static final String KEY_UID = "uid";
    private static final String KEY_NAME = "name";
    private static final String KEY_EMAIL = "email";
    private static final String KEY_ROLE = "role";
    private static final String KEY_INITIAL_SYNC_DONE = "initial_sync_done";
    private static final String KEY_CATALOG_NOTICE = "catalog_update_notice";

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public void saveSession(String uid, String name, String email, String role, boolean initialSyncDone) {
        prefs.edit()
                .putString(KEY_UID, uid)
                .putString(KEY_NAME, name)
                .putString(KEY_EMAIL, email)
                .putString(KEY_ROLE, role)
                .putBoolean(KEY_INITIAL_SYNC_DONE, initialSyncDone)
                .apply();
    }

    public void setInitialSyncDone(boolean done) {
        prefs.edit().putBoolean(KEY_INITIAL_SYNC_DONE, done).apply();
    }

    public boolean isLoggedIn() {
        return !getUid().isEmpty() && !getRole().isEmpty();
    }

    public boolean isRep() {
        return ROLE_REP.equalsIgnoreCase(getRole());
    }

    public boolean isManager() {
        return ROLE_MANAGER.equalsIgnoreCase(getRole());
    }

    public boolean isInitialSyncDone() {
        return prefs.getBoolean(KEY_INITIAL_SYNC_DONE, false);
    }

    public String getUid() {
        return prefs.getString(KEY_UID, "");
    }

    public String getName() {
        return prefs.getString(KEY_NAME, "");
    }

    public String getEmail() {
        return prefs.getString(KEY_EMAIL, "");
    }

    public String getRole() {
        return prefs.getString(KEY_ROLE, "");
    }

    public void setCatalogUpdateNotice(String message) {
        prefs.edit().putString(KEY_CATALOG_NOTICE, message == null ? "" : message).apply();
    }

    public String getCatalogUpdateNotice() {
        return prefs.getString(KEY_CATALOG_NOTICE, "");
    }

    public void clearCatalogUpdateNotice() {
        prefs.edit().remove(KEY_CATALOG_NOTICE).apply();
    }

    public SharedPreferences getPrefs() {
        return prefs;
    }

    public void clear() {
        prefs.edit().clear().apply();
    }
}
