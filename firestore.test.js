const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DOCTOR_UID = "doctor_uid_1";
const DOCTOR_EMAIL = "doctor@clinic.example";
const STAFF_UID = "staff_uid_2";
const STAFF_EMAIL = "dr.ayesha@clinic.org";
const STRANGER_UID = "stranger_uid_3";
const STRANGER_EMAIL = "random.stranger@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validPatientPayload(uid, email, version = 1, createdAt = new Date(Date.now() - 5000)) {
  return {
    clinicId: "main_clinic",
    mrn: "MR-2026-001",
    nameEn: "Muhammad Ali",
    nameUr: "محمد علی",
    ageYears: 42,
    gender: "Male",
    phone: "+92-300-1234567",
    diagnosisEn: "Seasonal allergic rhinitis",
    diagnosisUr: "موسمی الرجی اور زکام",
    prescriptionEn: "Cetirizine 10mg once daily at bedtime for 7 days",
    prescriptionUr: "سیٹرازین 10 ملی گرام روزانہ رات سوتے وقت 7 دن",
    notes: "Follow up in 1 week",
    version,
    createdByUid: uid,
    lastEditedByUid: uid,
    lastEditedByEmail: email,
    lastEditedDeviceId: "device_abc123",
    createdAt,
    updatedAt: new Date(Date.now() - 1000),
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

test("Unauthenticated user cannot read or write approved_emails or patients", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("patients").where("clinicId", "==", "main_clinic").get());
  await assertFails(unauthDb.collection("approved_emails").doc(STAFF_EMAIL).get());
  await assertFails(
    unauthDb.collection("patients").doc("patient_1").set(validPatientPayload(DOCTOR_UID, DOCTOR_EMAIL))
  );
});

test("Email spoofing test: unverified doctor email is denied", async () => {
  const spoofedDb = testEnv
    .authenticatedContext(DOCTOR_UID, { email: DOCTOR_EMAIL, email_verified: false })
    .firestore();
  await assertFails(
    spoofedDb.collection("patients").where("clinicId", "==", "main_clinic").get()
  );
  await assertFails(
    spoofedDb.collection("approved_emails").get()
  );
});

