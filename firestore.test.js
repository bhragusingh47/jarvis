const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validMemoryPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId,
    category: "Preference",
    content: "Prefers concise bilingual replies in English and Hindi.",
    source: "manual",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validTaskPayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId,
    title: "Prepare Q2 briefing",
    description: "Review project milestones and send summary.",
    priority: "High",
    dueDate: "2026-12-25",
    dueTime: "14:30",
    dueAtMillis: Date.now() + 86400000,
    reminderEnabled: true,
    completed: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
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

test("Authenticated owner: valid Kotlin create, get, list query, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const memRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("memories")
    .doc("mem_1");

  // Create matching FirestoreMemoryRepository create payload (NO @DocumentId `id` field)
  await assertSucceeds(memRef.set(validMemoryPayload(ALICE_UID)));

  // Get single doc
  const snap = await assertSucceeds(memRef.get());
  assert.equal(snap.exists, true);
  assert.equal(snap.data().category, "Preference");

  // List with exact repository orderBy query
  const listSnap = await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("memories")
      .orderBy("updatedAt", "desc")
      .get()
  );
  assert.equal(listSnap.size, 1);

  // Partial update preserving immutable userId & createdAt
  await assertSucceeds(
    memRef.update({
      category: "Goal",
      content: "Build daily deep work habit at 7 AM.",
      source: "chat_approved",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete
  await assertSucceeds(memRef.delete());
});

test("Unauthenticated user: cannot read, list, create, update, or delete memories", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("memories")
      .doc("mem_1")
      .set(validMemoryPayload(ALICE_UID, { category: "Name", content: "My name is Aarav." }));
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const colRef = unauthDb.collection("users").doc(ALICE_UID).collection("memories");
  const memRef = colRef.doc("mem_1");

  await assertFails(memRef.get());
  await assertFails(colRef.get());
  await assertFails(colRef.doc("mem_2").set(validMemoryPayload(ALICE_UID)));
  await assertFails(
    memRef.update({ content: "Unauthorized edit", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(memRef.delete());
});

test("Authenticated user: cannot access or mutate another user's private memories", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("memories")
      .doc("bob_mem")
      .set(
        validMemoryPayload(BOB_UID, {
          category: "Important Info",
          content: "Flight to Delhi next Tuesday.",
          source: "chat_approved",
        })
      );
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobColRef = aliceDb.collection("users").doc(BOB_UID).collection("memories");
  const bobMemRef = bobColRef.doc("bob_mem");

  await assertFails(bobMemRef.get());
  await assertFails(bobColRef.get());
  await assertFails(bobColRef.doc("injected").set(validMemoryPayload(ALICE_UID)));
  await assertFails(
    bobMemRef.update({ content: "Tampered", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(bobMemRef.delete());
});

test("Schema validation: rejects invalid fields, oversized strings, future timestamps, extra keys, and immutable edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const colRef = aliceDb.collection("users").doc(ALICE_UID).collection("memories");

  // Mismatched userId inside payload
  await assertFails(colRef.doc("bad_uid").set(validMemoryPayload(BOB_UID)));

  // Invalid category
  await assertFails(
    colRef.doc("bad_cat").set(validMemoryPayload(ALICE_UID, { category: "Secrets" }))
  );

  // Empty content
  await assertFails(
    colRef.doc("empty_content").set(validMemoryPayload(ALICE_UID, { content: "" }))
  );

  // Oversized content (> 500 chars)
  await assertFails(
    colRef.doc("long_content").set(validMemoryPayload(ALICE_UID, { content: "a".repeat(501) }))
  );

  // Invalid source
  await assertFails(
    colRef.doc("bad_source").set(validMemoryPayload(ALICE_UID, { source: "auto_scraped" }))
  );

  // Tampered future timestamp (> request.time)
  await assertFails(
    colRef
      .doc("future_ts")
      .set(validMemoryPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Extra unexpected key (such as @DocumentId `id`)
  await assertFails(
    colRef.doc("extra_id").set(validMemoryPayload(ALICE_UID, { id: "extra_id" }))
  );

  // Immutable userId & createdAt on update
  const validRef = colRef.doc("valid_mem");
  await assertSucceeds(validRef.set(validMemoryPayload(ALICE_UID)));

  await assertFails(
    validRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    validRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Default deny: denies access to unlisted collections", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("memories").doc("global_1").get());
  await assertFails(
    aliceDb.collection("memories").doc("global_1").set(validMemoryPayload(ALICE_UID))
  );
  await assertFails(aliceDb.collection("tasks").doc("global_task").get());
  await assertFails(
    aliceDb.collection("tasks").doc("global_task").set(validTaskPayload(ALICE_UID))
  );
});

test("Tasks owner CRUD: valid create, get, orderBy/completed query, edit, complete, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tasksCol = aliceDb.collection("users").doc(ALICE_UID).collection("tasks");
  const taskRef = tasksCol.doc("task_1");

  await assertSucceeds(taskRef.set(validTaskPayload(ALICE_UID)));

  const snap = await assertSucceeds(taskRef.get());
  assert.equal(snap.exists, true);
  assert.equal(snap.data().priority, "High");

  // Exact repository list query
  const listSnap = await assertSucceeds(
    tasksCol.orderBy("updatedAt", "desc").get()
  );
  assert.equal(listSnap.size, 1);

  // Edit task fields while preserving immutable userId & createdAt
  await assertSucceeds(
    taskRef.update({
      title: "Prepare Q2 final briefing",
      priority: "Medium",
      dueDate: "2026-12-26",
      dueTime: "09:15",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mark task complete
  await assertSucceeds(
    taskRef.update({
      completed: true,
      updatedAt: new Date(Date.now() - 250),
    })
  );

  // Exact repository clearCompletedTasks query
  const doneSnap = await assertSucceeds(
    tasksCol.where("completed", "==", true).get()
  );
  assert.equal(doneSnap.size, 1);

  // Delete task
  await assertSucceeds(taskRef.delete());
});

test("Tasks isolation: unauthenticated and cross-user access to tasks fail", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("tasks")
      .doc("bob_task")
      .set(validTaskPayload(BOB_UID));
  });

  const unauthCol = testEnv.unauthenticatedContext().firestore()
    .collection("users").doc(BOB_UID).collection("tasks");
  await assertFails(unauthCol.doc("bob_task").get());
  await assertFails(unauthCol.get());
  await assertFails(unauthCol.doc("new_task").set(validTaskPayload(BOB_UID)));

  const aliceCol = testEnv.authenticatedContext(ALICE_UID).firestore()
    .collection("users").doc(BOB_UID).collection("tasks");
  await assertFails(aliceCol.doc("bob_task").get());
  await assertFails(aliceCol.get());
  await assertFails(aliceCol.doc("injected").set(validTaskPayload(ALICE_UID)));
  await assertFails(
    aliceCol.doc("bob_task").update({ completed: true, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(aliceCol.doc("bob_task").delete());
});

test("Tasks schema validation: rejects invalid priority, bad date/time format, negative dueAtMillis, extra keys, and immutable edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const tasksCol = aliceDb.collection("users").doc(ALICE_UID).collection("tasks");

  await assertFails(tasksCol.doc("t_empty_title").set(validTaskPayload(ALICE_UID, { title: "" })));
  await assertFails(tasksCol.doc("t_long_title").set(validTaskPayload(ALICE_UID, { title: "x".repeat(161) })));
  await assertFails(tasksCol.doc("t_bad_prio").set(validTaskPayload(ALICE_UID, { priority: "Urgent" })));
  await assertFails(tasksCol.doc("t_bad_date").set(validTaskPayload(ALICE_UID, { dueDate: "tomorrow" })));
  await assertFails(tasksCol.doc("t_bad_time").set(validTaskPayload(ALICE_UID, { dueTime: "25:99" })));
  await assertFails(tasksCol.doc("t_neg_ms").set(validTaskPayload(ALICE_UID, { dueAtMillis: -1 })));
  await assertFails(tasksCol.doc("t_extra_id").set(validTaskPayload(ALICE_UID, { id: "t_extra_id" })));

  // Unscheduled task (empty strings + 0 dueAtMillis) succeeds
  const validRef = tasksCol.doc("t_unscheduled");
  await assertSucceeds(
    validRef.set(
      validTaskPayload(ALICE_UID, {
        dueDate: "",
        dueTime: "",
        dueAtMillis: 0,
        reminderEnabled: false,
      })
    )
  );

  await assertFails(
    validRef.update({ userId: BOB_UID, updatedAt: new Date(Date.now() - 400) })
  );
  await assertFails(
    validRef.update({ createdAt: new Date(Date.now() - 400), updatedAt: new Date(Date.now() - 400) })
  );
});
