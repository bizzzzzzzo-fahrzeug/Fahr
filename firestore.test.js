const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const RIDER_UID = "rider_mg_123";
const DRIVER_UID = "driver_mg_456";
const OTHER_DRIVER_UID = "driver_mg_789";
const UNAPPROVED_UID = "unapproved_mg_999";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(email = "fahrer@example.de", ts = new Date(Date.now() - 5000)) {
  return {
    fullName: "Jonas Weber",
    email,
    phone: "+49 2161 555010",
    car: "Mercedes E-Klasse",
    plate: "MG TX 1184",
    vehicleKind: "taxi",
    homeBase: "Mönchengladbach Hbf",
    homeBaseLat: 51.1965,
    homeBaseLng: 6.4461,
    driverApproved: false,
    driverApprovalStatus: "none",
    pScheinNumber: "MG-PS-2026-01",
    pScheinExpiry: "2030-06",
    concessionNumber: "MG-K-104",
    ordnungsnummer: "118",
    online: false,
    returningToBase: false,
    driverLat: 51.1965,
    driverLng: 6.4461,
    driverSeenAt: ts,
    createdAt: ts,
    updatedAt: ts,
  };
}

async function seedApprovedDriver(uid, email = "approved@fahr.de") {
  const ts = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(uid).set({
      ...validProfile(email, ts),
      driverApproved: true,
      driverApprovalStatus: "approved",
      approvalNote: "Verified papers",
      approvalReviewedAt: ts,
    });
  });
}

function validRideRequest(riderId = RIDER_UID, ts = new Date(Date.now() - 5000)) {
  return {
    riderId,
    riderName: "Hannah Meyer",
    status: "requested",
    kind: "taxi",
    tariffMode: "metered",
    nightTariff: false,
    pickupName: "Mönchengladbach Hbf",
    pickupLat: 51.1965,
    pickupLng: 6.4461,
    destId: "dus",
    destName: "Flughafen Düsseldorf (DUS)",
    destArea: "Terminal A–C, Düsseldorf",
    destLat: 51.2895,
    destLng: 6.7668,
    km: 39.4,
    minutes: 34,
    cents: 9840,
    vatRate: 0.07,
    declinedBy: [],
    rating: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied across config, users, rides, and messages", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("config").doc("app_features").get());
  await assertFails(unauth.collection("users").doc(RIDER_UID).get());
  await assertFails(unauth.collection("users").doc(RIDER_UID).set(validProfile()));
  await assertFails(unauth.collection("rides").where("status", "==", "requested").get());
  await assertFails(unauth.collection("rides").doc("ride_1").set(validRideRequest()));
  await assertFails(unauth.collection("rides").doc("ride_1").collection("messages").get());
});

test("Feature flags are readable by signed-in users and write-protected", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("config").doc("app_features").set({
      taxiEnabled: true,
      mietwagenEnabled: false,
      greenEnabled: false,
      xlEnabled: false,
      rueckkehrpflichtEnabled: true,
      mindestentgeltEnabled: false,
      mindestentgeltCents: 0,
      airportFlatRatesEnabled: true,
      cityId: "moenchengladbach",
    });
  });

  const rider = testEnv.authenticatedContext(RIDER_UID).firestore();
  await assertSucceeds(rider.collection("config").doc("app_features").get());
  await assertFails(
    rider.collection("config").doc("app_features").update({ mietwagenEnabled: true })
  );
  await assertFails(rider.collection("config").get());
});

