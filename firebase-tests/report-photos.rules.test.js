
const { test, before, beforeEach, after } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");

const {
    initializeTestEnvironment,
    assertSucceeds,
    assertFails
} = require("@firebase/rules-unit-testing");

const {
    doc,
    collection,
    getDoc,
    getDocs,
    setDoc,
    updateDoc,
    deleteDoc,
    writeBatch,
    serverTimestamp,
    Bytes
} = require("firebase/firestore");

// ==================================================
// MEMBER 4 - REPORT PHOTO SECURITY TESTS
// ==================================================

const PROJECT_ID = "demo-safesip-um";
const EMULATOR_HOST = "127.0.0.1";
const EMULATOR_PORT = 8080;

const STUDENT_UID = "photo-student";
const OTHER_UID = "photo-other-student";
const ADMIN_UID = "photo-admin";

const STATION_ID = "PHOTO-ST-01";
const REPORT_ID = "PHOTO-REPORT-01";

const MAX_PHOTO_BYTES = 150 * 1024;

const ROOT_DIR = path.join(__dirname, "..");
const RULES_PATH = path.join(ROOT_DIR, "firestore.rules");

let testEnv;
let studentDb;
let otherDb;
let adminDb;
let guestDb;

// ==================================================
// EMULATOR SAFETY VERIFICATION
// ==================================================

async function verifyEmulatorSafety() {
    const config = JSON.parse(
        fs.readFileSync(
            path.join(ROOT_DIR, "firebase.json"),
            "utf8"
        )
    );

    const projectConfig = JSON.parse(
        fs.readFileSync(
            path.join(ROOT_DIR, ".firebaserc"),
            "utf8"
        )
    );

    assert.equal(projectConfig.projects.default, PROJECT_ID);
    assert.equal(config.emulators.firestore.host, EMULATOR_HOST);
    assert.equal(config.emulators.firestore.port, EMULATOR_PORT);

    const response = await fetch(
        "http://127.0.0.1:4400/emulators",
        { signal: AbortSignal.timeout(5000) }
    );

    assert.equal(response.ok, true);

    const services = await response.json();

    assert.equal(services.firestore.host, EMULATOR_HOST);
    assert.equal(services.firestore.port, EMULATOR_PORT);
}

// ==================================================
// TEST DATA FACTORIES
// ==================================================

function userData(name, email, role) {
    return {
        name,
        email,
        role,
        campusLocation: "FSKTM / UM",
        reportsSubmitted: 0
    };
}

function stationData() {
    return {
        name: "Photo Test Station",
        category: "Faculty",
        status: "Working",
        lat: 3.1200,
        lng: 101.6500,
        lastUpdated: serverTimestamp()
    };
}

function reportData(overrides = {}) {
    return {
        userId: STUDENT_UID,
        stationId: STATION_ID,
        issueCategory: "Dirty Filter",
        rating: 2,
        feedback: "Photo evidence of a dirty filter.",
        photoUrl: "",
        status: "Pending",
        createdAt: serverTimestamp(),
        ...overrides
    };
}

function photoData(overrides = {}) {
    return {
        userId: STUDENT_UID,
        imageData: Bytes.fromUint8Array(
            new Uint8Array([255, 216, 255, 217])
        ),
        contentType: "image/jpeg",
        createdAt: serverTimestamp(),
        ...overrides
    };
}

function reportRef(db) {
    return doc(db, "reports", REPORT_ID);
}

function photoRef(db) {
    return doc(db, "reportPhotos", REPORT_ID);
}

function submitReportWithPhoto(
    db,
    reportOverrides = {},
    photoOverrides = {}
) {
    const batch = writeBatch(db);

    batch.set(
        reportRef(db),
        reportData(reportOverrides)
    );

    batch.set(
        photoRef(db),
        photoData(photoOverrides)
    );

    return batch.commit();
}

function deleteReportWithPhoto(db) {
    const batch = writeBatch(db);

    batch.delete(reportRef(db));
    batch.delete(photoRef(db));

    return batch.commit();
}

