# FieldSales — Offline-First FMCG Field Sales App (Native Android)

A native Android (Java, Material 3) field sales application with two roles (**Rep** and **Manager**) backed by **Room** (local source of truth) and **Firebase** (Auth, Cloud Firestore, Firebase Storage).

- **Demo Video:** https://drive.google.com/file/d/1LxG18rT-yLTchlmAI7gD-PsjeCYqdeqY/view?usp=sharing
- **APK Download:** Build locally (`app/build/outputs/apk/debug/app-debug.apk`) or attach to GitHub Releases.

---

## Core Architecture

```text
UI  →  Local DB (Room, always)  →  SyncWorker (WorkManager)  →  Firebase  →  Manager Screen
```

**The UI never waits for the network.**

1. **First Login & Bootstrap (needs internet once):** A Rep signs in with Firebase Auth, downloads their assigned `shops` and the `products` catalog (prices in paisa for `৳` BDT) into the local Room database (`AppDatabase`).
2. **Offline-First Rep Operations:** After initial login, viewing today's shops, GPS check-in, camera proof photo capture, and order entry read from and write strictly to Room with `syncStatus = "PENDING"`.
3. **Automatic Sync (`SyncScheduler` + `NetworkMonitor` + `SyncWorker`):**
   - `NetworkMonitor` listens for connectivity restoration via `ConnectivityManager.NetworkCallback` and triggers `SyncWorker` immediately when internet returns.
   - `SyncWorker` uploads pending work in strict dependency order: **Photo → Visit → Order**.
   - During sync, `SyncWorker` fetches live catalog prices from Firestore (`Source.SERVER`), resolves any order price conflicts (`PriceConflictResolver`), updates the rep's Room `products` table, and notifies the rep (`NotificationHelper` + in-app banner) if the manager changed products or prices while they were offline.
4. **Manager Visibility (Intended Behavior):** The Manager Dashboard and Rep Detail screens read directly from Firestore using `Source.SERVER`. **The manager only sees data that has synced**, so a rep's offline work appears once their device comes back online and completes sync.

---

## Screens & Flows

### Login (`LoginActivity`)
- Email/password login via Firebase Auth, plus one-tap **Demo Rep** and **Demo Manager** buttons.
- Routes automatically by `users/{uid}.role` (`REP` or `MANAGER`).
- Persists session via `SessionManager` so Reps can reopen and use the app fully offline.

### Rep Flow
- **Shop List (`RepHomeActivity`):** Today's assigned shops with live status (`Not visited`, `Visited`, `Order taken`), `"N items waiting to sync"` / `"All synced"` banner, **Sync now** button, and catalog update notification banner.
- **Check-in (`CheckInActivity`):** Captures GPS via `FusedLocationProviderClient`, calculates Haversine distance to the shop (`DistanceUtil`), captures a camera proof photo via `FileProvider`, saves locally as `PENDING`, and unlocks **New order**. Visits farther than `150 m` require a short reason and are flagged `OUT_OF_RANGE`.
- **Order Screen (`OrderActivity`):** Searchable product catalog with quantity steppers, live line totals, and grand total (`৳`). Snapshots each product's current price (`unitPriceMinor`) at order time and saves `Order` + `OrderItem` rows atomically in Room as `PENDING`.

### Manager Flow
- **Manager Dashboard (`ManagerDashboardActivity`):** Today's synced totals and per-rep summary (rep name, visits, orders, total order value, and `OUT_OF_RANGE` / `PRICE_CHANGED` flag counts).
- **Rep Detail (`RepDetailActivity`):** Every synced visit for the selected rep (shop, time, distance, proof photo thumbnail—tap to enlarge, flags, and out-of-range reason). Tap any order to inspect its items (`OrderItemsBottomSheet`) with quoted vs. current server prices side-by-side.
- **Product Catalog & Prices (`ManagerCatalogActivity`):** Allows the manager to add, edit, or delete products and update prices in Firestore. When offline reps regain internet, their local catalog updates automatically and they receive a notification summarizing what changed.

---

## Setup Steps

### Prerequisites
- Android Studio (AGP 9.5+, Compile SDK 37, Min SDK 30, Java 11)
- Node.js 18+ (only needed to run the optional seed script)
- A Firebase project with **Authentication (Email/Password)** and **Cloud Firestore** enabled (and optionally **Firebase Storage**)

