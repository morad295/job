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
const ADMIN_UID = "AU0NLKlrtWUeExkJsDC8syuinrA2";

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

test("Guests can read published jobs & notifications, but cannot read private contact phones or write", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID)
    .firestore();
  const now = pastDate(3000);

  const batch = adminDb.batch();
  batch.set(adminDb.collection("jobs").doc("job_1"), {
    restaurant: "مطعم النهرين",
    title: "شيف",
    city: "بغداد",
    shift: "دوام كامل",
    age: "25 - 40",
    salary: "1,000,000 د.ع",
    experience: "3 سنوات",
    notes: "وجبة طعام",
    status: "published",
    createdBy: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(adminDb.collection("jobs").doc("job_1").collection("private").doc("contact"), {
    phone: "07801234567",
    createdBy: ADMIN_UID,
    updatedAt: now,
  });
  batch.set(adminDb.collection("notifications").doc("notif_1"), {
    title: "تم نشر وظيفة جديدة: شيف",
    body: "فرصة عمل في مطعم النهرين - بغداد",
    jobId: "job_1",
    audience: "all",
    createdBy: ADMIN_UID,
    createdAt: now,
  });
  await assertSucceeds(batch.commit());

  const unauth = testEnv.unauthenticatedContext().firestore();
  // Guest can browse published jobs and notifications
  await assertSucceeds(unauth.collection("jobs").where("status", "==", "published").get());
  await assertSucceeds(unauth.collection("jobs").doc("job_1").get());
  await assertSucceeds(unauth.collection("notifications").where("audience", "==", "all").get());
  await assertSucceeds(unauth.collection("appConfig").doc("settings").get());

  // Guest CANNOT read private phone contact or user data or submit jobs/applications
  await assertFails(unauth.collection("jobs").doc("job_1").collection("private").doc("contact").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("applications").where("applicantId", "==", ALICE_UID).get());
  await assertFails(
    unauth.collection("pendingJobs").doc("pj1").set({
      submittedBy: ALICE_UID,
      submitterName: "علي محمد",
      restaurant: "مطعم النهرين",
      title: "شيف",
      city: "بغداد",
      shift: "دوام كامل",
      age: "25",
      salary: "800,000 د.ع",
      experience: "سنة",
      notes: "",
      phone: "07801234567",
      status: "pending",
      rejectionReason: "",
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );

  // Authenticated user CAN read the job's private contact phone
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("jobs").doc("job_1").collection("private").doc("contact").get());
});

test("User profile registration with name only (no role), update, and PII isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "علي محمد",
      phone: "",
      city: "",
      favoriteJobIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or modify Alice's profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ fullName: "Hacked" }));
  await assertFails(aliceDb.collection("users").get());

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fullName: "علي محسن",
      phone: "07801234567",
      city: "بغداد",
      favoriteJobIds: ["job_1"],
      updatedAt: pastDate(1000),
    })
  );
});

