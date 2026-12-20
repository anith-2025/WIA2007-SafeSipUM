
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
    query,
    where,
    serverTimestamp
} = require("firebase/firestore");


// ==================================================
// ISOLATED TEST CONFIGURATION
// ==================================================

const PROJECT_ID = "demo-safesip-um";
const EMULATOR_HOST = "127.0.0.1";
const EMULATOR_PORT = 8080;

const STUDENT_UID = "baseline-student";
const OTHER_UID = "baseline-other-student";
const ADMIN_UID = "baseline-admin";

const STATION_ID = "BASE-ST-01";
const OTHER_STATION_ID = "BASE-ST-02";

const REPORT_ID = "BASE-REPORT-01";
const OTHER_REPORT_ID = "BASE-REPORT-02";

const NOTIFICATION_ID = "BASE-NOTIFICATION-01";
const LINKED_NOTIFICATION_ID = "BASE-LINKED-01";

const ROOT_DIR = path.join(__dirname, "..");
const TEST_MODE =
    process.env.SAFESIP_RULES_MODE || "archived";

assert.ok(
    ["archived", "enhanced"].includes(TEST_MODE),
    `Unsupported rules testing mode: ${TEST_MODE}`
);

const RULES_PATH =
    TEST_MODE === "enhanced"
        ? path.join(ROOT_DIR, "firestore.rules")
        : path.join(
            ROOT_DIR,
            "docs",
            "testing",
            "maintenance-transactions",
            "firestore_rules_before_coordinated_maintenance.txt"
        );

function characterizationTest(name, callback) {
    if (TEST_MODE === "archived") {
        test(name, callback);
    }
}

let testEnv;
let studentDb;
let otherDb;
let adminDb;
let guestDb;


// ==================================================
// SAFETY VERIFICATION
// ==================================================

async function verifyEmulatorSafety() {
    assert.equal(PROJECT_ID, "demo-safesip-um");
    assert.equal(EMULATOR_HOST, "127.0.0.1");
    assert.equal(EMULATOR_PORT, 8080);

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

    assert.equal(
        projectConfig.projects.default,
        PROJECT_ID
    );

    assert.equal(
        config.emulators.firestore.host,
        EMULATOR_HOST
    );

    assert.equal(
        config.emulators.firestore.port,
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
// TEST DATA FACTORIES
// ==================================================

function userData(name, email, role) {
    return {
        name: name,
        email: email,
        role: role,
        campusLocation: "FSKTM / UM",
        reportsSubmitted: 0
    };
}

function stationData(overrides = {}) {
    return {
        name: "Baseline Water Station",
        category: "Faculty",
        status: "Working",
        lat: 3.1200,
        lng: 101.6500,
        lastUpdated: serverTimestamp(),
        ...overrides
    };
}

function reportData(overrides = {}) {
    return {
        userId: STUDENT_UID,
        stationId: STATION_ID,
        issueCategory: "Dirty Filter",
        rating: 2,
        feedback: "The filter requires maintenance.",
        photoUrl: "",
        status: "Pending",
        createdAt: serverTimestamp(),
        ...overrides
    };
}

function notificationData(overrides = {}) {
    return {
        stationId: STATION_ID,
        title: "Maintenance Advisory",
        message: "The facilities team is inspecting the station.",
        status: "In Progress",
        createdAt: serverTimestamp(),
        reportIds: [],
        ...overrides
    };
}


// ==================================================
// SEED INDEPENDENT TEST FIXTURES
// ==================================================

async function seedTestData() {
    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            const db = context.firestore();
            const batch = writeBatch(db);

            batch.set(
                doc(db, "users", STUDENT_UID),
                userData(
                    "Baseline Student",
                    "baseline-student@example.com",
                    "STUDENT_STAFF"
                )
            );

            batch.set(
                doc(db, "users", OTHER_UID),
                userData(
                    "Other Baseline Student",
                    "baseline-other@example.com",
                    "STUDENT_STAFF"
                )
            );

            batch.set(
                doc(db, "users", ADMIN_UID),
                userData(
                    "Baseline Administrator",
                    "baseline-admin@example.com",
                    "FACILITIES_ADMIN"
                )
            );

            batch.set(
                doc(db, "stations", STATION_ID),
                stationData()
            );

            batch.set(
                doc(db, "stations", OTHER_STATION_ID),
                stationData({
                    name: "Other Baseline Water Station"
                })
            );

            batch.set(
                doc(db, "reports", REPORT_ID),
                reportData()
            );

            batch.set(
                doc(db, "reports", OTHER_REPORT_ID),
                reportData({
                    userId: OTHER_UID
                })
            );

            batch.set(
                doc(db, "notifications", NOTIFICATION_ID),
                notificationData()
            );

            await batch.commit();
        }
    );
}


