
const { test, before, after } = require("node:test");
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
    getDoc,
    setDoc,
    updateDoc,
    collection,
    getDocs,
    serverTimestamp
} = require("firebase/firestore");


// ==================================================
// ISOLATED EMULATOR CONFIGURATION
// ==================================================

const PROJECT_ID = "demo-safesip-um";
const EMULATOR_HOST = "127.0.0.1";
const EMULATOR_PORT = 8080;

const STUDENT_UID = "smoke-test-student";
const ADMIN_UID = "smoke-test-admin";
const STATION_ID = "SMOKE-ST-01";

const RULES_PATH = path.join(
    __dirname,
    "..",
    "firestore.rules"
);

let testEnv;
let studentDb;
let adminDb;
let guestDb;


// ==================================================
// SAFETY VERIFICATION
// ==================================================

async function verifyEmulatorSafety() {
    assert.equal(PROJECT_ID, "demo-safesip-um");
    assert.equal(EMULATOR_HOST, "127.0.0.1");
    assert.equal(EMULATOR_PORT, 8080);

    const firebaseConfig = JSON.parse(
        fs.readFileSync(
            path.join(__dirname, "..", "firebase.json"),
            "utf8"
        )
    );

    const projectConfig = JSON.parse(
        fs.readFileSync(
            path.join(__dirname, "..", ".firebaserc"),
            "utf8"
        )
    );

    assert.equal(
        projectConfig.projects.default,
        PROJECT_ID
    );

    assert.equal(
        firebaseConfig.emulators.firestore.host,
        EMULATOR_HOST
    );

    assert.equal(
        firebaseConfig.emulators.firestore.port,
        EMULATOR_PORT
    );

    const response = await fetch(
        "http://127.0.0.1:4400/emulators",
        {
            signal: AbortSignal.timeout(5000)
        }
    );

    assert.equal(response.ok, true);

    const services = await response.json();

    assert.equal(
        services.firestore.host,
        EMULATOR_HOST
    );

    assert.equal(
        services.firestore.port,
        EMULATOR_PORT
    );
}


// ==================================================
// TEST DATA
// ==================================================

async function seedTestData() {
    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            const db = context.firestore();

            await setDoc(
                doc(db, "users", STUDENT_UID),
                {
                    name: "Smoke Test Student",
                    email: "smoke-student@example.com",
                    role: "STUDENT_STAFF",
                    campusLocation: "FSKTM / UM",
                    reportsSubmitted: 0
                }
            );

            await setDoc(
                doc(db, "users", ADMIN_UID),
                {
                    name: "Smoke Test Administrator",
                    email: "smoke-admin@example.com",
                    role: "FACILITIES_ADMIN",
                    campusLocation: "UM Facilities Management",
                    reportsSubmitted: 0
                }
            );

            await setDoc(
                doc(db, "stations", STATION_ID),
                {
                    name: "Smoke Test Water Station",
                    category: "Faculty",
                    status: "Working",
                    lat: 3.1200,
                    lng: 101.6500,
                    lastUpdated: serverTimestamp()
                }
            );
        }
    );
}


// ==================================================
// TEST ENVIRONMENT SETUP
// ==================================================

before(async () => {
    await verifyEmulatorSafety();

    const rules = fs.readFileSync(
        RULES_PATH,
        "utf8"
    );

    testEnv = await initializeTestEnvironment({
        projectId: PROJECT_ID,
        firestore: {
            host: EMULATOR_HOST,
            port: EMULATOR_PORT,
            rules: rules
        }
    });

    await testEnv.clearFirestore();

    await seedTestData();

    studentDb = testEnv.authenticatedContext(
        STUDENT_UID,
        {
            email: "smoke-student@example.com"
        }
    ).firestore();

    adminDb = testEnv.authenticatedContext(
        ADMIN_UID,
        {
            email: "smoke-admin@example.com"
        }
    ).firestore();

    guestDb = testEnv
        .unauthenticatedContext()
        .firestore();
});


// ==================================================
// EM01 - VERIFY TEST ENVIRONMENT
// ==================================================

