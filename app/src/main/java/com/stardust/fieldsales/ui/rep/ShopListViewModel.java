package com.stardust.fieldsales.ui.rep;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import com.stardust.fieldsales.data.local.AppDatabase;
import com.stardust.fieldsales.data.local.Order;
import com.stardust.fieldsales.data.local.SessionManager;
import com.stardust.fieldsales.data.local.ShopWithStatus;
import com.stardust.fieldsales.data.local.Visit;
import com.stardust.fieldsales.util.DateUtil;

import java.util.List;

/**
 * ViewModel for {@link RepHomeActivity}. Reads exclusively from the local Room database so
 * the shop list and pending sync counter always render immediately with zero network delay.
 */
public class ShopListViewModel extends AndroidViewModel {
    public final LiveData<List<ShopWithStatus>> shops;
    public final MediatorLiveData<Integer> pendingCount = new MediatorLiveData<>();
    public final MediatorLiveData<String> latestSyncError = new MediatorLiveData<>();

    private int visitPending = 0;
    private int orderPending = 0;
    private String visitError = "";
    private String orderError = "";

    public ShopListViewModel(@NonNull Application app) {
        super(app);
        AppDatabase db = AppDatabase.get(app);
        String repId = new SessionManager(app).getUid();

        shops = db.shopDao().getAllWithStatus(repId, DateUtil.startOfToday());

        pendingCount.addSource(db.visitDao().pendingCount(repId), count -> {
            visitPending = count == null ? 0 : count;
            pendingCount.setValue(visitPending + orderPending);
        });
        pendingCount.addSource(db.orderDao().pendingCount(repId), count -> {
            orderPending = count == null ? 0 : count;
            pendingCount.setValue(visitPending + orderPending);
        });

        latestSyncError.addSource(db.visitDao().observePending(repId), visits -> {
            visitError = firstError(visits);
            latestSyncError.setValue(!visitError.isEmpty() ? visitError : orderError);
        });
        latestSyncError.addSource(db.orderDao().observePending(repId), orders -> {
            orderError = firstOrderError(orders);
            latestSyncError.setValue(!visitError.isEmpty() ? visitError : orderError);
        });
    }

    private static String firstError(List<Visit> visits) {
        if (visits == null) return "";
        for (Visit v : visits) {
            if (Visit.SYNC_FAILED.equals(v.syncStatus)
                    && v.lastSyncError != null && !v.lastSyncError.isEmpty()) {
                return v.lastSyncError;
            }
        }
        return "";
    }

    private static String firstOrderError(List<Order> orders) {
        if (orders == null) return "";
        for (Order o : orders) {
            if (Order.SYNC_FAILED.equals(o.syncStatus)
                    && o.lastSyncError != null && !o.lastSyncError.isEmpty()) {
                return o.lastSyncError;
            }
        }
        return "";
    }
}
