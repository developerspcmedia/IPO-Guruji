const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_owner_uid_1";
const ADMIN_EMAIL = "developers.pcmedia@gmail.com";
const OTHER_UID = "regular_user_uid_2";
const OTHER_EMAIL = "viewer@example.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validOverridePayload(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    targetIpoId: "crystal-crop-protection",
    normalizedKey: "crystalcropprotection",
    companyName: "Crystal Crop Protection Ltd",
    published: true,
    customIpo: false,
    hidden: false,
    meta: {
      shortCode: "CRYSTAL",
      sector: "Agrochemicals",
      boardType: "MAINBOARD",
      exchange: "NSE, BSE",
      status: "LIVE",
      overview: "Manually verified agrochemicals IPO filing details.",
      adminNote: "Corrected upper price band and GMP from RHP.",
    },
    schedule: {
      openDate: "19 Nov 2026",
      closeDate: "21 Nov 2026",
      allotmentDate: "22 Nov 2026",
      listingDate: "25 Nov 2026",
    },
    pricing: {
      priceLow: 510,
      priceHigh: 540,
      faceValue: 10,
      lotSize: 27,
      issueSizeCr: 1240.5,
      freshIssueCr: 650.0,
      ofsCr: 590.5,
      gmpRupees: 95,
      kostakRupees: 600,
    },
    subscription: {
      qibSubX: 12.4,
      bNiiSubX: 9.8,
      sNiiSubX: 7.5,
      retailSubX: 5.2,
      employeeSubX: 1.4,
      totalSubX: 8.6,
    },
    registrar: {
      registrarName: "Link Intime India Pvt Ltd",
      registrarUrl: "https://in.mpms.mufg.com/Initial_Offer/public-issues.html",
    },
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