test("EM01 - Isolated test environment initialized", () => {
    assert.ok(testEnv);
    assert.ok(studentDb);
    assert.ok(adminDb);
    assert.ok(guestDb);

    assert.equal(
        testEnv.projectId,
        PROJECT_ID
    );
});


// ==================================================
// EM02 - VERIFY SEEDED TEST DATA
// ==================================================

test("EM02 - Temporary test documents exist", async () => {
    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            const db = context.firestore();

            const student = await getDoc(
                doc(db, "users", STUDENT_UID)
            );

            const admin = await getDoc(
                doc(db, "users", ADMIN_UID)
            );

            const station = await getDoc(
                doc(db, "stations", STATION_ID)
            );

            assert.equal(student.exists(), true);
            assert.equal(admin.exists(), true);
            assert.equal(station.exists(), true);

            assert.equal(
                student.data().role,
                "STUDENT_STAFF"
            );

            assert.equal(
                admin.data().role,
                "FACILITIES_ADMIN"
            );

            assert.equal(
                station.data().status,
                "Working"
            );
        }
    );
});


// ==================================================
// EM03 - UNAUTHENTICATED ACCESS DENIED
// ==================================================

test("EM03 - Guest cannot list water stations", async () => {
    await assertFails(
        getDocs(
            collection(guestDb, "stations")
        )
    );
});


// ==================================================
// EM04 - STUDENT READ ACCESS
// ==================================================

test("EM04 - Student can retrieve a water station", async () => {
    const snapshot = await assertSucceeds(
        getDoc(
            doc(studentDb, "stations", STATION_ID)
        )
    );

    assert.equal(snapshot.exists(), true);

    assert.equal(
        snapshot.data().status,
        "Working"
    );
});


// ==================================================
// EM05 - ADMINISTRATOR READ ACCESS
// ==================================================

test("EM05 - Administrator can retrieve a water station", async () => {
    const snapshot = await assertSucceeds(
        getDoc(
            doc(adminDb, "stations", STATION_ID)
        )
    );

    assert.equal(snapshot.exists(), true);

    assert.equal(
        snapshot.data().status,
        "Working"
    );
});


// ==================================================
// EM06 - STUDENT WRITE ACCESS DENIED
// ==================================================

test("EM06 - Student cannot modify station status", async () => {
    await assertFails(
        updateDoc(
            doc(studentDb, "stations", STATION_ID),
            {
                status: "Out of Order",
                lastUpdated: serverTimestamp()
            }
        )
    );

    const snapshot = await assertSucceeds(
        getDoc(
            doc(studentDb, "stations", STATION_ID)
        )
    );

    assert.equal(
        snapshot.data().status,
        "Working"
    );
});


// ==================================================
// EM07 - ADMINISTRATOR WRITE ACCESS
// ==================================================

test("EM07 - Administrator can modify station status", async () => {
    await assertSucceeds(
        updateDoc(
            doc(adminDb, "stations", STATION_ID),
            {
                status: "Low Pressure",
                lastUpdated: serverTimestamp()
            }
        )
    );

    const snapshot = await assertSucceeds(
        getDoc(
            doc(adminDb, "stations", STATION_ID)
        )
    );

    assert.equal(
        snapshot.data().status,
        "Low Pressure"
    );
});


// ==================================================
// EM08 - VERIFY TEST DATA CLEANUP
// ==================================================

test("EM08 - Temporary test data is removed", async () => {
    await testEnv.clearFirestore();

    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            const db = context.firestore();

            const users = await getDocs(
                collection(db, "users")
            );

            const stations = await getDocs(
                collection(db, "stations")
            );

            const reports = await getDocs(
                collection(db, "reports")
            );

            const notifications = await getDocs(
                collection(db, "notifications")
            );

            assert.equal(users.empty, true);
            assert.equal(stations.empty, true);
            assert.equal(reports.empty, true);
            assert.equal(notifications.empty, true);
        }
    );
});


// ==================================================
// FINAL CLEANUP
// ==================================================

after(async () => {
    if (testEnv) {
        try {
            await testEnv.clearFirestore();
        } finally {
            await testEnv.cleanup();
        }
    }
});
