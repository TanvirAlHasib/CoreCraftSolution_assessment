/**
 * Seeds Firebase Auth demo accounts (2 Reps + 1 Manager) and initial Firestore
 * documents (users, shops, products) for project `fieldsales-fa38e`.
 *
 * Uses the public Firebase Web/Android API key from app/google-services.json
 * against Firebase Auth + Firestore REST APIs.
 */

import fs from "node:fs";
import path from "node:path";

const googleServicesPath = path.resolve("app/google-services.json");
const gs = JSON.parse(fs.readFileSync(googleServicesPath, "utf8"));
const projectId = gs.project_info.project_id;
const apiKey = gs.client[0].api_key[0].current_key;

const AUTH_BASE = "https://identitytoolkit.googleapis.com/v1";
const FIRESTORE_BASE = `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents`;

async function ensureUser(email, password, displayName) {
  const signUpRes = await fetch(`${AUTH_BASE}/accounts:signUp?key=${apiKey}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email, password, displayName, returnSecureToken: true }),
  });
  const signUpData = await signUpRes.json();
  if (signUpRes.ok) {
    console.log(`Created Auth user ${email} (uid=${signUpData.localId})`);
    return { uid: signUpData.localId, idToken: signUpData.idToken };
  }
  if (signUpData?.error?.message === "EMAIL_EXISTS") {
    const signInRes = await fetch(`${AUTH_BASE}/accounts:signInWithPassword?key=${apiKey}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email, password, returnSecureToken: true }),
    });
    const signInData = await signInRes.json();
    if (!signInRes.ok) {
      throw new Error(`Sign-in failed for ${email}: ${JSON.stringify(signInData)}`);
    }
    console.log(`Signed into existing Auth user ${email} (uid=${signInData.localId})`);
    return { uid: signInData.localId, idToken: signInData.idToken };
  }
  throw new Error(`Auth error for ${email}: ${JSON.stringify(signUpData)}`);
}

function toFirestoreValue(val) {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "number") {
    return Number.isInteger(val) ? { integerValue: String(val) } : { doubleValue: val };
  }
  if (typeof val === "string") return { stringValue: val };
  if (Array.isArray(val)) {
    return { arrayValue: { values: val.map(toFirestoreValue) } };
  }
  if (typeof val === "object") {
    const fields = {};
    for (const [k, v] of Object.entries(val)) {
      fields[k] = toFirestoreValue(v);
    }
    return { mapValue: { fields } };
  }
  throw new Error(`Unsupported type: ${typeof val}`);
}

async function setDoc(collection, docId, data, idToken) {
  const fields = {};
  for (const [k, v] of Object.entries(data)) {
    fields[k] = toFirestoreValue(v);
  }
  const url = `${FIRESTORE_BASE}/${collection}/${encodeURIComponent(docId)}`;
  const res = await fetch(url, {
    method: "PATCH",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${idToken}`,
    },
    body: JSON.stringify({ fields }),
  });
  if (!res.ok) {
    const err = await res.text();
    throw new Error(`Firestore PATCH ${collection}/${docId} failed (${res.status}): ${err}`);
  }
  console.log(`Seeded ${collection}/${docId}`);
}

async function main() {
  const rep1 = await ensureUser("rep@fieldsales.demo", "DemoPass123!", "Rahim Ahmed");
  const rep2 = await ensureUser("rep2@fieldsales.demo", "DemoPass123!", "Karim Hasan");
  const manager = await ensureUser("manager@fieldsales.demo", "DemoPass123!", "Nadia Islam");

  const token = rep1.idToken;
  const now = Date.now();

  await setDoc("users", rep1.uid, {
    name: "Rahim Ahmed",
    email: "rep@fieldsales.demo",
    role: "REP",
  }, token);

  await setDoc("users", rep2.uid, {
    name: "Karim Hasan",
    email: "rep2@fieldsales.demo",
    role: "REP",
  }, token);

  await setDoc("users", manager.uid, {
    name: "Nadia Islam",
    email: "manager@fieldsales.demo",
    role: "MANAGER",
  }, token);

  const shops = [
    {
      id: "shop_bismillah",
      name: "Bismillah General Store",
      address: "House 12, Road 4, Dhanmondi, Dhaka",
      latitude: 23.7465,
      longitude: 90.3760,
      assignedRepIds: [rep1.uid],
    },
    {
      id: "shop_mayer_doa",
      name: "Mayer Doa Super Shop",
      address: "45 Mirpur Road, Kalabagan, Dhaka",
      latitude: 23.7512,
      longitude: 90.3814,
      assignedRepIds: [rep1.uid],
    },
    {
      id: "shop_al_baraka",
      name: "Al-Baraka Departmental",
      address: "Sector 7, Road 11, Uttara, Dhaka",
      latitude: 23.8689,
      longitude: 90.3985,
      assignedRepIds: [rep1.uid],
    },
    {
      id: "shop_green_mart",
      name: "Green Mart Traders",
      address: "Banani Block E, Road 12, Dhaka",
      latitude: 23.7937,
      longitude: 90.4066,
      assignedRepIds: [rep1.uid, rep2.uid],
    },
    {
      id: "shop_jamuna_mart",
      name: "Jamuna Retail Point",
      address: "Gulshan 1 Circle, Dhaka",
      latitude: 23.7806,
      longitude: 90.4168,
      assignedRepIds: [rep2.uid],
    },
  ];

  for (const s of shops) {
    const { id, ...body } = s;
    await setDoc("shops", id, body, token);
  }

  // Prices are in minor units (paisa): e.g. 38000 = ৳380.00
  const products = [
    { id: "prod_rice_5kg", name: "Miniket Rice", unit: "5 kg", priceMinor: 38000, updatedAt: now },
    { id: "prod_oil_2l", name: "Soybean Cooking Oil", unit: "2 L", priceMinor: 34500, updatedAt: now },
    { id: "prod_sugar_1kg", name: "Refined White Sugar", unit: "1 kg", priceMinor: 13500, updatedAt: now },
    { id: "prod_lentil_1kg", name: "Deshi Red Lentil (Mosur)", unit: "1 kg", priceMinor: 14000, updatedAt: now },
    { id: "prod_tea_400g", name: "Ispahani Mirzapore Tea", unit: "400 g", priceMinor: 21000, updatedAt: now },
    { id: "prod_salt_1kg", name: "Iodized Vacuum Salt", unit: "1 kg", priceMinor: 4200, updatedAt: now },
    { id: "prod_biscuit_pack", name: "Energy Plus Biscuit Pack", unit: "12 pcs", priceMinor: 18000, updatedAt: now },
  ];

  for (const p of products) {
    const { id, ...body } = p;
    await setDoc("products", id, body, token);
  }

  console.log("Seeding complete!");
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