// ==================================================
// PRIVILEGED READ-BACK VERIFICATION
// ==================================================


async function readStoredDocument(collectionName, documentId) {
    let storedData;

    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            const snapshot = await getDoc(
                doc(
                    context.firestore(),
                    collectionName,
                    documentId
                )
            );

            storedData = snapshot.exists()
                ? snapshot.data()
                : null;
        }
    );

    assert.notEqual(
        storedData,
        undefined,
        "Privileged document read did not produce a result."
    );

    return storedData;
}



// ==================================================
// COORDINATED MAINTENANCE FIXTURE
//
// Used only to reproduce current rule limitations.
// This state is seeded using privileged test access.
// ==================================================

async function seedActiveMaintenance() {
    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            const db = context.firestore();
            const batch = writeBatch(db);

            batch.set(
                doc(db, "notifications", LINKED_NOTIFICATION_ID),
                notificationData({
                    reportIds: [REPORT_ID]
                })
            );

            batch.update(
                doc(db, "stations", STATION_ID),
                {
                    status: "Out of Order",
                    lastUpdated: serverTimestamp(),
                    activeMaintenanceNotificationId:
                        LINKED_NOTIFICATION_ID
                }
            );

            batch.update(
                doc(db, "reports", REPORT_ID),
                {
                    status: "In Progress",
                    maintenanceNotificationId:
                        LINKED_NOTIFICATION_ID
                }
            );

            await batch.commit();
        }
    );
}


// ==================================================
// ENVIRONMENT SETUP AND CLEANUP
// ==================================================

before(async () => {
    await verifyEmulatorSafety();


    console.log(`Rules testing mode: ${TEST_MODE}`);
    console.log(`Rules source: ${RULES_PATH}`);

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

    studentDb = testEnv.authenticatedContext(
        STUDENT_UID,
        {
            email: "baseline-student@example.com"
        }
    ).firestore();

    otherDb = testEnv.authenticatedContext(
        OTHER_UID,
        {
            email: "baseline-other@example.com"
        }
    ).firestore();

    adminDb = testEnv.authenticatedContext(
        ADMIN_UID,
        {
            email: "baseline-admin@example.com"
        }
    ).firestore();

    guestDb = testEnv
        .unauthenticatedContext()
        .firestore();
});

beforeEach(async () => {
    await testEnv.clearFirestore();
    await seedTestData();
});

after(async () => {
    if (testEnv) {
        try {
            await testEnv.clearFirestore();

            await testEnv.withSecurityRulesDisabled(
                async (context) => {
                    const db = context.firestore();

                    for (const name of [
                        "users",
                        "stations",
                        "reports",
                        "notifications"
                    ]) {
                        const snapshot = await getDocs(
                            collection(db, name)
                        );

                        assert.equal(
                            snapshot.empty,
                            true,
                            `${name} was not cleaned up`
                        );
                    }
                }
            );
        } finally {
            await testEnv.cleanup();
        }
    }
});


// ==================================================
// USER ACCOUNT SECURITY
// ==================================================

test("BL01 - Student can read own profile", async () => {
    const snapshot = await assertSucceeds(
        getDoc(doc(studentDb, "users", STUDENT_UID))
    );

    assert.equal(snapshot.exists(), true);
    assert.equal(snapshot.data().role, "STUDENT_STAFF");
});

test("BL02 - Student cannot read another user profile", async () => {
    await assertFails(
        getDoc(doc(studentDb, "users", OTHER_UID))
    );
});

test("BL03 - Administrator can read student profile", async () => {
    const snapshot = await assertSucceeds(
        getDoc(doc(adminDb, "users", STUDENT_UID))
    );

    assert.equal(snapshot.exists(), true);
});

test("BL04 - Guest cannot read user profile", async () => {
    await assertFails(
        getDoc(doc(guestDb, "users", STUDENT_UID))
    );
});

test("BL05 - Student can update permitted profile fields", async () => {
    await assertSucceeds(
        updateDoc(
            doc(studentDb, "users", STUDENT_UID),
            {
                name: "Updated Student",
                campusLocation: "KK9 / UM"
            }
        )
    );

    const stored = await readStoredDocument(
        "users",
        STUDENT_UID
    );

    assert.equal(stored.name, "Updated Student");
    assert.equal(stored.campusLocation, "KK9 / UM");
});