test("Only authorized admin UID can publish, manage, and delete jobs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID)
    .firestore();
  const now = pastDate(3000);

  // Non-admin users CANNOT publish pendingJobs or direct jobs
  await assertFails(
    aliceDb.collection("pendingJobs").doc("pj_unauth").set({
      submittedBy: ALICE_UID,
      submitterName: "علي محمد",
      restaurant: "كافيه دجلة",
      title: "باريستا",
      restaurantType: "كافيه ومشروبات",
      specialty: "باريستا وعصائر",
      city: "بغداد",
      shift: "شفت صباحي",
      age: "20 - 30",
      salary: "650,000 د.ع",
      experience: "سنتين",
      notes: "المنصور",
      phone: "07701234567",
      status: "pending",
      rejectionReason: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("jobs").doc("job_unauth").set({
      restaurant: "كافيه دجلة",
      title: "باريستا",
      city: "بغداد",
      shift: "شفت صباحي",
      age: "20 - 30",
      salary: "650,000 د.ع",
      experience: "سنتين",
      notes: "المنصور",
      status: "published",
      createdBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin UID CAN create pendingJobs
  await assertSucceeds(
    adminDb.collection("pendingJobs").doc("pj_1").set({
      submittedBy: ADMIN_UID,
      submitterName: "الإدارة",
      restaurant: "كافيه دجلة",
      title: "باريستا",
      restaurantType: "كافيه ومشروبات",
      specialty: "باريستا وعصائر",
      city: "بغداد",
      shift: "شفت صباحي",
      age: "20 - 30",
      salary: "650,000 د.ع",
      experience: "سنتين",
      notes: "المنصور",
      phone: "07701234567",
      status: "pending",
      rejectionReason: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Overlong specialty (>60 chars) is rejected even for Admin
  await assertFails(
    adminDb.collection("pendingJobs").doc("pj_bad").set({
      submittedBy: ADMIN_UID,
      submitterName: "الإدارة",
      restaurant: "كافيه دجلة",
      title: "باريستا",
      restaurantType: "كافيه ومشروبات",
      specialty: "أ".repeat(65),
      city: "بغداد",
      shift: "شفت صباحي",
      age: "20 - 30",
      salary: "650,000 د.ع",
      experience: "سنتين",
      notes: "المنصور",
      phone: "07701234567",
      status: "pending",
      rejectionReason: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  const batch = adminDb.batch();
  batch.set(adminDb.collection("jobs").doc("job_from_pj_1"), {
    restaurant: "كافيه دجلة",
    title: "باريستا",
    restaurantType: "كافيه ومشروبات",
    specialty: "باريستا وعصائر",
    city: "بغداد",
    shift: "شفت صباحي",
    age: "20 - 30",
    salary: "650,000 د.ع",
    experience: "سنتين",
    notes: "المنصور",
    status: "published",
    createdBy: ADMIN_UID,
    createdAt: pastDate(500),
    updatedAt: pastDate(500),
  });
  batch.set(adminDb.collection("jobs").doc("job_from_pj_1").collection("private").doc("contact"), {
    phone: "07701234567",
    createdBy: ADMIN_UID,
    updatedAt: pastDate(500),
  });
  batch.update(adminDb.collection("pendingJobs").doc("pj_1"), {
    restaurantType: "كافيه ومشروبات",
    specialty: "باريستا وعصائر",
    status: "approved",
    updatedAt: pastDate(500),
  });
  batch.set(adminDb.collection("notifications").doc("auto_notif_1"), {
    title: "تم نشر وظيفة جديدة: باريستا",
    body: "فرصة عمل جديدة في كافيه دجلة (بغداد) - الراتب: 650,000 د.ع",
    jobId: "job_from_pj_1",
    audience: "all",
    createdBy: ADMIN_UID,
    createdAt: pastDate(500),
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    bobDb.collection("applications").doc("app_1").set({
      jobId: "job_from_pj_1",
      jobTitle: "باريستا",
      restaurant: "كافيه دجلة",
      applicantId: BOB_UID,
      applicantName: "حسن كريم",
      applicantPhone: "07801234567",
      bio: "خبرة 3 سنوات في تحضير القهوة المختصة",
      cvFileName: "cv.pdf",
      status: "submitted",
      createdAt: pastDate(400),
    })
  );

  // Non-admin cannot delete published jobs; Admin UID can delete
  await assertFails(bobDb.collection("jobs").doc("job_from_pj_1").delete());
  await assertSucceeds(adminDb.collection("jobs").doc("job_from_pj_1").delete());

  // Unfiltered list on jobs/notifications/ratings fails
  await assertFails(bobDb.collection("jobs").get());
  await assertFails(bobDb.collection("notifications").get());
  await assertFails(bobDb.collection("ratings").get());
});

test("Only hired applicants can submit one verified restaurant rating per application", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID)
    .firestore();
  const unauth = testEnv.unauthenticatedContext().firestore();
  const now = pastDate(4000);

  await assertSucceeds(
    adminDb.collection("jobs").doc("job_rate_1").set({
      restaurant: "مطعم بغداد",
      title: "شيف",
      city: "بغداد",
      shift: "دوام كامل",
      age: "25",
      salary: "900,000 د.ع",
      experience: "سنتين",
      notes: "",
      status: "published",
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    bobDb.collection("applications").doc("app_rate_1").set({
      jobId: "job_rate_1",
      jobTitle: "شيف",
      restaurant: "مطعم بغداد",
      applicantId: BOB_UID,
      applicantName: "حسن كريم",
      applicantPhone: "07801234567",
      bio: "خبرة بالمطبخ الشرقي",
      cvFileName: "بدون ملف",
      status: "submitted",
      createdAt: pastDate(3000),
    })
  );

  // Unhired applicant CANNOT rate yet
  await assertFails(
    bobDb.collection("ratings").doc("app_rate_1").set({
      applicationId: "app_rate_1",
      jobId: "job_rate_1",
      restaurant: "مطعم بغداد",
      reviewerId: BOB_UID,
      reviewerName: "حسن كريم",
      stars: 5,
      comment: "تعامل ممتاز",
      status: "published",
      createdAt: pastDate(2000),
    })
  );

  // Alice cannot mark Bob's application as hired
  await assertFails(
    aliceDb.collection("applications").doc("app_rate_1").update({
      status: "hired",
      hiredAt: pastDate(1500),
    })
  );

  // Bob (or Admin) marks hiring completed
  await assertSucceeds(
    bobDb.collection("applications").doc("app_rate_1").update({
      status: "hired",
      hiredAt: pastDate(1500),
    })
  );

  // Out-of-range stars (6) is rejected
  await assertFails(
    bobDb.collection("ratings").doc("app_rate_1").set({
      applicationId: "app_rate_1",
      jobId: "job_rate_1",
      restaurant: "مطعم بغداد",
      reviewerId: BOB_UID,
      reviewerName: "حسن كريم",
      stars: 6,
      comment: "ممتاز",
      status: "published",
      createdAt: pastDate(1000),
    })
  );

  // Valid verified rating after hiring succeeds
  await assertSucceeds(
    bobDb.collection("ratings").doc("app_rate_1").set({
      applicationId: "app_rate_1",
      jobId: "job_rate_1",
      restaurant: "مطعم بغداد",
      reviewerId: BOB_UID,
      reviewerName: "حسن كريم",
      stars: 5,
      comment: "بيئة عمل محترمة والتزام بالراتب",
      status: "published",
      createdAt: pastDate(1000),
    })
  );

  // Duplicate rating or client mutation is blocked
  await assertFails(
    bobDb.collection("ratings").doc("app_rate_1").update({ stars: 1 })
  );

  // Guests can read published ratings
  await assertSucceeds(unauth.collection("ratings").where("status", "==", "published").get());

  // Non-admin cannot delete ratings; Admin can moderate
  await assertFails(bobDb.collection("ratings").doc("app_rate_1").delete());
  await assertSucceeds(adminDb.collection("ratings").doc("app_rate_1").delete());
});

test("Users can save/update simplified CV and auto-attach cvSnapshot on job applications", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID)
    .firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "علي محمد",
      phone: "07801234567",
      city: "بغداد",
      favoriteJobIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice saves her simplified CV + uploaded file metadata
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      cvSpecialty: "شيف وطباخ",
      cvExperienceYears: "٣ - ٥ سنوات",
      cvSkills: "خبرة في إعداد المشويات والمقبلات الشرقية وإدارة المطبخ",
      cvAvailability: "دوام كامل",
      cvFileName: "ali_cv.pdf",
      cvFileUri: "content://com.android.providers.downloads.documents/document/42",
      updatedAt: pastDate(3000),
    })
  );

  // Bob cannot modify Alice's CV
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      cvSkills: "Hacked CV",
      updatedAt: pastDate(2000),
    })
  );

  // Oversized cvSkills (>400 chars) is rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      cvSkills: "م".repeat(405),
      updatedAt: pastDate(2000),
    })
  );

  // Admin publishes a job and Alice submits application with cvSnapshot
  await assertSucceeds(
    adminDb.collection("jobs").doc("job_cv_1").set({
      restaurant: "مطعم دجلة",
      title: "شيف مشويات",
      city: "بغداد",
      shift: "دوام كامل",
      age: "25",
      salary: "950,000 د.ع",
      experience: "3 سنوات",
      notes: "",
      status: "published",
      createdBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("applications").doc("app_cv_1").set({
      jobId: "job_cv_1",
      jobTitle: "شيف مشويات",
      restaurant: "مطعم دجلة",
      applicantId: ALICE_UID,
      applicantName: "علي محمد",
      applicantPhone: "07801234567",
      bio: "خبرة في إعداد المشويات والمقبلات الشرقية وإدارة المطبخ",
      cvFileName: "ali_cv.pdf",
      cvSnapshot: "التخصص: شيف وطباخ • الخبرة: ٣ - ٥ سنوات • الشفت المفضل: دوام كامل",
      status: "submitted",
      createdAt: pastDate(1000),
    })
  );

  // Marking application hired must preserve cvSnapshot
  await assertSucceeds(
    aliceDb.collection("applications").doc("app_cv_1").update({
      status: "hired",
      hiredAt: pastDate(500),
    })
  );
});

test("Arabic collections (الوظائف, إشعارات) and AppConfig allow public read and admin-only write", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Admin can write to الوظائف, إشعارات, and AppConfig
  await assertSucceeds(
    adminDb.collection("الوظائف").doc("job_ar_1").set({
      "العنوان": "شيف مشويات",
      "المطعم": "مطعم بغداد",
      "المدينة": "بغداد",
      "الراتب": "900,000 د.ع",
    })
  );
  await assertSucceeds(
    adminDb.collection("إشعارات").doc("notif_ar_1").set({
      "العنوان": "فرصة جديدة",
      "النص": "مطلوب شيف في بغداد",
    })
  );
  await assertSucceeds(
    adminDb.collection("AppConfig").doc("settings").set({
      appTitle: "وظائف المطاعم",
    })
  );

  // Unauthenticated / background JobNotificationService & signed-in non-admin users can read & list
  await assertSucceeds(unauthDb.collection("الوظائف").get());
  await assertSucceeds(unauthDb.collection("إشعارات").get());
  await assertSucceeds(unauthDb.collection("AppConfig").get());
  await assertSucceeds(aliceDb.collection("الوظائف").get());
  await assertSucceeds(aliceDb.collection("إشعارات").get());

  // Non-admin users and guests CANNOT write to الوظائف, إشعارات, or AppConfig
  await assertFails(
    unauthDb.collection("الوظائف").doc("job_hack").set({ title: "hack" })
  );
  await assertFails(
    aliceDb.collection("الوظائف").doc("job_hack").set({ title: "hack" })
  );
  await assertFails(
    aliceDb.collection("إشعارات").doc("notif_hack").set({ title: "hack" })
  );
  await assertFails(
    aliceDb.collection("AppConfig").doc("settings").set({ appTitle: "hack" })
  );
});
