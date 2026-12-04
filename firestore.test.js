const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_director_1";
const BOB_UID = "bob_director_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function buildProjectPayload(uid, ts) {
  return {
    userId: uid,
    title: "Mother's Old Letter",
    prompt: "Create a Bengali cinematic short film about a mother's old letter.",
    language: "bn",
    visualStyle: "Cinematic",
    status: "RUNNING",
    storySummary: "An old letter found in an attic reveals a quiet sacrifice.",
    scriptText: "SCENE 1: Rain against wooden shutters.",
    animationPlan: "Slow dolly-in across desk.",
    editingHandoffFormat: "CapCut",
    editingNotes: "Warm amber LUT and subtle room tone.",
    thumbnailConcept: "Close-up of weathered letter under warm lamp.",
    productionReport: "All 14 steps audited.",
    currentStepIndex: 1,
    pipelineStepStatuses: [
      "COMPLETED", "RUNNING", "IDLE", "IDLE", "IDLE", "IDLE", "IDLE",
      "IDLE", "IDLE", "IDLE", "IDLE", "IDLE", "IDLE", "IDLE",
    ],
    createdAt: ts,
    updatedAt: ts,
  };
}

function buildScenePayload(uid, projectId, ts) {
  return {
    userId: uid,
    projectId: projectId,
    sceneNumber: 1,
    title: "The Wooden Box",
    narration: "বর্ষার বিকেলে পুরনো কাঠের বাক্সটি খোলা হলো।",
    dialogue: "মা, এই চিঠিটা কার?",
    visualDescription: "Warm golden light hitting a dusty trunk in an old Dhaka house.",
    animationNotes: "Gentle handheld drift, 24fps film grain.",
    videoPrompt: "Cinematic 4k, elderly hands opening a wooden box, warm lamp light",
    flowPrompt: "Google Flow: slow dolly-in, warm tungsten interior, dramatic shadows",
    durationSeconds: 8,
    transition: "Cross Dissolve",
    captionText: "বর্ষার বিকেলে পুরনো বাক্স...",
    voiceStatus: "IDLE",
    videoStatus: "WAITING_CONNECTION",
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated user: denied across all 6 studio collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1").set(buildProjectPayload(ALICE_UID, ts))
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/projects/proj_1/scenes`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/characters`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/assets`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/agentTasks`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/chatMessages`).get());
});

test("Cross-user isolation: Alice cannot read, list, create, update, or delete Bob's data", async () => {
  const ts = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${BOB_UID}/projects/bob_proj`).set(buildProjectPayload(BOB_UID, ts));
    await db.doc(`users/${BOB_UID}/projects/bob_proj/scenes/scene_1`).set(buildScenePayload(BOB_UID, "bob_proj", ts));
    await db.doc(`users/${BOB_UID}/characters/char_1`).set({
      userId: BOB_UID,
      projectId: "bob_proj",
      name: "Ananya",
      role: "Protagonist",
      personality: "Reflective",
      appearancePrompt: "Bengali woman in cotton sari",
      voiceStyle: "Warm alto",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/projects`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/projects/bob_proj`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/projects/bob_proj`).update({ title: "Hijacked", updatedAt: ts }));
  await assertFails(aliceDb.doc(`users/${BOB_UID}/projects/bob_proj`).delete());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/projects/bob_proj/scenes/scene_1`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/characters`).get());
});

test("Projects: owner create, list, partial update, delete + validation & @DocumentId checks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const projRef = aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_1");

  // Valid Kotlin toCreateMap write
  await assertSucceeds(projRef.set(buildProjectPayload(ALICE_UID, created)));

  // List matches StudioRepository.observeProjects
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).get());

  // Partial update matching StudioRepository.updateProjectFields
  await assertSucceeds(
    projRef.update({
      title: "Updated Film Title",
      status: "COMPLETED",
      currentStepIndex: 12,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId 'id' key on fresh doc
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_bad_id").set({
      ...buildProjectPayload(ALICE_UID, created),
      id: "proj_bad_id",
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    projRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_future").set(
      buildProjectPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Reject invalid language or status
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/projects`).doc("proj_bad_lang").set({
      ...buildProjectPayload(ALICE_UID, created),
      language: "fr",
    })
  );
});

test("Scenes: requires existing parent project, supports optional paths, rejects immutable projectId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 10000);

  // Scene under non-existent project must fail
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/missing_proj/scenes/scene_1`)
      .set(buildScenePayload(ALICE_UID, "missing_proj", ts))
  );

  // Create parent project first
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`).set(buildProjectPayload(ALICE_UID, ts))
  );

  const sceneRef = aliceDb.doc(`users/${ALICE_UID}/projects/proj_1/scenes/scene_1`);
  await assertSucceeds(sceneRef.set(buildScenePayload(ALICE_UID, "proj_1", ts)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects/proj_1/scenes`).get());

  // Partial update adding localAudioPath (omitted on create)
  await assertSucceeds(
    sceneRef.update({
      voiceStatus: "COMPLETED",
      localAudioPath: "/data/user/0/com.aistudio/files/scene_1.wav",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot mutate projectId
  await assertFails(
    sceneRef.update({
      projectId: "other_proj",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Characters, Assets, AgentTasks & ChatMessages: exact Kotlin maps and updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 10000);

  // Character (with null optional fields omitted, matching StudioCharacter.toCreateMap)
  const charRef = aliceDb.doc(`users/${ALICE_UID}/characters/char_1`);
  await assertSucceeds(
    charRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      name: "Rahim",
      role: "Son",
      personality: "Nostalgic and gentle",
      appearancePrompt: "Young Bengali man in linen kurta",
      voiceStyle: "Calm baritone",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    charRef.update({
      localImagePath: "/data/files/char_1.png",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/characters`).get());

  // Asset
  const assetRef = aliceDb.doc(`users/${ALICE_UID}/assets/asset_1`);
  await assertSucceeds(
    assetRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      assetType: "THUMBNAIL",
      title: "Thumbnail 16:9",
      promptOrSource: "Warm lantern light on letter",
      providerName: "Gemini Nano Banana 2.1",
      localFilePath: "/data/files/thumb.png",
      mimeType: "image/png",
      aspectRatio: "16:9",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/assets/asset_bad`).set({
      userId: ALICE_UID,
      projectId: "proj_1",
      assetType: "UNKNOWN_TYPE",
      title: "Bad Asset",
      promptOrSource: "x",
      providerName: "x",
      localFilePath: "/x",
      mimeType: "text/plain",
      aspectRatio: "1:1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // AgentTask
  const taskRef = aliceDb.doc(`users/${ALICE_UID}/agentTasks/task_1`);
  await assertSucceeds(
    taskRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      agentId: "SCRIPT",
      title: "Generate Bengali Script",
      description: "Divide story into 4 cinematic scenes",
      status: "QUEUED",
      requiresApproval: false,
      approved: true,
      retryCount: 0,
      outputSummary: "",
      errorMessage: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    taskRef.update({
      status: "COMPLETED",
      retryCount: 1,
      outputSummary: "Completed 4 scenes",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // ChatMessage
  const msgRef = aliceDb.doc(`users/${ALICE_UID}/chatMessages/msg_1`);
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      role: "USER",
      senderLabel: "Director",
      text: "একটি বাংলা সিনেম্যাটিক স্বল্পদৈর্ঘ্য চলচ্চিত্র তৈরি করো।",
      language: "bn",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    msgRef.update({
      text: "Updated instruction text",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // ChatMessage immutable role/senderLabel cannot change
  await assertFails(
    msgRef.update({
      role: "CONTROLLER",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
