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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("experiences").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("resumes").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("photos").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("applications").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("saved_jobs").get());
  await assertFails(unauthDb.collection("community_jobs").where("status", "==", "OPEN").get());
  await assertFails(
    unauthDb.collection("community_jobs").doc("job_1").set({
      posterId: ALICE_UID,
      posterName: "Alice",
      title: "Agronomist",
      company: "Green Farm",
      country: "Nigeria",
      location: "Kano",
      category: "Agriculture",
      jobType: "Full-time",
      description: "Lead sustainable crop production.",
      feeAmount: 0,
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("UserProfile: owner create/update succeeds; cross-user, ghost fields, and list fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Adaeze Okafor",
      email: "adaeze@example.com",
      emailVerified: true,
      country: "Nigeria",
      skills: ["Kotlin", "Agritech"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      headline: "Software & Agritech Engineer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List on /users denied (PII isolation)
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      fullName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field & immutable createdAt change
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("WorkExperience, ResumeDocument, ProfilePhoto: owner CRUD succeeds; cross-user fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("experiences").doc("exp_1").set({
      userId: ALICE_UID,
      jobTitle: "Curriculum Specialist",
      company: "Lagos STEM Academy",
      country: "Nigeria",
      category: "Education",
      startDate: "Jan 2022",
      currentlyWorking: true,
      description: "Designed secondary STEM curricula.",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("experiences").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("experiences").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("resumes").doc("res_1").set({
      userId: ALICE_UID,
      fileName: "Adaeze_CV.pdf",
      mimeType: "application/pdf",
      sizeBytes: 124500,
      summaryText: "5 years experience in Tech & Education",
      primaryResume: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("resumes").doc("res_1").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("photos").doc("photo_1").set({
      userId: ALICE_UID,
      title: "Degree Certificate",
      photoType: "CREDENTIAL",
      imageBase64: "dGVzdGltYWdl",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("photos").doc("photo_bad").set({
      userId: ALICE_UID,
      title: "Bad Type",
      photoType: "INVALID_TYPE",
      imageBase64: "dGVzdGltYWdl",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("JobApplication & SavedJob: $0 fee invariant and terminal lock enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Paid application rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("applications").doc("app_paid").set({
      userId: ALICE_UID,
      jobId: "job_1",
      jobTitle: "Android Engineer",
      company: "GlobalTech",
      country: "United States",
      category: "Tech",
      feeAmount: 25,
      status: "SUBMITTED",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Free application ($0) succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("applications").doc("app_1").set({
      userId: ALICE_UID,
      jobId: "job_1",
      jobTitle: "Android Engineer",
      company: "GlobalTech",
      country: "United States",
      category: "Tech",
      resumeId: "res_1",
      resumeFileName: "Adaeze_CV.pdf",
      coverNote: "Excited to contribute!",
      feeAmount: 0,
      status: "SUBMITTED",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Withdraw locks further updates
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("applications").doc("app_1").update({
      status: "WITHDRAWN",
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("applications").doc("app_1").update({
      status: "SUBMITTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // SavedJob create & delete
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_jobs").doc("job_1").set({
      userId: ALICE_UID,
      jobId: "job_1",
      title: "Android Engineer",
      company: "GlobalTech",
      country: "United States",
      location: "Austin, TX",
      category: "Tech",
      jobType: "Full-time",
      source: "OpenHire",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_jobs").doc("job_1").delete()
  );
});

test("CommunityJob: filtered list succeeds, unfiltered fails, poster-only update/delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("community_jobs").doc("cjob_1").set({
      posterId: ALICE_UID,
      posterName: "Adaeze Okafor",
      title: "Precision Irrigation Agronomist",
      company: "NaijaHarvest Farms",
      country: "Nigeria",
      location: "Abuja, Nigeria",
      category: "Agriculture",
      jobType: "Full-time",
      salaryText: "₦450,000/month",
      description: "Manage solar-powered drip irrigation systems across 200 hectares.",
      feeAmount: 0,
      status: "OPEN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Unfiltered list query MUST fail
  await assertFails(bobDb.collection("community_jobs").get());

  // Filtered query matching Kotlin repository MUST succeed
  await assertSucceeds(
    bobDb.collection("community_jobs").where("status", "==", "OPEN").get()
  );

  // Non-poster cannot edit or delete
  await assertFails(
    bobDb.collection("community_jobs").doc("cjob_1").update({
      title: "Tampered",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("community_jobs").doc("cjob_1").delete());

  // Poster can update and close
  await assertSucceeds(
    aliceDb.collection("community_jobs").doc("cjob_1").update({
      status: "CLOSED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Once CLOSED, cannot reopen (terminal lock)
  await assertFails(
    aliceDb.collection("community_jobs").doc("cjob_1").update({
      status: "OPEN",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("SyncedJob: auto-published create & filtered list succeed; unfiltered list and mutation fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("synced_jobs").doc("himalayas_101").set({
      publisherId: ALICE_UID,
      jobId: "himalayas_101",
      title: "Cloud Infrastructure Engineer",
      company: "GlobalScale",
      country: "United States",
      location: "Remote - US & Nigeria",
      category: "Tech",
      jobType: "Remote",
      salaryText: "$120,000",
      description: "Build resilient global cloud systems.",
      applyUrl: "https://example.com/apply",
      source: "Himalayas",
      postedDateLabel: "2026-12-12",
      feeAmount: 0,
      status: "OPEN",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    bobDb.collection("synced_jobs").where("status", "==", "OPEN").get()
  );

  // Unauthenticated & unfiltered reads rejected
  await assertFails(unauthDb.collection("synced_jobs").where("status", "==", "OPEN").get());
  await assertFails(bobDb.collection("synced_jobs").get());

  // Cannot tamper or delete auto-published jobs
  await assertFails(
    aliceDb.collection("synced_jobs").doc("himalayas_101").update({
      title: "Edited",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("synced_jobs").doc("himalayas_101").delete());
});