test("BL06 - Student cannot escalate own role", async () => {
    await assertFails(
        updateDoc(
            doc(studentDb, "users", STUDENT_UID),
            {
                role: "FACILITIES_ADMIN"
            }
        )
    );

    const stored = await readStoredDocument(
        "users",
        STUDENT_UID
    );

    assert.equal(stored.role, "STUDENT_STAFF");
});

test("BL07 - Student cannot change reportsSubmitted directly", async () => {
    await assertFails(
        updateDoc(
            doc(studentDb, "users", STUDENT_UID),
            {
                reportsSubmitted: 999
            }
        )
    );

    const stored = await readStoredDocument(
        "users",
        STUDENT_UID
    );

    assert.equal(stored.reportsSubmitted, 0);
});

test("BL08 - Student cannot delete own profile", async () => {
    await assertFails(
        deleteDoc(doc(studentDb, "users", STUDENT_UID))
    );

    assert.ok(
        await readStoredDocument("users", STUDENT_UID)
    );
});


// ==================================================
// WATER STATION SECURITY
// ==================================================

test("BL09 - Authenticated student can list stations", async () => {
    const snapshot = await assertSucceeds(
        getDocs(collection(studentDb, "stations"))
    );

    assert.equal(snapshot.size, 2);
});

test("BL10 - Guest cannot list stations", async () => {
    await assertFails(
        getDocs(collection(guestDb, "stations"))
    );
});

test("BL11 - Student cannot create a station", async () => {
    await assertFails(
        setDoc(
            doc(studentDb, "stations", "NEW-STATION"),
            stationData()
        )
    );

    assert.equal(
        await readStoredDocument("stations", "NEW-STATION"),
        null
    );
});

test("BL12 - Administrator can create a station", async () => {
    await assertSucceeds(
        setDoc(
            doc(adminDb, "stations", "NEW-STATION"),
            stationData()
        )
    );

    assert.ok(
        await readStoredDocument("stations", "NEW-STATION")
    );
});

test("BL13 - Student cannot modify station status", async () => {
    await assertFails(
        updateDoc(
            doc(studentDb, "stations", STATION_ID),
            {
                status: "Out of Order",
                lastUpdated: serverTimestamp()
            }
        )
    );

    const stored = await readStoredDocument(
        "stations",
        STATION_ID
    );

    assert.equal(stored.status, "Working");
});

test("BL14 - Administrator can update valid station status", async () => {
    await assertSucceeds(
        updateDoc(
            doc(adminDb, "stations", STATION_ID),
            {
                status: "Low Pressure",
                lastUpdated: serverTimestamp()
            }
        )
    );

    const stored = await readStoredDocument(
        "stations",
        STATION_ID
    );

    assert.equal(stored.status, "Low Pressure");
});

test("BL15 - Invalid station status is rejected", async () => {
    await assertFails(
        updateDoc(
            doc(adminDb, "stations", STATION_ID),
            {
                status: "Unknown",
                lastUpdated: serverTimestamp()
            }
        )
    );

    const stored = await readStoredDocument(
        "stations",
        STATION_ID
    );

    assert.equal(stored.status, "Working");
});


// ==================================================
// CROWDSOURCED REPORT SECURITY
// ==================================================

test("BL16 - Student can submit a valid report", async () => {
    await assertSucceeds(
        setDoc(
            doc(studentDb, "reports", "NEW-REPORT"),
            reportData()
        )
    );

    const stored = await readStoredDocument(
        "reports",
        "NEW-REPORT"
    );

    assert.equal(stored.userId, STUDENT_UID);
    assert.equal(stored.status, "Pending");
});

test("BL17 - Guest cannot submit a report", async () => {
    const reportId = "GUEST-CREATION-REPORT";

    // Confirm that the target document does not exist.
    assert.equal(
        await readStoredDocument("reports", reportId),
        null
    );

    // Attempt to create a new report without authentication.
    await assertFails(
        setDoc(
            doc(guestDb, "reports", reportId),
            reportData()
        )
    );

    // Confirm that the rejected write created no document.
    assert.equal(
        await readStoredDocument("reports", reportId),
        null
    );
});

test("BL18 - Spoofed report owner is rejected", async () => {
    await assertFails(
        setDoc(
            doc(studentDb, "reports", "NEW-REPORT"),
            reportData({
                userId: OTHER_UID
            })
        )
    );
});

test("BL19 - Report for nonexistent station is rejected", async () => {
    await assertFails(
        setDoc(
            doc(studentDb, "reports", "NEW-REPORT"),
            reportData({
                stationId: "MISSING-STATION"
            })
        )
    );
});

