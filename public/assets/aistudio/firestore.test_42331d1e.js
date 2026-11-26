const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_UID = "admin_789";
const ADMIN_EMAIL = "azabeaysa79@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 1000) {
  return new Date(Date.now() - offsetMs);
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("jobs").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("notifications").get());
  await assertFails(unauth.collection("appConfig").doc("settings").get());
  await assertFails(
    unauth.collection("pendingJobs").doc("pj1").set({
      submittedBy: ALICE_UID,
      restaurant: "Test",
      title: "Chef",
      city: "بغداد",
      shift: "دوام كامل",
      age: "25",
      salary: "800",
      experience: "1y",
      notes: "",
      phone: "07801234567",
      latitude: 33.3,
      longitude: 44.3,
      status: "pending",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profile registration, update, and PII isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "علي محمد",
      phone: "07801234567",
      city: "بغداد",
      role: "seeker",
      favoriteJobIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or modify Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ fullName: "Hacked" }));
  // Non-admin cannot list all users
  await assertFails(aliceDb.collection("users").get());

  // Shadow update with ghost field or immutable createdAt fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "علي محسن",
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "علي محسن",
      favoriteJobIds: ["job_1"],
      updatedAt: pastDate(1000),
    })
  );
});

test("Bootstrapped Admin email verification & Spoof protection", async () => {
  // Spoofed email (email_verified: false) must be rejected
  const spoofAdmin = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();

  const now = pastDate(2000);
  await assertFails(
    spoofAdmin.collection("jobs").doc("job_1").set({
      restaurant: "مطعم بغداد",
      title: "شيف",
      city: "بغداد",
      shift: "دوام كامل",
      age: "25 - 40",
      salary: "1,000,000 د.ع",
      experience: "3 سنوات",
      notes: "وجبة طعام",
      phone: "07801234567",
      latitude: 33.3152,
      longitude: 44.3661,
      createdBy: "spoof_uid",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Verified admin email succeeds
  const realAdmin = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();

  await assertSucceeds(
    realAdmin.collection("jobs").doc("job_1").set({
      restaurant: "مطعم بغداد",
      title: "شيف",
      city: "بغداد",
      shift: "دوام كامل",
      age: "25 - 40",
      salary: "1,000,000 د.ع",
      experience: "3 سنوات",
      notes: "وجبة طعام",
      phone: "07801234567",
      latitude: 33.3152,
      longitude: 44.3661,
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Pending jobs, Applications, Notifications, and AppConfig security", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const now = pastDate(3000);

  // Admin publishes a job
  await assertSucceeds(
    adminDb.collection("jobs").doc("job_1").set({
      restaurant: "مشويات الباشا",
      title: "كابتن صالة",
      city: "البصرة",
      shift: "شفت مسائي",
      age: "20 - 35",
      salary: "750,000 د.ع",
      experience: "سنة",
      notes: "العشار",
      phone: "07801234567",
      latitude: 30.5085,
      longitude: 47.7804,
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular user cannot create/delete published jobs
  await assertFails(aliceDb.collection("jobs").doc("job_1").delete());

  // Regular user can submit pendingJob with status = pending
  await assertSucceeds(
    aliceDb.collection("pendingJobs").doc("pj_1").set({
      submittedBy: ALICE_UID,
      restaurant: "كافيه دجلة",
      title: "باريستا",
      city: "بغداد",
      shift: "شفت صباحي",
      age: "20 - 30",
      salary: "650,000 د.ع",
      experience: "سنتين",
      notes: "المنصور",
      phone: "07701234567",
      latitude: 33.3128,
      longitude: 44.3414,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unfiltered list on pendingJobs by non-admin fails; filtered succeeds
  await assertFails(bobDb.collection("pendingJobs").get());
  await assertSucceeds(aliceDb.collection("pendingJobs").where("submittedBy", "==", ALICE_UID).get());
  await assertSucceeds(adminDb.collection("pendingJobs").get());

  // Applicant submits application for existing job_1
  await assertSucceeds(
    aliceDb.collection("applications").doc("app_1").set({
      jobId: "job_1",
      jobTitle: "كابتن صالة",
      restaurant: "مشويات الباشا",
      applicantId: ALICE_UID,
      applicantName: "علي محمد",
      applicantPhone: "07801234567",
      bio: "خبرة 3 سنوات في المطاعم",
      cvFileName: "cv.pdf",
      createdAt: now,
    })
  );

  // Application for non-existent job fails
  await assertFails(
    aliceDb.collection("applications").doc("app_2").set({
      jobId: "non_existent",
      jobTitle: "ويتر",
      restaurant: "وهمي",
      applicantId: ALICE_UID,
      applicantName: "علي محمد",
      applicantPhone: "07801234567",
      bio: "خبرة",
      cvFileName: "بدون ملف",
      createdAt: now,
    })
  );

  // Filtered applications query succeeds for owner, unfiltered fails for non-admin
  await assertFails(bobDb.collection("applications").get());
  await assertSucceeds(aliceDb.collection("applications").where("applicantId", "==", ALICE_UID).get());
  await assertSucceeds(adminDb.collection("applications").get());

  // AppConfig readable by signed-in, writable only by admin
  await assertSucceeds(
    adminDb.collection("appConfig").doc("settings").set({
      appTitle: "وظائف المطاعم في العراق",
      whatsapp: "009647846396031",
      email: "jobsiraq65@gmail.com",
      bannerText: "",
      bannerEnabled: false,
      quickApplyEnabled: true,
      adminSecretHash: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("appConfig").doc("settings").get());
  await assertFails(aliceDb.collection("appConfig").doc("settings").update({ appTitle: "Hacked" }));
});