### 1. Configure Firebase
1. Create a Firebase project and register Android app `com.stardust.fieldsales`.
2. Download `google-services.json` and place it at `app/google-services.json`.
   - `app/build.gradle.kts` automatically applies `com.google.gms.google-services` when `app/google-services.json` exists.
3. Deploy the security rules in `firebase/firestore.rules` and `firebase/storage.rules`.

### 2. Seed Demo Users, Shops & Products
Run the included seed script (uses Firebase Auth + Firestore REST APIs):
```bash
node firebase/seed.mjs
```
This creates:
- **Rep 1:** `rep@fieldsales.demo` / `DemoPass123!`
- **Rep 2:** `rep2@fieldsales.demo` / `DemoPass123!`
- **Manager:** `manager@fieldsales.demo` / `DemoPass123!`
- **5 Dhaka Shops** and **7 FMCG Products** (prices stored in paisa, `100 paisa = ৳1.00`).

### 3. Build & Test
```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

---

## Decisions

### Assumptions
- **Single-day operational cycle:** Shop statuses (`Not visited`, `Visited`, `Order taken`) and Manager Dashboard summaries are scoped to the current local calendar day (`startOfToday` / `yyyy-MM-dd` `dateKey`).
- **One-time online onboarding:** Reps have internet access at least once at login to download their assigned shop route and initial catalog.
- **Minor currency units:** Prices are stored as `long` integers in paisa (`৳1.00 = 100`) to avoid floating-point rounding discrepancies during line-item and total calculations.

### Key Decisions & Why
1. **Strict `UI → Room → SyncWorker → Firebase` pipeline:**
   - *Why:* Rural/wholesale areas often have intermittent or 2G connectivity. Writing directly to Room with client-generated UUIDs ensures zero UI blocking, zero data loss on process death, and idempotent retries on Firebase (`set()` on deterministic document IDs).
2. **150 m Geofence + Reason (`OUT_OF_RANGE`) instead of hard-blocking check-ins:**
   - *Why:* GPS drift near dense market buildings or shops with outdated pin coordinates shouldn't stop a rep from taking an order. Allowing the check-in with a mandatory reason and an `OUT_OF_RANGE` flag gives managers auditability without blocking sales.
3. **Price Conflict Resolution (`PRICE_CHANGED`) preserves quoted prices:**
   - *Why:* A rep quotes the price cached on their device at the shop counter; silently overwriting the order total after the fact creates disputes with the retailer. Instead, `PriceConflictResolver` keeps `unitPriceMinor` and `totalMinor` intact, flags `priceChanged = true`, and records `serverUnitPriceMinor` + `serverTotalMinor` so the manager can review the variance.
4. **Catalog Update Notification on Reconnect (`NetworkMonitor` + `CatalogDiffHelper`):**
   - *Why:* When the manager changes product prices or adds SKUs while a rep is offline, `NetworkMonitor` triggers `SyncWorker` the moment connectivity returns. `CatalogDiffHelper` diffs the old and new catalogs so the rep gets an immediate Android notification and in-app banner before visiting their next shop.
5. **Strict Photo → Visit → Order upload order & Storage fallback:**
   - *Why:* Orders reference `visitId`, and visits reference `photoUrl`. Uploading the photo first and saving `photoUrl` in Room prevents orphaned references or duplicate image uploads on retry. If Firebase Storage isn't provisioned (HTTP 404), `SyncWorker` falls back to a compressed `480px` JPEG data URI so the end-to-end flow never stalls.
6. **In-app Manager Role (`Source.SERVER`):**
   - *Why:* Keeping both roles in one APK simplifies deployment and testing while Firestore queries with `Source.SERVER` guarantee the manager only sees data that has actually synced from the field.

### What I Would Improve With More Time
- **Push notifications (FCM):** Trigger catalog update sync via silent FCM pushes in addition to `NetworkMonitor` + 15-minute periodic WorkManager sync.
- **Shop assignment & route map for Managers:** Allow managers to pin/edit shop coordinates on a map and reassign daily routes in-app.
- **Pagination & date-range filters:** Support multi-day history, date pickers, and Firestore query pagination on the Manager Dashboard.
- **Local image compression before storage:** Resize camera photos to ~1024px JPEG at capture time to reduce offline disk usage and upload bandwidth over slow 2G/3G networks.
- **Instrumented UI tests:** Add Espresso + WorkManager `TestListenableWorkerBuilder` tests covering offline check-in, order creation, and sync recovery.