test("Verified admin can create, partially update, query, and delete IPO overrides", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  const ref = adminDb.collection("ipo_overrides").doc("crystal-crop-protection");
  await assertSucceeds(ref.set(validOverridePayload()));

  // Partial update mirroring Kotlin repository (preserves targetIpoId & createdAt)
  await assertSucceeds(
    ref.update({
      pricing: {
        priceLow: 510,
        priceHigh: 555,
        gmpRupees: 112,
        lotSize: 27,
        issueSizeCr: 1240.5,
      },
      meta: {
        boardType: "MAINBOARD",
        status: "CLOSED",
      },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin can list all overrides
  await assertSucceeds(adminDb.collection("ipo_overrides").get());

  // Admin can delete (Reset to Live Sync)
  await assertSucceeds(ref.delete());
});

test("Public/regular clients can query published == true overrides, but unfiltered list and all writes fail", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("ipo_overrides")
      .doc("crystal-crop-protection")
      .set(validOverridePayload());
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const viewerDb = testEnv
    .authenticatedContext(OTHER_UID, {
      email: OTHER_EMAIL,
      email_verified: true,
    })
    .firestore();

  // Matches Kotlin public catalog sync query: whereEqualTo("published", true)
  await assertSucceeds(
    unauthDb.collection("ipo_overrides").where("published", "==", true).get()
  );
  await assertSucceeds(
    viewerDb.collection("ipo_overrides").where("published", "==", true).get()
  );

  // Unfiltered list query fails for non-admins (rules are not filters)
  await assertFails(unauthDb.collection("ipo_overrides").get());
  await assertFails(viewerDb.collection("ipo_overrides").get());

  // Non-admin and unauthenticated writes/updates/deletes MUST fail
  await assertFails(
    unauthDb
      .collection("ipo_overrides")
      .doc("fake-ipo")
      .set(validOverridePayload({ targetIpoId: "fake-ipo" }))
  );
  await assertFails(
    viewerDb
      .collection("ipo_overrides")
      .doc("fake-ipo")
      .set(validOverridePayload({ targetIpoId: "fake-ipo" }))
  );
  await assertFails(
    viewerDb
      .collection("ipo_overrides")
      .doc("crystal-crop-protection")
      .update({
        pricing: { gmpRupees: 999 },
        updatedAt: new Date(Date.now() - 1000),
      })
  );
  await assertFails(
    viewerDb
      .collection("ipo_overrides")
      .doc("crystal-crop-protection")
      .delete()
  );
});

test("Email spoofing attack (unverified admin email) is rejected", async () => {
  const spoofedDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();

  await assertFails(
    spoofedDb
      .collection("ipo_overrides")
      .doc("crystal-crop-protection")
      .set(validOverridePayload())
  );
  await assertFails(
    spoofedDb.collection("admin_profiles").doc("spoof_uid").set({
      userId: "spoof_uid",
      displayName: "Spoofer",
      email: ADMIN_EMAIL,
      role: "admin",
      createdAt: new Date(Date.now() - 1000),
      lastActiveAt: new Date(Date.now() - 1000),
    })
  );
});

test("Shadow fields, @DocumentId id key, invalid URLs, invalid price order, future timestamps, and immutable createdAt edits are rejected", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  // Reject ghost/shadow field
  await assertFails(
    adminDb
      .collection("ipo_overrides")
      .doc("shadow-test")
      .set(validOverridePayload({ targetIpoId: "shadow-test", isVerified: true }))
  );

  // Reject redundant @DocumentId `id` field
  await assertFails(
    adminDb
      .collection("ipo_overrides")
      .doc("docid-test")
      .set(validOverridePayload({ id: "docid-test", targetIpoId: "docid-test" }))
  );

  // Reject javascript: XSS registrar URL
  await assertFails(
    adminDb
      .collection("ipo_overrides")
      .doc("xss-test")
      .set(
        validOverridePayload({
          targetIpoId: "xss-test",
          registrar: {
            registrarName: "Evil",
            registrarUrl: "javascript:alert(1)",
          },
        })
      )
  );

  // Reject priceHigh < priceLow
  await assertFails(
    adminDb
      .collection("ipo_overrides")
      .doc("price-test")
      .set(
        validOverridePayload({
          targetIpoId: "price-test",
          pricing: {
            priceLow: 500,
            priceHigh: 400,
          },
        })
      )
  );

  // Reject future timestamp
  await assertFails(
    adminDb
      .collection("ipo_overrides")
      .doc("future-ts")
      .set(
        validOverridePayload({
          targetIpoId: "future-ts",
          createdAt: new Date(Date.now() + 60000),
        })
      )
  );

  // Reject immutable createdAt modification on update
  const ref = adminDb.collection("ipo_overrides").doc("immut-test");
  await assertSucceeds(ref.set(validOverridePayload({ targetIpoId: "immut-test" })));
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Admin profile collection is strictly isolated to verified admin UID", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const otherDb = testEnv
    .authenticatedContext(OTHER_UID, {
      email: OTHER_EMAIL,
      email_verified: true,
    })
    .firestore();

  const now = new Date(Date.now() - 2000);
  const profileRef = adminDb.collection("admin_profiles").doc(ADMIN_UID);

  await assertSucceeds(
    profileRef.set({
      userId: ADMIN_UID,
      displayName: "IPO Guruji Admin",
      email: ADMIN_EMAIL,
      role: "admin",
      createdAt: now,
      lastActiveAt: now,
    })
  );

  await assertSucceeds(profileRef.get());
  await assertSucceeds(
    profileRef.update({
      displayName: "Shanky Admin",
      lastActiveAt: new Date(Date.now() - 1000),
    })
  );

  // Other user cannot read or write admin profile
  await assertFails(otherDb.collection("admin_profiles").doc(ADMIN_UID).get());
  await assertFails(otherDb.collection("admin_profiles").get());
  await assertFails(
    otherDb.collection("admin_profiles").doc(OTHER_UID).set({
      userId: OTHER_UID,
      displayName: "Intruder",
      email: OTHER_EMAIL,
      role: "admin",
      createdAt: now,
      lastActiveAt: now,
    })
  );

  // Admin cannot delete profile or list collection
  await assertFails(profileRef.delete());
  await assertFails(adminDb.collection("admin_profiles").get());
});