test("Self-signup creates Rider only; clients cannot self-approve as driver or go online unapproved", async () => {
  const userDb = testEnv.authenticatedContext(UNAPPROVED_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Cannot create profile with driverApproved = true
  await assertFails(
    userDb.collection("users").doc(UNAPPROVED_UID).set({
      ...validProfile("bad@fahr.de", now),
      driverApproved: true,
      driverApprovalStatus: "approved",
    })
  );

  // Valid rider-only profile creation succeeds
  await assertSucceeds(
    userDb.collection("users").doc(UNAPPROVED_UID).set(validProfile("u@fahr.de", now))
  );

  // Applicant can submit legal documents for review (status -> pending)
  await assertSucceeds(
    userDb.collection("users").doc(UNAPPROVED_UID).update({
      pScheinNumber: "MG-PS-2026-88",
      driverApprovalStatus: "pending",
      updatedAt: now,
    })
  );

  // Cannot self-approve
  await assertFails(
    userDb.collection("users").doc(UNAPPROVED_UID).update({
      driverApproved: true,
      updatedAt: now,
    })
  );
  await assertFails(
    userDb.collection("users").doc(UNAPPROVED_UID).update({
      driverApprovalStatus: "approved",
      updatedAt: now,
    })
  );

  // Cannot write admin approvalNote
  await assertFails(
    userDb.collection("users").doc(UNAPPROVED_UID).update({
      approvalNote: "Approved by myself",
      updatedAt: now,
    })
  );

  // Cannot go online while unapproved
  await assertFails(
    userDb.collection("users").doc(UNAPPROVED_UID).update({
      online: true,
      updatedAt: now,
    })
  );
});

test("Unapproved users cannot read open requests or accept rides; approved drivers can", async () => {
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const unapprovedDb = testEnv.authenticatedContext(UNAPPROVED_UID).firestore();
  const driverDb = testEnv.authenticatedContext(DRIVER_UID).firestore();
  const otherDriverDb = testEnv.authenticatedContext(OTHER_DRIVER_UID).firestore();
  const t0 = new Date(Date.now() - 10000);
  const t1 = new Date(Date.now() - 1000);

  await assertSucceeds(
    unapprovedDb.collection("users").doc(UNAPPROVED_UID).set(validProfile("un@fahr.de", t0))
  );
  await seedApprovedDriver(DRIVER_UID, "d1@fahr.de");
  await seedApprovedDriver(OTHER_DRIVER_UID, "d2@fahr.de");

  await assertSucceeds(riderDb.collection("rides").doc("ride_1").set(validRideRequest(RIDER_UID, t0)));

  // Unapproved rider CANNOT read or list open requests, accept, or decline
  await assertFails(unapprovedDb.collection("rides").doc("ride_1").get());
  await assertFails(unapprovedDb.collection("rides").where("status", "==", "requested").get());
  await assertFails(
    unapprovedDb.collection("rides").doc("ride_1").update({
      status: "accepted",
      driverId: UNAPPROVED_UID,
      driverName: "Fake",
      driverCar: "Car",
      driverPlate: "MG XX 1",
      driverRating: "4,9",
      driverLat: 51.1965,
      driverLng: 6.4461,
      acceptedAt: t1,
      updatedAt: t1,
    })
  );
  await assertFails(
    unapprovedDb.collection("rides").doc("ride_1").update({
      declinedBy: [UNAPPROVED_UID],
      updatedAt: t1,
    })
  );

  // Approved drivers CAN query open requests, go online, decline, and accept
  await assertSucceeds(
    driverDb.collection("users").doc(DRIVER_UID).update({
      online: true,
      driverLat: 51.199,
      driverLng: 6.45,
      driverSeenAt: t1,
      updatedAt: t1,
    })
  );
  await assertSucceeds(driverDb.collection("rides").where("status", "==", "requested").get());
  await assertSucceeds(
    otherDriverDb.collection("rides").doc("ride_1").update({
      declinedBy: [OTHER_DRIVER_UID],
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    driverDb.collection("rides").doc("ride_1").update({
      status: "accepted",
      driverId: DRIVER_UID,
      driverName: "Jonas Weber",
      driverCar: "Mercedes E-Klasse",
      driverPlate: "MG TX 1184",
      driverRating: "4,92",
      driverLat: 51.198,
      driverLng: 6.448,
      acceptedAt: t1,
      updatedAt: t1,
    })
  );

  // Second approved driver cannot double-accept
  await assertFails(
    otherDriverDb.collection("rides").doc("ride_1").update({
      status: "accepted",
      driverId: OTHER_DRIVER_UID,
      driverName: "Other",
      driverCar: "VW",
      driverPlate: "MG ZZ 1",
      driverRating: "4,8",
      driverLat: 51.2,
      driverLng: 6.45,
      acceptedAt: t1,
      updatedAt: t1,
    })
  );

  // Progress accepted -> onboard -> completed and rate once
  await assertSucceeds(
    driverDb.collection("rides").doc("ride_1").update({
      driverLat: 51.201,
      driverLng: 6.452,
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    driverDb.collection("rides").doc("ride_1").update({
      status: "onboard",
      pickedUpAt: t1,
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    driverDb.collection("rides").doc("ride_1").update({
      status: "completed",
      completedAt: t1,
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    riderDb.collection("rides").doc("ride_1").update({
      rating: 5,
      updatedAt: t1,
    })
  );
  await assertFails(
    riderDb.collection("rides").doc("ride_1").update({
      rating: 2,
      updatedAt: t1,
    })
  );
  await assertFails(riderDb.collection("rides").doc("ride_1").delete());
});

test("In-ride chat messages are strictly participant-only and role-checked", async () => {
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const driverDb = testEnv.authenticatedContext(DRIVER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OTHER_DRIVER_UID).firestore();
  const t0 = new Date(Date.now() - 10000);
  const t1 = new Date(Date.now() - 1000);

  await seedApprovedDriver(DRIVER_UID, "d1@fahr.de");
  await seedApprovedDriver(OTHER_DRIVER_UID, "d2@fahr.de");

  await assertSucceeds(riderDb.collection("rides").doc("ride_chat").set(validRideRequest(RIDER_UID, t0)));
  await assertSucceeds(
    driverDb.collection("rides").doc("ride_chat").update({
      status: "accepted",
      driverId: DRIVER_UID,
      driverName: "Jonas Weber",
      driverCar: "Mercedes E-Klasse",
      driverPlate: "MG TX 1184",
      driverRating: "4,92",
      driverLat: 51.198,
      driverLng: 6.448,
      acceptedAt: t1,
      updatedAt: t1,
    })
  );

  // Driver and rider can chat using their true role
  await assertSucceeds(
    driverDb.collection("rides").doc("ride_chat").collection("messages").doc("m1").set({
      senderId: DRIVER_UID,
      senderRole: "driver",
      senderName: "Jonas Weber",
      text: "Ich bin in 2 Minuten am Haupteingang.",
      createdAt: t1,
    })
  );
  await assertSucceeds(
    riderDb.collection("rides").doc("ride_chat").collection("messages").doc("m2").set({
      senderId: RIDER_UID,
      senderRole: "rider",
      senderName: "Hannah Meyer",
      text: "Super, ich komme raus!",
      createdAt: t1,
    })
  );
  await assertSucceeds(riderDb.collection("rides").doc("ride_chat").collection("messages").get());
  await assertSucceeds(driverDb.collection("rides").doc("ride_chat").collection("messages").get());

  // Role spoofing rejected
  await assertFails(
    riderDb.collection("rides").doc("ride_chat").collection("messages").doc("m_spoof").set({
      senderId: RIDER_UID,
      senderRole: "driver",
      senderName: "Hannah",
      text: "Spoof",
      createdAt: t1,
    })
  );

  // Outsider cannot read or write messages
  await assertFails(outsiderDb.collection("rides").doc("ride_chat").collection("messages").get());
  await assertFails(
    outsiderDb.collection("rides").doc("ride_chat").collection("messages").doc("m_bad").set({
      senderId: OTHER_DRIVER_UID,
      senderRole: "driver",
      senderName: "Stranger",
      text: "Hello",
      createdAt: t1,
    })
  );

  // Immutable: cannot edit or delete sent message
  await assertFails(
    driverDb.collection("rides").doc("ride_chat").collection("messages").doc("m1").update({
      text: "Edited",
    })
  );
  await assertFails(
    driverDb.collection("rides").doc("ride_chat").collection("messages").doc("m1").delete()
  );
});

test("Admins can verify their entry, review drivers, update flags, read rides/chats, and append audit logs", async () => {
  const ADMIN_UID = "admin_mg_001";
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const applicantDb = testEnv.authenticatedContext(UNAPPROVED_UID).firestore();
  const t0 = new Date(Date.now() - 10000);
  const t1 = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN_UID).set({
      active: true,
      email: "bilal.zt83@gmail.com",
      role: "super_admin",
    });
  });

  // Non-admins cannot list or write /admins, /users, /admin_audit_logs, or /config/app_features
  await assertSucceeds(adminDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(riderDb.collection("admins").doc(ADMIN_UID).get());
  await assertFails(adminDb.collection("admins").get());
  await assertFails(adminDb.collection("admins").doc("new_admin").set({ active: true }));
  await assertFails(riderDb.collection("users").get());
  await assertFails(riderDb.collection("admin_audit_logs").get());

  // Seed applicant and ride
  await assertSucceeds(applicantDb.collection("users").doc(UNAPPROVED_UID).set(validProfile("app@fahr.de", t0)));
  await assertSucceeds(riderDb.collection("rides").doc("ride_admin_1").set(validRideRequest(RIDER_UID, t0)));

  // Admin can list users and rides, approve a driver, and revoke (forcing offline)
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(adminDb.collection("rides").get());
  await assertSucceeds(
    adminDb.collection("users").doc(UNAPPROVED_UID).update({
      driverApproved: true,
      driverApprovalStatus: "approved",
      approvalNote: "P-Schein checked",
      approvalReviewedAt: t1,
      online: false,
      updatedAt: t1,
    })
  );
  // Reject/revoke while leaving online: true must fail
  await assertFails(
    adminDb.collection("users").doc(UNAPPROVED_UID).update({
      driverApproved: false,
      driverApprovalStatus: "rejected",
      approvalNote: "Expired paper",
      approvalReviewedAt: t1,
      online: true,
      updatedAt: t1,
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(UNAPPROVED_UID).update({
      driverApproved: false,
      driverApprovalStatus: "rejected",
      approvalNote: "Expired paper",
      approvalReviewedAt: t1,
      online: false,
      updatedAt: t1,
    })
  );

  // Admin can update /config/app_features, but cannot disable all four fleet tiers
  await assertSucceeds(
    adminDb.collection("config").doc("app_features").set({
      taxiEnabled: true,
      mietwagenEnabled: false,
      greenEnabled: false,
      xlEnabled: false,
      rueckkehrpflichtEnabled: true,
      mindestentgeltEnabled: false,
      mindestentgeltCents: 0,
      airportFlatRatesEnabled: true,
      cityId: "moenchengladbach",
    })
  );
  await assertFails(
    adminDb.collection("config").doc("app_features").update({
      taxiEnabled: false,
    })
  );

  // Append-only audit log
  await assertSucceeds(
    adminDb.collection("admin_audit_logs").doc("log_1").set({
      adminUid: ADMIN_UID,
      adminEmail: "bilal.zt83@gmail.com",
      action: "approve_driver",
      targetPath: `users/${UNAPPROVED_UID}`,
      summary: "Approved driver papers",
      note: "P-Schein checked",
      createdAt: t1,
    })
  );
  await assertSucceeds(adminDb.collection("admin_audit_logs").get());
  await assertFails(
    adminDb.collection("admin_audit_logs").doc("log_1").update({ summary: "Tampered" })
  );
  await assertFails(adminDb.collection("admin_audit_logs").doc("log_1").delete());
});

