const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const MANAGER_UID = "manager_123";
const MEMBER_UID = "member_456";
const OUTSIDER_UID = "outsider_789";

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

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(MANAGER_UID).get());
  await assertFails(unauthDb.collection("teams").where("memberUids", "array-contains", MANAGER_UID).get());
  await assertFails(unauthDb.collection("teamInvites").doc("TIM888").get());
  await assertFails(unauthDb.collection("teams").doc("team_1").collection("problems").get());
});

test("User profile enforces strict owner-only isolation and PII protection", async () => {
  const managerDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    managerDb.collection("users").doc(MANAGER_UID).set({
      userId: MANAGER_UID,
      displayName: "Budi Santoso",
      email: "budi@perusahaan.id",
      role: "MANAGER",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    managerDb.collection("users").doc(MANAGER_UID).update({
      activeTeamId: "team_1",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(outsiderDb.collection("users").doc(MANAGER_UID).get());
  await assertFails(outsiderDb.collection("users").doc(MANAGER_UID).update({ displayName: "Hacked", updatedAt: pastDate(500) }));
  await assertFails(managerDb.collection("users").doc(MANAGER_UID).update({ isAdmin: true, updatedAt: pastDate(500) }));
});

test("Manager can create team & invite, join via code, and enforce query alignment", async () => {
  const managerDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    managerDb.collection("teams").doc("team_1").set({
      managerUid: MANAGER_UID,
      name: "Tim Produk Alpha",
      department: "Produk",
      joinCode: "ALPHA9",
      targetProductivity: 88,
      memberUids: [MANAGER_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    managerDb.collection("teamInvites").doc("ALPHA9").set({
      teamId: "team_1",
      teamName: "Tim Produk Alpha",
      managerUid: MANAGER_UID,
      createdAt: created,
    })
  );

  await assertFails(memberDb.collection("teamInvites").get());
  await assertSucceeds(memberDb.collection("teamInvites").doc("ALPHA9").get());

  await assertFails(managerDb.collection("teams").get());
  await assertSucceeds(managerDb.collection("teams").where("memberUids", "array-contains", MANAGER_UID).get());

  await assertSucceeds(
    memberDb.collection("teams").doc("team_1").update({
      memberUids: [MANAGER_UID, MEMBER_UID],
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(outsiderDb.collection("teams").doc("team_1").get());
  await assertFails(memberDb.collection("teams").doc("team_1").update({ name: "Hijacked", updatedAt: pastDate(500) }));
});

test("Team members, tasks, and activity logs enforce RBAC & schema parity", async () => {
  const managerDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const memberDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const created = pastDate(10000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("teams").doc("team_1").set({
      managerUid: MANAGER_UID,
      name: "Tim Teknik",
      department: "Engineering",
      joinCode: "ENG101",
      targetProductivity: 85,
      memberUids: [MANAGER_UID, MEMBER_UID],
      createdAt: created,
      updatedAt: created,
    });
  });

  await assertSucceeds(
    managerDb.collection("teams").doc("team_1").collection("members").doc(MEMBER_UID).set({
      teamId: "team_1",
      managerUid: MANAGER_UID,
      linkedUid: MEMBER_UID,
      displayName: "Sari Dewi",
      roleTitle: "FLM Engineer",
      department: "Engineering",
      workStatus: "ONLINE",
      currentTaskTitle: "Standby Dispatch",
      productivityScore: 86,
      tasksCompletedToday: 3,
      tasksAssignedCount: 5,
      focusMinutesToday: 145,
      slaOnTimeRate: 94,
      avatarColorIndex: 1,
      memberUids: [MANAGER_UID, MEMBER_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    memberDb.collection("teams").doc("team_1").collection("members").doc(MEMBER_UID).update({
      workStatus: "FOCUS",
      focusMinutesToday: 175,
      productivityScore: 91,
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    memberDb.collection("teams").doc("team_1").collection("members").doc(MEMBER_UID).update({
      slaOnTimeRate: 100,
      updatedAt: pastDate(500),
    })
  );
});

test("MasterProblem sync, FLM dispatch, closure, terminal locking, and sanggahan recap enforce zero-trust rules", async () => {
  const managerDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const flmDb = testEnv.authenticatedContext(MEMBER_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const created = pastDate(10000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("teams").doc("team_1").set({
      managerUid: MANAGER_UID,
      name: "Tim FLM Jabodetabek",
      department: "Operasional",
      joinCode: "FLM202",
      targetProductivity: 90,
      memberUids: [MANAGER_UID, MEMBER_UID],
      createdAt: created,
      updatedAt: created,
    });
  });

  // Member cannot directly create synced master problems (manager-only)
  await assertFails(
    flmDb.collection("teams").doc("team_1").collection("problems").doc("prob_1").set({
      teamId: "team_1",
      managerUid: MANAGER_UID,
      ticketCode: "INC-001",
      terminalId: "ATM-JKT-01",
      locationName: "KC Sudirman",
      category: "Listrik / UPS",
      severity: "CRITICAL",
      problemSummary: "Terminal offline karena listrik padam",
      syncSource: "API_SYNC",
      dispatchStatus: "OPEN",
      assignedFlmId: "",
      assignedFlmName: "",
      assignedFlmUid: "",
      slaTargetMinutes: 120,
      elapsedMinutes: 0,
      openedAtMillis: Date.now() - 3600000,
      dispatchedAtMillis: 0,
      closedAtMillis: 0,
      resolutionCode: "NONE",
      resolutionNotes: "",
      sanggahanEligible: false,
      sanggahanStatus: "NONE",
      sanggahanReason: "",
      evidenceRef: "",
      memberUids: [MANAGER_UID, MEMBER_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Manager syncs master problem & logs SyncLog
  await assertSucceeds(
    managerDb.collection("teams").doc("team_1").collection("problems").doc("prob_1").set({
      teamId: "team_1",
      managerUid: MANAGER_UID,
      ticketCode: "INC-001",
      terminalId: "ATM-JKT-01",
      locationName: "KC Sudirman",
      category: "Listrik / UPS",
      severity: "CRITICAL",
      problemSummary: "Terminal offline karena listrik padam",
      syncSource: "API_SYNC",
      dispatchStatus: "OPEN",
      assignedFlmId: "",
      assignedFlmName: "",
      assignedFlmUid: "",
      slaTargetMinutes: 120,
      elapsedMinutes: 0,
      openedAtMillis: Date.now() - 3600000,
      dispatchedAtMillis: 0,
      closedAtMillis: 0,
      resolutionCode: "NONE",
      resolutionNotes: "",
      sanggahanEligible: false,
      sanggahanStatus: "NONE",
      sanggahanReason: "",
      evidenceRef: "",
      memberUids: [MANAGER_UID, MEMBER_UID],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    managerDb.collection("teams").doc("team_1").collection("syncLogs").doc("sync_1").set({
      teamId: "team_1",
      managerUid: MANAGER_UID,
      actorUid: MANAGER_UID,
      syncSource: "API_SYNC",
      sourceLabel: "monitoring.internal/api/problems",
      importedCount: 1,
      skippedCount: 0,
      memberUids: [MANAGER_UID, MEMBER_UID],
      createdAt: created,
    })
  );

  // Aligned list query succeeds; unfiltered list fails
  await assertSucceeds(
    flmDb.collection("teams").doc("team_1").collection("problems")
      .where("memberUids", "array-contains", MEMBER_UID).get()
  );
  await assertFails(flmDb.collection("teams").doc("team_1").collection("problems").get());
  await assertFails(outsiderDb.collection("teams").doc("team_1").collection("problems").doc("prob_1").get());

  // Manager dispatches problem to FLM engineer
  await assertSucceeds(
    managerDb.collection("teams").doc("team_1").collection("problems").doc("prob_1").update({
      dispatchStatus: "DISPATCHED",
      assignedFlmId: MEMBER_UID,
      assignedFlmName: "Sari Dewi",
      assignedFlmUid: MEMBER_UID,
      dispatchedAtMillis: Date.now() - 1800000,
      updatedAt: pastDate(2000),
    })
  );

  // Assigned FLM engineer marks ON_SITE and then closes with POWER_OUTAGE_PLN (eligible for sanggahan)
  await assertSucceeds(
    flmDb.collection("teams").doc("team_1").collection("problems").doc("prob_1").update({
      dispatchStatus: "ON_SITE",
      updatedAt: pastDate(1500),
    })
  );

  await assertSucceeds(
    flmDb.collection("teams").doc("team_1").collection("problems").doc("prob_1").update({
      dispatchStatus: "CLOSED",
      elapsedMinutes: 145,
      closedAtMillis: Date.now() - 1000,
      resolutionCode: "POWER_OUTAGE_PLN",
      resolutionNotes: "Listrik gedung padam total sejak pukul 08:00 WIB",
      sanggahanEligible: true,
      sanggahanStatus: "DRAFT",
      sanggahanReason: "Keterlambatan SLA disebabkan pemadaman PLN area Sudirman",
      evidenceRef: "BA-PLN-2026-01",
      updatedAt: pastDate(800),
    })
  );

  // Terminal state lock: FLM cannot modify CLOSED problem; manager can approve sanggahan
  await assertFails(
    flmDb.collection("teams").doc("team_1").collection("problems").doc("prob_1").update({
      resolutionNotes: "Ubah catatan setelah tutup",
      updatedAt: pastDate(400),
    })
  );

  await assertSucceeds(
    managerDb.collection("teams").doc("team_1").collection("problems").doc("prob_1").update({
      sanggahanStatus: "SUBMITTED",
      sanggahanReason: "Diajukan ke master monitoring dengan lampiran BA-PLN-2026-01",
      updatedAt: pastDate(200),
    })
  );
});