test("Normal users can create, read, update, and delete their own /user_profiles/{uid} doc only", async () => {
  const userADb = testEnv
    .authenticatedContext(OTHER_UID, {
      email: OTHER_EMAIL,
      email_verified: true,
    })
    .firestore();
  const userBDb = testEnv
    .authenticatedContext("another_user_uid_3", {
      email: "userb@example.com",
      email_verified: true,
    })
    .firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const now = new Date(Date.now() - 2000);
  const userARef = userADb.collection("user_profiles").doc(OTHER_UID);

  // Create own user profile succeeds
  await assertSucceeds(
    userARef.set({
      userId: OTHER_UID,
      displayName: "Aarav Investor",
      email: OTHER_EMAIL,
      investorCategory: "RETAIL",
      bio: "Long-term Mainboard IPO investor",
      bookmarkedIpoIds: ["crystal-crop-protection", "razorpay-software"],
      preferences: {
        themePreference: "DARK",
        compactCards: false,
        notifyNewIpo: true,
        notifyOpenIpo: true,
        notifyAllotment: true,
        notifyNewsAlerts: false,
      },
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner can read and partially update own profile
  await assertSucceeds(userARef.get());
  await assertSucceeds(
    userARef.update({
      displayName: "Aarav S.",
      investorCategory: "S_HNI",
      bookmarkedIpoIds: ["crystal-crop-protection"],
      preferences: {
        themePreference: "LIGHT",
        compactCards: true,
        notifyNewIpo: true,
        notifyOpenIpo: false,
        notifyAllotment: true,
        notifyNewsAlerts: true,
      },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unauthenticated and cross-user reads/writes/lists MUST fail
  await assertFails(unauthDb.collection("user_profiles").doc(OTHER_UID).get());
  await assertFails(userBDb.collection("user_profiles").doc(OTHER_UID).get());
  await assertFails(
    userBDb.collection("user_profiles").doc(OTHER_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(userADb.collection("user_profiles").get());
  await assertFails(userBDb.collection("user_profiles").get());

  // Role escalation / shadow fields / invalid category / immutable email mutation MUST fail
  await assertFails(
    userARef.update({
      role: "admin",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    userARef.update({
      investorCategory: "ADMIN_SUPERUSER",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    userARef.update({
      email: ADMIN_EMAIL,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner can delete own profile
  await assertSucceeds(userARef.delete());
});

test("ipo_admin_notes is strictly admin-only and rejects signed-out users, regular users, and invalid payloads", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const userDb = testEnv
    .authenticatedContext(OTHER_UID, {
      email: OTHER_EMAIL,
      email_verified: true,
    })
    .firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const spoofedDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();

  const now = new Date(Date.now() - 2000);
  const validNote = {
    targetIpoId: "crystal-crop-protection",
    adminNote: "Verified RHP upper price band with registrar.",
    updatedAt: now,
  };

  // Admin can create, get, list, update, and delete ipo_admin_notes
  const adminNoteRef = adminDb.collection("ipo_admin_notes").doc("crystal-crop-protection");
  await assertSucceeds(adminNoteRef.set(validNote));
  await assertSucceeds(adminNoteRef.get());
  await assertSucceeds(adminDb.collection("ipo_admin_notes").get());
  await assertSucceeds(
    adminNoteRef.set({
      targetIpoId: "crystal-crop-protection",
      adminNote: "Updated internal audit note.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Validation checks for admin writes: >400 chars, extra keys, future timestamp, and targetIpoId mutation must fail
  await assertFails(
    adminDb.collection("ipo_admin_notes").doc("too-long-note").set({
      targetIpoId: "too-long-note",
      adminNote: "A".repeat(401),
      updatedAt: now,
    })
  );
  await assertFails(
    adminDb.collection("ipo_admin_notes").doc("extra-key-note").set({
      targetIpoId: "extra-key-note",
      adminNote: "Valid note",
      updatedAt: now,
      extraField: "not-allowed",
    })
  );
  await assertFails(
    adminDb.collection("ipo_admin_notes").doc("future-ts-note").set({
      targetIpoId: "future-ts-note",
      adminNote: "Valid note",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Signed-out user cannot read, list, create, update, or delete ipo_admin_notes
  await assertFails(unauthDb.collection("ipo_admin_notes").doc("crystal-crop-protection").get());
  await assertFails(unauthDb.collection("ipo_admin_notes").get());
  await assertFails(
    unauthDb.collection("ipo_admin_notes").doc("unauth-note").set({
      targetIpoId: "unauth-note",
      adminNote: "Unauthorized",
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("ipo_admin_notes").doc("crystal-crop-protection").update({
      adminNote: "Tampered",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(unauthDb.collection("ipo_admin_notes").doc("crystal-crop-protection").delete());

  // Normal signed-in user cannot read, list, create, update, or delete ipo_admin_notes
  await assertFails(userDb.collection("ipo_admin_notes").doc("crystal-crop-protection").get());
  await assertFails(userDb.collection("ipo_admin_notes").get());
  await assertFails(
    userDb.collection("ipo_admin_notes").doc("user-note").set({
      targetIpoId: "user-note",
      adminNote: "Unauthorized",
      updatedAt: now,
    })
  );
  await assertFails(
    userDb.collection("ipo_admin_notes").doc("crystal-crop-protection").update({
      adminNote: "Tampered",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(userDb.collection("ipo_admin_notes").doc("crystal-crop-protection").delete());

  // Unverified spoofed admin email cannot read or write ipo_admin_notes
  await assertFails(spoofedDb.collection("ipo_admin_notes").doc("crystal-crop-protection").get());
  await assertFails(
    spoofedDb.collection("ipo_admin_notes").doc("spoof-note").set({
      targetIpoId: "spoof-note",
      adminNote: "Spoofed",
      updatedAt: now,
    })
  );

  // Admin can delete note document
  await assertSucceeds(adminNoteRef.delete());
});

test("ipo_live_bundle and ipo_live_meta allow public get only; list and all writes are denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("ipo_live_bundle").doc("current").set({
      version: 1,
      lastSuccessAt: "2026-11-27T06:00:00.000Z",
      sourcesOk: ["chittorgarh", "investorgain"],
      sourcesFailed: [],
      ipos: [],
    });
    await db.collection("ipo_live_meta").doc("status").set({
      lastRunAt: "2026-11-27T06:00:00.000Z",
      ok: true,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const userDb = testEnv.authenticatedContext("user-bundle-1", {
    email: "reader@example.com",
    email_verified: true,
  }).firestore();
  const adminDb = testEnv.authenticatedContext("admin-bundle-1", {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  for (const [collectionName, docId] of [
    ["ipo_live_bundle", "current"],
    ["ipo_live_meta", "status"],
  ]) {
    // Public and authenticated single-document get must succeed
    await assertSucceeds(unauthDb.collection(collectionName).doc(docId).get());
    await assertSucceeds(userDb.collection(collectionName).doc(docId).get());
    await assertSucceeds(adminDb.collection(collectionName).doc(docId).get());

    // Collection list must fail for everyone (including admin)
    await assertFails(unauthDb.collection(collectionName).get());
    await assertFails(userDb.collection(collectionName).get());
    await assertFails(adminDb.collection(collectionName).get());

    // Create, update, and delete must fail for everyone (including admin — server-side Admin SDK only)
    for (const db of [unauthDb, userDb, adminDb]) {
      await assertFails(db.collection(collectionName).doc("new-doc").set({ version: 2 }));
      await assertFails(db.collection(collectionName).doc(docId).update({ version: 2 }));
      await assertFails(db.collection(collectionName).doc(docId).delete());
    }
  }
});

test("Verified admin can create and update 3-card fundamentals (overview/objectsOfIssue, valuation, financialYears), while invalid payloads and non-admin writes fail", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const viewerDb = testEnv
    .authenticatedContext(OTHER_UID, {
      email: OTHER_EMAIL,
      email_verified: true,
    })
    .firestore();

  const ref = adminDb.collection("ipo_overrides").doc("encube-ethicals");
  const valid3CardPayload = validOverridePayload({
    targetIpoId: "encube-ethicals",
    normalizedKey: "encubeethicals",
    companyName: "Encube Ethicals Limited",
    meta: {
      overview: "Contract development and manufacturing organization focused on topical pharmaceutical formulations.",
      objectsOfIssue: [
        "Repayment of certain borrowings",
        "Funding capital expenditure for new manufacturing line",
        "General corporate purposes",
      ],
    },
    valuation: {
      eps: 24.15,
      peRatio: 27.2,
      roePercent: 18.4,
      ronwPercent: 17.9,
      debtToEquity: 0.42,
      navPerShare: 132.5,
      priceToBook: 4.96,
      marketCapCr: 4850.0,
    },
    financialYears: [
      {
        fiscalYear: "FY23",
        assetsCr: 910.2,
        revenueCr: 740.5,
        ebitdaCr: 158.0,
        patCr: 84.2,
        netWorthCr: 430.0,
        totalDebtCr: 215.4,
      },
      {
        fiscalYear: "FY24",
        assetsCr: 1085.4,
        revenueCr: 892.3,
        ebitdaCr: 204.6,
        patCr: 118.5,
        netWorthCr: 548.5,
        totalDebtCr: 240.1,
      },
      {
        fiscalYear: "FY25",
        assetsCr: 1290.8,
        revenueCr: 1064.7,
        ebitdaCr: 256.4,
        patCr: -12.4, // negative PAT is valid for loss-making periods
        netWorthCr: 682.9,
        totalDebtCr: 210.0,
      },
    ],
  });

  // Admin create succeeds
  await assertSucceeds(ref.set(valid3CardPayload));

  // Public/regular user can read published 3-card override
  await assertSucceeds(
    viewerDb.collection("ipo_overrides").where("published", "==", true).get()
  );

  // Admin partial update of valuation & financialYears succeeds
  await assertSucceeds(
    ref.update({
      valuation: {
        eps: 25.0,
        peRatio: 26.28,
        roePercent: 19.1,
        ronwPercent: 18.5,
        debtToEquity: 0.38,
        navPerShare: 138.0,
        priceToBook: 4.76,
        marketCapCr: 4920.0,
      },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-admin cannot update 3-card fundamentals
  await assertFails(
    viewerDb.collection("ipo_overrides").doc("encube-ethicals").update({
      valuation: { peRatio: 10.0 },
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject extra/unknown key inside valuation
  await assertFails(
    adminDb.collection("ipo_overrides").doc("bad-valuation").set(
      validOverridePayload({
        targetIpoId: "bad-valuation",
        valuation: { peRatio: 20.0, gmpTarget: 999 },
      })
    )
  );

  // Reject negative marketCapCr
  await assertFails(
    adminDb.collection("ipo_overrides").doc("neg-mcap").set(
      validOverridePayload({
        targetIpoId: "neg-mcap",
        valuation: { marketCapCr: -50 },
      })
    )
  );

  // Reject > 6 financialYears rows
  const sevenYears = Array.from({ length: 7 }, (_, i) => ({
    fiscalYear: `FY2${i}`,
    assetsCr: 100,
    revenueCr: 80,
    ebitdaCr: 20,
    patCr: 10,
    netWorthCr: 50,
    totalDebtCr: 10,
  }));
  await assertFails(
    adminDb.collection("ipo_overrides").doc("too-many-fy").set(
      validOverridePayload({
        targetIpoId: "too-many-fy",
        financialYears: sevenYears,
      })
    )
  );

  // Reject > 10 objectsOfIssue items
  await assertFails(
    adminDb.collection("ipo_overrides").doc("too-many-objects").set(
      validOverridePayload({
        targetIpoId: "too-many-objects",
        meta: {
          overview: "Valid overview",
          objectsOfIssue: Array.from({ length: 11 }, (_, i) => `Objective ${i + 1}`),
        },
      })
    )
  );

  // Reject missing required field inside financialYears row
  await assertFails(
    adminDb.collection("ipo_overrides").doc("bad-fy-row").set(
      validOverridePayload({
        targetIpoId: "bad-fy-row",
        financialYears: [{ fiscalYear: "FY25", revenueCr: 100 }],
      })
    )
  );
});

test("Verified admin can set and update pricing.listingPrice while negative, non-numeric, and non-admin writes fail", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const viewerDb = testEnv
    .authenticatedContext(OTHER_UID, {
      email: OTHER_EMAIL,
      email_verified: true,
    })
    .firestore();

  const ref = adminDb.collection("ipo_overrides").doc("listed-sample-ipo");
  await assertSucceeds(
    ref.set(
      validOverridePayload({
        targetIpoId: "listed-sample-ipo",
        normalizedKey: "listedsampleipo",
        companyName: "Listed Sample Ltd",
        pricing: {
          priceLow: 140,
          priceHigh: 150,
          listingPrice: 184.5,
        },
      })
    )
  );

  // Admin can update listingPrice
  await assertSucceeds(
    ref.update({
      pricing: {
        listingPrice: 192.25,
      },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-admin cannot update listingPrice
  await assertFails(
    viewerDb.collection("ipo_overrides").doc("listed-sample-ipo").update({
      pricing: { listingPrice: 200 },
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Reject negative listingPrice
  await assertFails(
    adminDb.collection("ipo_overrides").doc("neg-listing").set(
      validOverridePayload({
        targetIpoId: "neg-listing",
        pricing: { listingPrice: -5 },
      })
    )
  );

  // Reject non-numeric listingPrice
  await assertFails(
    adminDb.collection("ipo_overrides").doc("str-listing").set(
      validOverridePayload({
        targetIpoId: "str-listing",
        pricing: { listingPrice: "184.5" },
      })
    )
  );
});

test("Verified admin can create and update extended meta fields (logoUrl, leadManagers, strengths, risks, filing URLs, faqs), while invalid values and non-admin writes fail", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const viewerDb = testEnv
    .authenticatedContext(OTHER_UID, {
      email: OTHER_EMAIL,
      email_verified: true,
    })
    .firestore();

  const ref = adminDb.collection("ipo_overrides").doc("rich-meta-ipo");
  const fullMeta = {
    shortCode: "RICH",
    sector: "Specialty Chemicals",
    boardType: "MAINBOARD",
    exchange: "NSE, BSE",
    status: "LIVE",
    overview: "Leading specialty chemical manufacturer with global exports.",
    objectsOfIssue: ["Debt repayment", "Capex expansion"],
    logoUrl: "https://example.com/assets/logo.png",
    leadManagers: ["Kotak Mahindra Capital", "IIFL Capital Services"],
    strengths: ["Strong R&D moat", "Diversified customer base"],
    risks: ["Raw material price volatility", "Customer concentration"],
    rhpUrl: "https://nsearchives.nseindia.com/content/ipo/RHP_RICH.pdf",
    drhpUrl: "https://www.sebi.gov.in/filings/public-issues/rich-drhp.pdf",
    prospectusUrl: "https://www.sebi.gov.in/filings/public-issues/rich-prospectus.pdf",
    faqs: [
      { question: "What is the lot size?", answer: "Each retail lot contains 50 shares." },
      { question: "Who is the registrar?", answer: "KFin Technologies Limited." },
    ],
  };

  await assertSucceeds(
    ref.set(
      validOverridePayload({
        targetIpoId: "rich-meta-ipo",
        normalizedKey: "richmetaipo",
        companyName: "Rich Meta Chemicals Ltd",
        meta: fullMeta,
      })
    )
  );

  // Public/viewer read succeeds
  await assertSucceeds(
    viewerDb.collection("ipo_overrides").where("published", "==", true).get()
  );

  // Admin partial update succeeds
  await assertSucceeds(
    ref.update({
      meta: {
        ...fullMeta,
        strengths: ["Strong R&D moat", "High EBITDA margin"],
      },
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Non-admin cannot modify extended meta fields
  await assertFails(
    viewerDb.collection("ipo_overrides").doc("rich-meta-ipo").update({
      meta: fullMeta,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Reject http:// URLs for logoUrl, rhpUrl, drhpUrl, prospectusUrl
  for (const field of ["logoUrl", "rhpUrl", "drhpUrl", "prospectusUrl"]) {
    await assertFails(
      adminDb.collection("ipo_overrides").doc(`http-${field}`).set(
        validOverridePayload({
          targetIpoId: `http-${field}`,
          meta: { [field]: "http://insecure.example.com/file.png" },
        })
      )
    );
  }

  // Reject > 15 items in leadManagers, strengths, risks
  const sixteenStrings = Array.from({ length: 16 }, (_, i) => `Item ${i + 1}`);
  for (const field of ["leadManagers", "strengths", "risks"]) {
    await assertFails(
      adminDb.collection("ipo_overrides").doc(`too-many-${field}`).set(
        validOverridePayload({
          targetIpoId: `too-many-${field}`,
          meta: { [field]: sixteenStrings },
        })
      )
    );
  }

  // Reject > 15 FAQs
  const sixteenFaqs = Array.from({ length: 16 }, (_, i) => ({
    question: `Question ${i + 1}?`,
    answer: `Answer ${i + 1}.`,
  }));
  await assertFails(
    adminDb.collection("ipo_overrides").doc("too-many-faqs").set(
      validOverridePayload({
        targetIpoId: "too-many-faqs",
        meta: { faqs: sixteenFaqs },
      })
    )
  );

  // Reject malformed FAQ map (missing answer or extra field)
  await assertFails(
    adminDb.collection("ipo_overrides").doc("bad-faq-missing").set(
      validOverridePayload({
        targetIpoId: "bad-faq-missing",
        meta: { faqs: [{ question: "Only question?" }] },
      })
    )
  );
  await assertFails(
    adminDb.collection("ipo_overrides").doc("bad-faq-extra").set(
      validOverridePayload({
        targetIpoId: "bad-faq-extra",
        meta: { faqs: [{ question: "Q?", answer: "A.", extra: true }] },
      })
    )
  );
});

test("Verified admin can create and update WordPress-enriched meta and registrar fields, while invalid values and non-admin writes fail", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const viewerDb = testEnv
    .authenticatedContext(OTHER_UID, {
      email: OTHER_EMAIL,
      email_verified: true,
    })
    .firestore();

  const fullEnrichedMeta = {
    shortCode: "WPTEST",
    sector: "Industrial Tech",
    boardType: "SME",
    exchange: "NSE SME",
    status: "LIVE",
    overview: "Manufacturer of precision industrial components.",
    objectsOfIssue: ["Working capital", "Capex expansion"],
    logoUrl: "https://example.com/logo.png",
    leadManagers: ["Hem Securities Limited"],
    strengths: ["Experienced promoters"],
    risks: ["Customer concentration"],
    rhpUrl: "https://nsearchives.nseindia.com/content/ipo/RHP_WPTEST.pdf",
    drhpUrl: "https://www.sebi.gov.in/filings/public-issues/wptest-drhp.pdf",
    prospectusUrl: "https://www.sebi.gov.in/filings/public-issues/wptest-prospectus.pdf",
    faqs: [{ question: "What is the lot size?", answer: "1200 shares per lot." }],
    employeeDiscount: "₹10 per share",
    marketMakerName: "Hem Finlease Private Limited",
    marketMakerShares: "1,50,000 Equity Shares",
    anchorBidDate: "18 Nov 2026",
    anchorPortionCr: 42.5,
    anchorShares: "35,41,666 shares",
    anchorLockIn30Date: "24 Dec 2026",
    anchorLockIn90Date: "22 Feb 2027",
    anchorPdfUrl: "https://cdn.example.com/anchor-allocation.pdf",
    companyAddress: "Plot 42, MIDC Phase II, Pune, Maharashtra 411018",
    companyEmail: "investors@example.com",
    companyPhone: "+91 20 5555 0101",
    companyWebsite: "https://example.com",
    reviewVerdict: "Balanced educational summary highlighting steady margin profile and working-capital needs.",
  };

  const fullEnrichedRegistrar = {
    registrarName: "KFin Technologies Limited",
    registrarUrl: "https://ipostatus.kfintech.com/",
    registrarEmail: "einward.ris@kfintech.com",
    registrarPhone: "+91 40 6716 2222",
  };

  const ref = adminDb.collection("ipo_overrides").doc("wp-enriched-ipo");
  await assertSucceeds(
    ref.set(
      validOverridePayload({
        targetIpoId: "wp-enriched-ipo",
        normalizedKey: "wpenrichedipo",
        companyName: "WP Enriched Tech Ltd",
        meta: fullEnrichedMeta,
        registrar: fullEnrichedRegistrar,
      })
    )
  );

  // Public/viewer read succeeds
  await assertSucceeds(
    viewerDb.collection("ipo_overrides").where("published", "==", true).get()
  );

  // Admin partial update succeeds
  await assertSucceeds(
    ref.update({
      meta: { ...fullEnrichedMeta, employeeDiscount: "₹12 per share" },
      registrar: { ...fullEnrichedRegistrar, registrarPhone: "1800-309-4001" },
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Non-admin write fails
  await assertFails(
    viewerDb.collection("ipo_overrides").doc("wp-enriched-ipo").update({
      meta: fullEnrichedMeta,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Reject http:// anchorPdfUrl and companyWebsite
  for (const field of ["anchorPdfUrl", "companyWebsite"]) {
    await assertFails(
      adminDb.collection("ipo_overrides").doc(`http-${field}`).set(
        validOverridePayload({
          targetIpoId: `http-${field}`,
          meta: { [field]: "http://insecure.example.com/file" },
        })
      )
    );
  }

  // Reject negative anchorPortionCr
  await assertFails(
    adminDb.collection("ipo_overrides").doc("neg-anchor-portion").set(
      validOverridePayload({
        targetIpoId: "neg-anchor-portion",
        meta: { anchorPortionCr: -1.5 },
      })
    )
  );

  // Reject oversized reviewVerdict and registrarEmail
  await assertFails(
    adminDb.collection("ipo_overrides").doc("long-verdict").set(
      validOverridePayload({
        targetIpoId: "long-verdict",
        meta: { reviewVerdict: "A".repeat(1201) },
      })
    )
  );
  await assertFails(
    adminDb.collection("ipo_overrides").doc("long-reg-email").set(
      validOverridePayload({
        targetIpoId: "long-reg-email",
        registrar: { registrarEmail: "a".repeat(141) },
      })
    )
  );
});