test("Unapproved email cannot access patients or approve themselves", async () => {
  const strangerDb = testEnv
    .authenticatedContext(STRANGER_UID, { email: STRANGER_EMAIL, email_verified: true })
    .firestore();

  await assertFails(
    strangerDb.collection("patients").where("clinicId", "==", "main_clinic").get()
  );
  await assertFails(
    strangerDb.collection("patients").doc("p1").set(validPatientPayload(STRANGER_UID, STRANGER_EMAIL))
  );
  await assertFails(
    strangerDb.collection("approved_emails").doc(STRANGER_EMAIL).set({
      email: STRANGER_EMAIL,
      displayName: "Hacker",
      role: "doctor",
      active: true,
      addedByUid: STRANGER_UID,
      addedByEmail: STRANGER_EMAIL,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Doctor admin can approve staff email, and approved staff can read/create/update patients", async () => {
  const seedNow = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("approved_emails").doc(DOCTOR_EMAIL).set({
      email: DOCTOR_EMAIL,
      displayName: "Dr. Aftab",
      role: "doctor",
      active: true,
      addedByUid: "bootstrap",
      addedByEmail: DOCTOR_EMAIL,
      createdAt: seedNow,
      updatedAt: seedNow,
    });
  });

  const doctorDb = testEnv
    .authenticatedContext(DOCTOR_UID, { email: DOCTOR_EMAIL, email_verified: true })
    .firestore();
  const staffDb = testEnv
    .authenticatedContext(STAFF_UID, { email: STAFF_EMAIL, email_verified: true })
    .firestore();

  // Before approval, staff is denied
  await assertFails(staffDb.collection("patients").where("clinicId", "==", "main_clinic").get());

  // Doctor approves staff email
  const now = new Date(Date.now() - 2000);
  await assertSucceeds(
    doctorDb.collection("approved_emails").doc(STAFF_EMAIL).set({
      email: STAFF_EMAIL,
      displayName: "Dr. Ayesha",
      role: "staff",
      active: true,
      addedByUid: DOCTOR_UID,
      addedByEmail: DOCTOR_EMAIL,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Staff can check their own approval doc, cannot list all approved_emails, cannot read others
  await assertSucceeds(staffDb.collection("approved_emails").doc(STAFF_EMAIL).get());
  await assertFails(staffDb.collection("approved_emails").get());
  await assertFails(staffDb.collection("approved_emails").doc(STRANGER_EMAIL).get());

  // Staff can create and query patients with clinicId == 'main_clinic'
  const created = new Date(Date.now() - 5000);
  await assertSucceeds(
    staffDb.collection("patients").doc("patient_1").set(
      validPatientPayload(STAFF_UID, STAFF_EMAIL, 1, created)
    )
  );
  await assertSucceeds(
    staffDb.collection("patients").where("clinicId", "==", "main_clinic").get()
  );

  // Unfiltered list query fails
  await assertFails(staffDb.collection("patients").get());

  // Versioned partial update (version 1 -> 2) succeeds
  await assertSucceeds(
    staffDb.collection("patients").doc("patient_1").update({
      diagnosisEn: "Updated diagnosis",
      version: 2,
      lastEditedByUid: STAFF_UID,
      lastEditedByEmail: STAFF_EMAIL,
      lastEditedDeviceId: "device_abc123",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Stale/skipped version update (version 2 -> 2 or 2 -> 4) fails
  await assertFails(
    staffDb.collection("patients").doc("patient_1").update({
      diagnosisEn: "Overwrite attempt",
      version: 2,
      lastEditedByUid: STAFF_UID,
      lastEditedByEmail: STAFF_EMAIL,
      lastEditedDeviceId: "device_other",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Shadow update, ghost id field, immutable field tamper, and revoked staff are denied", async () => {
  const seedNow = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("approved_emails").doc(DOCTOR_EMAIL).set({
      email: DOCTOR_EMAIL,
      displayName: "Dr. Aftab",
      role: "doctor",
      active: true,
      addedByUid: "bootstrap",
      addedByEmail: DOCTOR_EMAIL,
      createdAt: seedNow,
      updatedAt: seedNow,
    });
  });

  const doctorDb = testEnv
    .authenticatedContext(DOCTOR_UID, { email: DOCTOR_EMAIL, email_verified: true })
    .firestore();
  const staffDb = testEnv
    .authenticatedContext(STAFF_UID, { email: STAFF_EMAIL, email_verified: true })
    .firestore();

  const now = new Date(Date.now() - 5000);
  await assertSucceeds(
    doctorDb.collection("approved_emails").doc(STAFF_EMAIL).set({
      email: STAFF_EMAIL,
      displayName: "Dr. Ayesha",
      role: "staff",
      active: true,
      addedByUid: DOCTOR_UID,
      addedByEmail: DOCTOR_EMAIL,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject payload containing @DocumentId 'id' field
  const withId = validPatientPayload(DOCTOR_UID, DOCTOR_EMAIL, 1, now);
  withId.id = "patient_bad";
  await assertFails(doctorDb.collection("patients").doc("patient_bad").set(withId));

  // Valid create
  await assertSucceeds(
    doctorDb.collection("patients").doc("patient_ok").set(
      validPatientPayload(DOCTOR_UID, DOCTOR_EMAIL, 1, now)
    )
  );

  // Reject immutable createdByUid tamper
  await assertFails(
    doctorDb.collection("patients").doc("patient_ok").update({
      createdByUid: STAFF_UID,
      version: 2,
      lastEditedByUid: DOCTOR_UID,
      lastEditedByEmail: DOCTOR_EMAIL,
      lastEditedDeviceId: "device_1",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Revoke staff access -> immediately denied
  await assertSucceeds(
    doctorDb.collection("approved_emails").doc(STAFF_EMAIL).update({
      active: false,
      addedByEmail: DOCTOR_EMAIL,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    staffDb.collection("patients").where("clinicId", "==", "main_clinic").get()
  );
});