async function seedReportWithPhoto(reportOverrides = {}) {
    await testEnv.withSecurityRulesDisabled(async context => {
        const db = context.firestore();
        const batch = writeBatch(db);

        batch.set(
            reportRef(db),
            reportData(reportOverrides)
        );

        batch.set(
            photoRef(db),
            photoData()
        );

        await batch.commit();
    });
}

// ==================================================
// TEST ENVIRONMENT SETUP
// ==================================================

before(async () => {
    await verifyEmulatorSafety();

    testEnv = await initializeTestEnvironment({
        projectId: PROJECT_ID,
        firestore: {
            host: EMULATOR_HOST,
            port: EMULATOR_PORT,
            rules: fs.readFileSync(RULES_PATH, "utf8")
        }
    });

    studentDb = testEnv.authenticatedContext(
        STUDENT_UID,
        { email: "photo.student@example.com" }
    ).firestore();

    otherDb = testEnv.authenticatedContext(
        OTHER_UID,
        { email: "photo.other@example.com" }
    ).firestore();

    adminDb = testEnv.authenticatedContext(
        ADMIN_UID,
        { email: "photo.admin@example.com" }
    ).firestore();

    guestDb = testEnv.unauthenticatedContext().firestore();
});

beforeEach(async () => {
    await testEnv.clearFirestore();

    await testEnv.withSecurityRulesDisabled(async context => {
        const db = context.firestore();
        const batch = writeBatch(db);

        batch.set(
            doc(db, "users", STUDENT_UID),
            userData(
                "Photo Student",
                "photo.student@example.com",
                "STUDENT_STAFF"
            )
        );

        batch.set(
            doc(db, "users", OTHER_UID),
            userData(
                "Other Student",
                "photo.other@example.com",
                "STUDENT_STAFF"
            )
        );

        batch.set(
            doc(db, "users", ADMIN_UID),
            userData(
                "Photo Administrator",
                "photo.admin@example.com",
                "FACILITIES_ADMIN"
            )
        );

        batch.set(
            doc(db, "stations", STATION_ID),
            stationData()
        );

        await batch.commit();
    });
});

after(async () => {
    if (testEnv) {
        try {
            await testEnv.clearFirestore();
        } finally {
            await testEnv.cleanup();
        }
    }
});

// ==================================================
// REPORT AND PHOTO CREATION
// ==================================================

test("RP01 - Student submits report without photo", async () => {
    await assertSucceeds(
        setDoc(reportRef(studentDb), reportData())
    );

    const report = await assertSucceeds(
        getDoc(reportRef(studentDb))
    );

    const photo = await assertSucceeds(
        getDoc(photoRef(studentDb))
    );

    assert.equal(report.exists(), true);
    assert.equal(photo.exists(), false);
});

test("RP02 - Student submits report and photo atomically", async () => {
    await assertSucceeds(
        submitReportWithPhoto(studentDb)
    );

    const report = await assertSucceeds(
        getDoc(reportRef(studentDb))
    );

    const photo = await assertSucceeds(
        getDoc(photoRef(studentDb))
    );

    assert.equal(report.exists(), true);
    assert.equal(photo.exists(), true);
    assert.equal(photo.data().userId, STUDENT_UID);
    assert.equal(photo.data().contentType, "image/jpeg");

    assert.deepEqual(
        Array.from(photo.data().imageData.toUint8Array()),
        [255, 216, 255, 217]
    );
});

test("RP03 - Photo without parent report is denied", async () => {
    await assertFails(
        setDoc(photoRef(studentDb), photoData())
    );
});

test("RP04 - Photo added to existing report is denied", async () => {
    await assertSucceeds(
        setDoc(reportRef(studentDb), reportData())
    );

    await assertFails(
        setDoc(photoRef(studentDb), photoData())
    );
});

test("RP05 - Spoofed photo ownership is denied", async () => {
    await assertFails(
        submitReportWithPhoto(
            studentDb,
            {},
            { userId: OTHER_UID }
        )
    );

    const report = await assertSucceeds(
        getDoc(reportRef(adminDb))
    );

    assert.equal(report.exists(), false);
});

test("RP06 - Oversized photo is denied", async () => {
    await assertFails(
        submitReportWithPhoto(
            studentDb,
            {},
            {
                imageData: Bytes.fromUint8Array(
                    new Uint8Array(MAX_PHOTO_BYTES + 1)
                )
            }
        )
    );
});