test("BL20 - Invalid report rating is rejected", async () => {
    await assertFails(
        setDoc(
            doc(studentDb, "reports", "NEW-REPORT"),
            reportData({
                rating: 6
            })
        )
    );
});

test("BL21 - Invalid report issue category is rejected", async () => {
    await assertFails(
        setDoc(
            doc(studentDb, "reports", "NEW-REPORT"),
            reportData({
                issueCategory: "Unknown Category"
            })
        )
    );
});

test("BL22 - Invalid report photo URL is rejected", async () => {
    await assertFails(
        setDoc(
            doc(studentDb, "reports", "NEW-REPORT"),
            reportData({
                photoUrl: "content://local/photo"
            })
        )
    );
});

test("BL23 - Student can query own reports", async () => {
    const ownReports = query(
        collection(studentDb, "reports"),
        where("userId", "==", STUDENT_UID)
    );

    const snapshot = await assertSucceeds(
        getDocs(ownReports)
    );

    assert.equal(snapshot.size, 1);
    assert.equal(snapshot.docs[0].id, REPORT_ID);
});

test("BL24 - Student cannot read another student's report", async () => {
    await assertFails(
        getDoc(doc(studentDb, "reports", OTHER_REPORT_ID))
    );

    await assertFails(
        getDoc(doc(otherDb, "reports", REPORT_ID))
    );
});

test("BL25 - Administrator can list all reports", async () => {
    const snapshot = await assertSucceeds(
        getDocs(collection(adminDb, "reports"))
    );

    assert.equal(snapshot.size, 2);
});

test("BL26 - Student cannot modify report status", async () => {
    await assertFails(
        updateDoc(
            doc(studentDb, "reports", REPORT_ID),
            {
                status: "Resolved"
            }
        )
    );

    const stored = await readStoredDocument(
        "reports",
        REPORT_ID
    );

    assert.equal(stored.status, "Pending");
});


// ==================================================
// MAINTENANCE NOTIFICATION SECURITY
// ==================================================

test("BL27 - Guest cannot list notifications", async () => {
    await assertFails(
        getDocs(collection(guestDb, "notifications"))
    );
});

test("BL28 - Student can list notifications", async () => {
    const snapshot = await assertSucceeds(
        getDocs(collection(studentDb, "notifications"))
    );

    assert.equal(snapshot.size, 1);
});

test("BL29 - Student cannot create notification", async () => {
    await assertFails(
        setDoc(
            doc(studentDb, "notifications", "NEW-NOTIFICATION"),
            notificationData()
        )
    );
});

test("BL30 - Administrator can create general advisory", async () => {
    await assertSucceeds(
        setDoc(
            doc(adminDb, "notifications", "NEW-NOTIFICATION"),
            notificationData()
        )
    );

    const stored = await readStoredDocument(
        "notifications",
        "NEW-NOTIFICATION"
    );

    assert.deepEqual(stored.reportIds, []);
    assert.equal(stored.status, "In Progress");
});

test("BL31 - Blank notification title is rejected", async () => {
    await assertFails(
        setDoc(
            doc(adminDb, "notifications", "NEW-NOTIFICATION"),
            notificationData({
                title: "   "
            })
        )
    );
});

test("BL32 - Notification without reportIds is rejected", async () => {
    const data = notificationData();

    delete data.reportIds;

    await assertFails(
        setDoc(
            doc(adminDb, "notifications", "NEW-NOTIFICATION"),
            data
        )
    );
});

test("BL33 - Student cannot update notification status", async () => {
    await assertFails(
        updateDoc(
            doc(studentDb, "notifications", NOTIFICATION_ID),
            {
                status: "Repaired"
            }
        )
    );
});

test("BL34 - Administrator can update general advisory status", async () => {
    await assertSucceeds(
        updateDoc(
            doc(adminDb, "notifications", NOTIFICATION_ID),
            {
                status: "Repaired"
            }
        )
    );

    const stored = await readStoredDocument(
        "notifications",
        NOTIFICATION_ID
    );

    assert.equal(stored.status, "Repaired");
    assert.deepEqual(stored.reportIds, []);
});

test("BL35 - Administrator cannot modify notification content", async () => {
    await assertFails(
        updateDoc(
            doc(adminDb, "notifications", NOTIFICATION_ID),
            {
                title: "Unauthorized replacement title"
            }
        )
    );

    const stored = await readStoredDocument(
        "notifications",
        NOTIFICATION_ID
    );

    assert.equal(stored.title, "Maintenance Advisory");
});

