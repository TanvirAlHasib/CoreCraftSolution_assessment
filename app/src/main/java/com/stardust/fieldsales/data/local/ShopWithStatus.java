package com.stardust.fieldsales.data.local;

/**
 * Projection returned by {@link ShopDao#getAllWithStatus(String, long)} combining a shop's
 * metadata with today's visit/order counts and pending sync count for the home list UI.
 */
public class ShopWithStatus {
    public String id;
    public String name;
    public String address;
    public double latitude;
    public double longitude;
    public int visitCount;
    public int orderCount;
    public int pendingCount;
}