test("RP07 - Empty photo is denied", async () => {
    await assertFails(
        submitReportWithPhoto(
            studentDb,
            {},
            {
                imageData: Bytes.fromUint8Array(
                    new Uint8Array(0)
                )
            }
        )
    );
});

test("RP08 - Incorrect photo content type is denied", async () => {
    await assertFails(
        submitReportWithPhoto(
            studentDb,
            {},
            { contentType: "image/png" }
        )
    );
});

// ==================================================
// PHOTO RETRIEVAL AND PRIVACY
// ==================================================

test("RP09 - Report owner retrieves photo", async () => {
    await seedReportWithPhoto();

    const photo = await assertSucceeds(
        getDoc(photoRef(studentDb))
    );

    assert.equal(photo.exists(), true);
});

test("RP10 - Administrator retrieves photo", async () => {
    await seedReportWithPhoto();

    const photo = await assertSucceeds(
        getDoc(photoRef(adminDb))
    );

    assert.equal(photo.exists(), true);
});

test("RP11 - Another student cannot retrieve photo", async () => {
    await seedReportWithPhoto();

    await assertFails(
        getDoc(photoRef(otherDb))
    );
});

test("RP12 - Unauthenticated photo retrieval is denied", async () => {
    await seedReportWithPhoto();

    await assertFails(
        getDoc(photoRef(guestDb))
    );
});

test("RP13 - Bulk photo collection retrieval is denied", async () => {
    await seedReportWithPhoto();

    await assertFails(
        getDocs(collection(studentDb, "reportPhotos"))
    );

    await assertFails(
        getDocs(collection(adminDb, "reportPhotos"))
    );
});

// ==================================================
// PHOTO IMMUTABILITY AND DELETION
// ==================================================

test("RP14 - Submitted photo cannot be modified", async () => {
    await seedReportWithPhoto();

    const replacement = {
        imageData: Bytes.fromUint8Array(
            new Uint8Array([1, 2, 3, 4])
        )
    };

    await assertFails(
        updateDoc(photoRef(studentDb), replacement)
    );

    await assertFails(
        updateDoc(photoRef(adminDb), replacement)
    );
});

test("RP15 - Student cannot delete report photo", async () => {
    await seedReportWithPhoto();

    await assertFails(
        deleteDoc(photoRef(studentDb))
    );

    await assertFails(
        deleteReportWithPhoto(studentDb)
    );
});

test("RP16 - Administrator cannot delete photo alone", async () => {
    await seedReportWithPhoto();

    await assertFails(
        deleteDoc(photoRef(adminDb))
    );
});

test("RP17 - Administrator cannot leave orphaned photo", async () => {
    await seedReportWithPhoto();

    await assertFails(
        deleteDoc(reportRef(adminDb))
    );
});

test("RP18 - Administrator atomically deletes report and photo", async () => {
    await seedReportWithPhoto();

    await assertSucceeds(
        deleteReportWithPhoto(adminDb)
    );

    const report = await assertSucceeds(
        getDoc(reportRef(adminDb))
    );

    const photo = await assertSucceeds(
        getDoc(photoRef(adminDb))
    );

    assert.equal(report.exists(), false);
    assert.equal(photo.exists(), false);
});

test("RP19 - Maintenance-linked report and photo are protected", async () => {
    await seedReportWithPhoto({
        status: "In Progress",
        maintenanceNotificationId: "PHOTO-MAINT-01"
    });

    await assertFails(
        deleteReportWithPhoto(adminDb)
    );

    const report = await assertSucceeds(
        getDoc(reportRef(adminDb))
    );

    const photo = await assertSucceeds(
        getDoc(photoRef(adminDb))
    );

    assert.equal(report.exists(), true);
    assert.equal(photo.exists(), true);
});

test("RP20 - Owner can check report with no attached photo", async () => {
    await assertSucceeds(
        setDoc(reportRef(studentDb), reportData())
    );

    const photo = await assertSucceeds(
        getDoc(photoRef(studentDb))
    );

    assert.equal(photo.exists(), false);
});