test("BL36 - Administrator can delete general advisory", async () => {
    await assertSucceeds(
        deleteDoc(
            doc(adminDb, "notifications", NOTIFICATION_ID)
        )
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        null
    );
});


// ==================================================
// BASELINE CHARACTERIZATION TESTS
//
// These tests document existing limitations.
// Passing these tests does NOT establish that the
// current coordinated maintenance workflow is secure.
// ==================================================

characterizationTest("BC01 - Existing rules reject linked notification creation", async () => {
    await assertFails(
        setDoc(
            doc(adminDb, "notifications", LINKED_NOTIFICATION_ID),
            notificationData({
                reportIds: [REPORT_ID]
            })
        )
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            LINKED_NOTIFICATION_ID
        ),
        null
    );
});

characterizationTest("BC02 - Existing rules reject coordinated maintenance initiation", async () => {
    const batch = writeBatch(adminDb);

    batch.set(
        doc(adminDb, "notifications", LINKED_NOTIFICATION_ID),
        notificationData({
            reportIds: [REPORT_ID]
        })
    );

    batch.update(
        doc(adminDb, "stations", STATION_ID),
        {
            status: "Out of Order",
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId:
                LINKED_NOTIFICATION_ID
        }
    );

    batch.update(
        doc(adminDb, "reports", REPORT_ID),
        {
            status: "In Progress",
            maintenanceNotificationId:
                LINKED_NOTIFICATION_ID
        }
    );

    await assertFails(batch.commit());

    const station = await readStoredDocument(
        "stations",
        STATION_ID
    );

    const report = await readStoredDocument(
        "reports",
        REPORT_ID
    );

    assert.equal(station.status, "Working");
    assert.equal(report.status, "Pending");

    assert.equal(
        station.activeMaintenanceNotificationId,
        undefined
    );

    assert.equal(
        report.maintenanceNotificationId,
        undefined
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            LINKED_NOTIFICATION_ID
        ),
        null
    );
});

characterizationTest("BC03 - Existing rules allow independent linked report status modification", async () => {
    await seedActiveMaintenance();

    await assertSucceeds(
        updateDoc(
            doc(adminDb, "reports", REPORT_ID),
            {
                status: "Resolved"
            }
        )
    );

    const report = await readStoredDocument(
        "reports",
        REPORT_ID
    );

    const notification = await readStoredDocument(
        "notifications",
        LINKED_NOTIFICATION_ID
    );

    assert.equal(report.status, "Resolved");
    assert.equal(notification.status, "In Progress");

    assert.equal(
        report.maintenanceNotificationId,
        LINKED_NOTIFICATION_ID
    );
});

characterizationTest("BC04 - Existing rules allow station association removal through replacement", async () => {
    await seedActiveMaintenance();

    await assertSucceeds(
        setDoc(
            doc(adminDb, "stations", STATION_ID),
            stationData({
                status: "Working"
            })
        )
    );

    const station = await readStoredDocument(
        "stations",
        STATION_ID
    );

    const notification = await readStoredDocument(
        "notifications",
        LINKED_NOTIFICATION_ID
    );

    assert.equal(station.status, "Working");

    assert.equal(
        station.activeMaintenanceNotificationId,
        undefined
    );

    assert.equal(notification.status, "In Progress");
});

characterizationTest("BC05 - Existing rules allow deletion of linked report", async () => {
    await seedActiveMaintenance();

    await assertSucceeds(
        deleteDoc(
            doc(adminDb, "reports", REPORT_ID)
        )
    );

    assert.equal(
        await readStoredDocument("reports", REPORT_ID),
        null
    );

    const notification = await readStoredDocument(
        "notifications",
        LINKED_NOTIFICATION_ID
    );

    assert.deepEqual(
        notification.reportIds,
        [REPORT_ID]
    );
});

characterizationTest("BC06 - Existing rules allow deletion of actively associated station", async () => {
    await seedActiveMaintenance();

    await assertSucceeds(
        deleteDoc(
            doc(adminDb, "stations", STATION_ID)
        )
    );

    assert.equal(
        await readStoredDocument("stations", STATION_ID),
        null
    );

    const notification = await readStoredDocument(
        "notifications",
        LINKED_NOTIFICATION_ID
    );

    const report = await readStoredDocument(
        "reports",
        REPORT_ID
    );

    assert.equal(notification.stationId, STATION_ID);
    assert.equal(report.stationId, STATION_ID);
});
