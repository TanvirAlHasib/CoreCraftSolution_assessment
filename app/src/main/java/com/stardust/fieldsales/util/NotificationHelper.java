package com.stardust.fieldsales.util;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.stardust.fieldsales.R;
import com.stardust.fieldsales.ui.rep.RepHomeActivity;

/**
 * Posts local Android notifications to alert the Rep when manager product or price changes
 * arrive after internet connectivity is restored.
 */
public class NotificationHelper {
    private static final String CHANNEL_ID = "catalog_updates";
    private static final int NOTIFICATION_ID_CATALOG = 1001;

    public static void ensureChannels(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "Product & Price Updates",
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription("Notifies reps when the manager updates the product catalog or prices.");
        manager.createNotificationChannel(channel);
    }

    /**
     * Shows a high-priority notification summarizing catalog/price changes, if notification
     * permission is granted on Android 13+.
     */
    public static void showCatalogUpdatedNotification(Context context, String summary) {
        ensureChannels(context);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        Intent intent = new Intent(context, RepHomeActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Product Catalog & Prices Updated")
                .setContentText(summary)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(summary))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent);

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_CATALOG, builder.build());
    }
}
