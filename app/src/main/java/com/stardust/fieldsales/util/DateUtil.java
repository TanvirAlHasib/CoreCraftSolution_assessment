package com.stardust.fieldsales.util;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Date and time formatting helpers used for "today" queries and Manager dashboard grouping.
 */
public class DateUtil {

    /**
     * Returns epoch milliseconds for 00:00:00.000 of the current local day.
     */
    public static long startOfToday() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /**
     * Returns a stable {@code yyyy-MM-dd} key for today's date in the device's local timezone.
     * Used as a Firestore query field so the Manager screen efficiently loads today's activity.
     */
    public static String todayDateKey() {
        return dateKeyFor(System.currentTimeMillis());
    }

    public static String dateKeyFor(long epochMillis) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(epochMillis));
    }

    public static String formatTime(long epochMillis) {
        return new SimpleDateFormat("hh:mm a", Locale.US).format(new Date(epochMillis));
    }

    public static String formatDateTime(long epochMillis) {
        return new SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(new Date(epochMillis));
    }
}
