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
    runTransaction,
    serverTimestamp,
    deleteField
} = require("firebase/firestore");


// ==================================================
// ISOLATED TEST CONFIGURATION
// ==================================================

const PROJECT_ID = "demo-safesip-um";
const EMULATOR_HOST = "127.0.0.1";
const EMULATOR_PORT = 8080;

const STUDENT_UID = "maintenance-student";
const OTHER_UID = "maintenance-other-student";
const ADMIN_UID = "maintenance-admin";

const STATION_ID = "MAINT-ST-01";
const OTHER_STATION_ID = "MAINT-ST-02";

const REPORT_1 = "MAINT-REPORT-01";
const REPORT_2 = "MAINT-REPORT-02";
const REPORT_3 = "MAINT-REPORT-03";
const REPORT_4 = "MAINT-REPORT-04";
const OTHER_REPORT = "MAINT-OTHER-REPORT";

const NOTIFICATION_ID = "MAINT-NOTIFICATION-01";
const SECOND_NOTIFICATION_ID = "MAINT-NOTIFICATION-02";

const ROOT_DIR = path.join(__dirname, "..");

const RULES_PATH = path.join(
    ROOT_DIR,
    "firestore.rules"
);

let testEnv;
let studentDb;
let otherDb;
let adminDb;
let guestDb;


// ==================================================
// EMULATOR SAFETY VERIFICATION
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
        name: "Maintenance Test Station",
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
        feedback: "The station requires maintenance.",
        photoUrl: "",
        status: "Pending",
        createdAt: serverTimestamp(),
        ...overrides
    };
}

function notificationData(reportIds, overrides = {}) {
    return {
        stationId: STATION_ID,
        title: "Scheduled Maintenance",
        message: "Facilities personnel are inspecting the station.",
        status: "In Progress",
        createdAt: serverTimestamp(),
        reportIds: [...reportIds],
        ...overrides
    };
}


// ==================================================
// INDEPENDENT TEST FIXTURES
// ==================================================

async function seedTestData() {
    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            const db = context.firestore();
            const batch = writeBatch(db);

            batch.set(
                doc(db, "users", STUDENT_UID),
                userData(
                    "Maintenance Student",
                    "maintenance-student@example.com",
                    "STUDENT_STAFF"
                )
            );

            batch.set(
                doc(db, "users", OTHER_UID),
                userData(
                    "Other Maintenance Student",
                    "maintenance-other@example.com",
                    "STUDENT_STAFF"
                )
            );

            batch.set(
                doc(db, "users", ADMIN_UID),
                userData(
                    "Maintenance Administrator",
                    "maintenance-admin@example.com",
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
                    name: "Other Maintenance Test Station"
                })
            );

            batch.set(
                doc(db, "reports", REPORT_1),
                reportData()
            );

            batch.set(
                doc(db, "reports", REPORT_2),
                reportData({
                    userId: OTHER_UID,
                    issueCategory: "Leaking Tap"
                })
            );

            batch.set(
                doc(db, "reports", REPORT_3),
                reportData({
                    issueCategory: "Low Pressure"
                })
            );

            batch.set(
                doc(db, "reports", REPORT_4),
                reportData({
                    issueCategory: "Broken Cooler"
                })
            );

            batch.set(
                doc(db, "reports", OTHER_REPORT),
                reportData({
                    stationId: OTHER_STATION_ID
                })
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
// COORDINATED WRITE HELPERS
//
// These helpers deliberately do not implement the
// repository's client-side validation.
//
// Invalid requests must be rejected by Firestore,
// rather than by JavaScript validation.
// ==================================================

function buildStartBatch(
    db,
    {
        stationId = STATION_ID,
        notificationId = NOTIFICATION_ID,
        reportIds = [REPORT_1],
        stationStatus = "Out of Order",
        notificationOverrides = {}
    } = {}
) {
    const batch = writeBatch(db);

    batch.set(
        doc(db, "notifications", notificationId),
        notificationData(reportIds, {
            stationId: stationId,
            ...notificationOverrides
        })
    );

    batch.update(
        doc(db, "stations", stationId),
        {
            status: stationStatus,
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId:
                notificationId
        }
    );

    for (const reportId of reportIds) {
        batch.update(
            doc(db, "reports", reportId),
            {
                status: "In Progress",
                maintenanceNotificationId:
                    notificationId
            }
        );
    }

    return batch;
}

function buildCompletionBatch(
    db,
    {
        stationId = STATION_ID,
        notificationId = NOTIFICATION_ID,
        reportIds = [REPORT_1],
        finalStationStatus = "Working"
    } = {}
) {
    const batch = writeBatch(db);

    for (const reportId of reportIds) {
        batch.update(
            doc(db, "reports", reportId),
            {
                status: "Resolved"
            }
        );
    }

    batch.update(
        doc(db, "stations", stationId),
        {
            status: finalStationStatus,
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId:
                deleteField()
        }
    );

    batch.update(
        doc(db, "notifications", notificationId),
        {
            status: "Repaired"
        }
    );

    return batch;
}


// ==================================================
// MAINTENANCE STATE ASSERTIONS
// ==================================================

async function assertMaintenanceStarted(
    reportIds,
    stationStatus = "Out of Order",
    notificationId = NOTIFICATION_ID,
    stationId = STATION_ID
) {
    const notification = await readStoredDocument(
        "notifications",
        notificationId
    );

    assert.ok(notification);

    assert.equal(
        notification.stationId,
        stationId
    );

    assert.equal(
        notification.status,
        "In Progress"
    );

    assert.deepEqual(
        notification.reportIds,
        reportIds
    );

    assert.ok(notification.createdAt);

    const station = await readStoredDocument(
        "stations",
        stationId
    );

    assert.ok(station);

    assert.equal(
        station.status,
        stationStatus
    );

    assert.equal(
        station.activeMaintenanceNotificationId,
        notificationId
    );

    assert.ok(station.lastUpdated);

    for (const reportId of reportIds) {
        const report = await readStoredDocument(
            "reports",
            reportId
        );

        assert.ok(report);

        assert.equal(
            report.stationId,
            stationId
        );

        assert.equal(
            report.status,
            "In Progress"
        );

        assert.equal(
            report.maintenanceNotificationId,
            notificationId
        );
    }
}

async function assertMaintenanceCompleted(
    reportIds,
    finalStationStatus = "Working",
    notificationId = NOTIFICATION_ID,
    stationId = STATION_ID
) {
    const notification = await readStoredDocument(
        "notifications",
        notificationId
    );

    assert.ok(notification);

    assert.equal(
        notification.status,
        "Repaired"
    );

    assert.equal(
        notification.stationId,
        stationId
    );

    assert.deepEqual(
        notification.reportIds,
        reportIds
    );

    const station = await readStoredDocument(
        "stations",
        stationId
    );

    assert.ok(station);

    assert.equal(
        station.status,
        finalStationStatus
    );

    assert.equal(
        Object.hasOwn(
            station,
            "activeMaintenanceNotificationId"
        ),
        false
    );

    assert.ok(station.lastUpdated);

    for (const reportId of reportIds) {
        const report = await readStoredDocument(
            "reports",
            reportId
        );

        assert.ok(report);

        assert.equal(
            report.status,
            "Resolved"
        );

        assert.equal(
            report.stationId,
            stationId
        );

        // Historical association must be retained.
        assert.equal(
            report.maintenanceNotificationId,
            notificationId
        );
    }
}

async function assertMaintenanceNotStarted(
    reportIds = [REPORT_1],
    notificationId = NOTIFICATION_ID
) {
    assert.equal(
        await readStoredDocument(
            "notifications",
            notificationId
        ),
        null
    );

    const station = await readStoredDocument(
        "stations",
        STATION_ID
    );

    assert.ok(station);

    assert.equal(
        station.status,
        "Working"
    );

    assert.equal(
        Object.hasOwn(
            station,
            "activeMaintenanceNotificationId"
        ),
        false
    );

    for (const reportId of reportIds) {
        const report = await readStoredDocument(
            "reports",
            reportId
        );

        assert.ok(report);

        assert.equal(
            report.status,
            "Pending"
        );

        assert.equal(
            Object.hasOwn(
                report,
                "maintenanceNotificationId"
            ),
            false
        );
    }
}


// ==================================================
// ENVIRONMENT SETUP AND CLEANUP
// ==================================================

before(async () => {
    await verifyEmulatorSafety();

    console.log(`Maintenance project: ${PROJECT_ID}`);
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
            email: "maintenance-student@example.com"
        }
    ).firestore();

    otherDb = testEnv.authenticatedContext(
        OTHER_UID,
        {
            email: "maintenance-other@example.com"
        }
    ).firestore();

    adminDb = testEnv.authenticatedContext(
        ADMIN_UID,
        {
            email: "maintenance-admin@example.com"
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
// SUCCESSFUL MAINTENANCE INITIATION
// ==================================================

test("MT01 - Administrator can initiate maintenance with one report", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertMaintenanceStarted(
        [REPORT_1]
    );
});

test("MT02 - Administrator can initiate maintenance with two reports", async () => {
    const reportIds = [
        REPORT_1,
        REPORT_2
    ];

    await assertSucceeds(
        buildStartBatch(adminDb, {
            reportIds: reportIds
        }).commit()
    );

    await assertMaintenanceStarted(
        reportIds
    );
});

test("MT03 - Administrator can initiate maintenance with three reports", async () => {
    const reportIds = [
        REPORT_1,
        REPORT_2,
        REPORT_3
    ];

    await assertSucceeds(
        buildStartBatch(adminDb, {
            reportIds: reportIds
        }).commit()
    );

    await assertMaintenanceStarted(
        reportIds
    );

    const unselectedReport = await readStoredDocument(
        "reports",
        REPORT_4
    );

    assert.equal(
        unselectedReport.status,
        "Pending"
    );

    assert.equal(
        Object.hasOwn(
            unselectedReport,
            "maintenanceNotificationId"
        ),
        false
    );
});

test("MT04 - Maintenance can start with Low Pressure station condition", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb, {
            stationStatus: "Low Pressure"
        }).commit()
    );

    await assertMaintenanceStarted(
        [REPORT_1],
        "Low Pressure"
    );
});


// ==================================================
// SUCCESSFUL MAINTENANCE COMPLETION
// ==================================================

test("MT05 - Administrator can complete maintenance with one report", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertMaintenanceStarted(
        [REPORT_1]
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb).commit()
    );

    await assertMaintenanceCompleted(
        [REPORT_1]
    );
});

test("MT06 - Administrator can complete maintenance with two reports", async () => {
    const reportIds = [
        REPORT_1,
        REPORT_2
    ];

    await assertSucceeds(
        buildStartBatch(adminDb, {
            reportIds: reportIds
        }).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb, {
            reportIds: reportIds
        }).commit()
    );

    await assertMaintenanceCompleted(
        reportIds
    );
});

test("MT07 - Administrator can complete maintenance with three reports", async () => {
    const reportIds = [
        REPORT_1,
        REPORT_2,
        REPORT_3
    ];

    await assertSucceeds(
        buildStartBatch(adminDb, {
            reportIds: reportIds
        }).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb, {
            reportIds: reportIds
        }).commit()
    );

    await assertMaintenanceCompleted(
        reportIds
    );
});

test("MT08 - Completed maintenance may leave station at Low Pressure", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb, {
            finalStationStatus: "Low Pressure"
        }).commit()
    );

    await assertMaintenanceCompleted(
        [REPORT_1],
        "Low Pressure"
    );
});

test("MT09 - Completed maintenance may leave station Out of Order", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb, {
            finalStationStatus: "Out of Order"
        }).commit()
    );

    await assertMaintenanceCompleted(
        [REPORT_1],
        "Out of Order"
    );
});


// ==================================================
// INITIAL AUTHORIZATION AND LIMIT TESTS
// ==================================================

test("MT10 - Student cannot initiate coordinated maintenance", async () => {
    await assertFails(
        buildStartBatch(studentDb).commit()
    );

    await assertMaintenanceNotStarted();
});

test("MT11 - Guest cannot initiate coordinated maintenance", async () => {
    await assertFails(
        buildStartBatch(guestDb).commit()
    );

    await assertMaintenanceNotStarted();
});

test("MT12 - Maintenance cannot exceed three associated reports", async () => {
    const reportIds = [
        REPORT_1,
        REPORT_2,
        REPORT_3,
        REPORT_4
    ];

    await assertFails(
        buildStartBatch(adminDb, {
            reportIds: reportIds
        }).commit()
    );

    await assertMaintenanceNotStarted(
        reportIds
    );

});

// ==================================================
// EXTENDED INITIATION VALIDATION
// ==================================================

test("MT13 - Duplicate report IDs are rejected", async () => {
    await assertFails(
        buildStartBatch(adminDb, {
            reportIds: [REPORT_1, REPORT_1]
        }).commit()
    );

    await assertMaintenanceNotStarted();
});

test("MT14 - Reports belonging to another station are rejected", async () => {
    await assertFails(
        buildStartBatch(adminDb, {
            reportIds: [REPORT_1, OTHER_REPORT]
        }).commit()
    );

    await assertMaintenanceNotStarted([
        REPORT_1,
        OTHER_REPORT
    ]);
});

test("MT15 - Maintenance cannot start with Working station condition", async () => {
    await assertFails(
        buildStartBatch(adminDb, {
            stationStatus: "Working"
        }).commit()
    );

    await assertMaintenanceNotStarted();
});

test("MT16 - Invalid maintenance station condition is rejected", async () => {
    await assertFails(
        buildStartBatch(adminDb, {
            stationStatus: "Under Maintenance"
        }).commit()
    );

    await assertMaintenanceNotStarted();
});

test("MT17 - Maintenance notification cannot start as Repaired", async () => {
    await assertFails(
        buildStartBatch(adminDb, {
            notificationOverrides: {
                status: "Repaired"
            }
        }).commit()
    );

    await assertMaintenanceNotStarted();
});

test("MT18 - Maintenance cannot reference a nonexistent report", async () => {
    const missingReportId = "MAINT-MISSING-REPORT";

    const batch = writeBatch(adminDb);

    batch.set(
        doc(adminDb, "notifications", NOTIFICATION_ID),
        notificationData([
            REPORT_1,
            missingReportId
        ])
    );

    batch.update(
        doc(adminDb, "stations", STATION_ID),
        {
            status: "Out of Order",
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId:
                NOTIFICATION_ID
        }
    );

    batch.update(
        doc(adminDb, "reports", REPORT_1),
        {
            status: "In Progress",
            maintenanceNotificationId:
                NOTIFICATION_ID
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceNotStarted();

    assert.equal(
        await readStoredDocument(
            "reports",
            missingReportId
        ),
        null
    );
});

test("MT19 - Maintenance cannot start with a resolved report", async () => {
    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            await updateDoc(
                doc(
                    context.firestore(),
                    "reports",
                    REPORT_1
                ),
                {
                    status: "Resolved"
                }
            );
        }
    );

    const originalReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    await assertFails(
        buildStartBatch(adminDb).commit()
    );

    await assertMaintenanceNotStarted([]);

    assert.deepEqual(
        await readStoredDocument(
            "reports",
            REPORT_1
        ),
        originalReport
    );
});

test("MT20 - Maintenance cannot start with an existing In Progress report", async () => {
    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            await updateDoc(
                doc(
                    context.firestore(),
                    "reports",
                    REPORT_1
                ),
                {
                    status: "In Progress"
                }
            );
        }
    );

    const originalReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    await assertFails(
        buildStartBatch(adminDb).commit()
    );

    await assertMaintenanceNotStarted([]);

    assert.deepEqual(
        await readStoredDocument(
            "reports",
            REPORT_1
        ),
        originalReport
    );
});

test("MT21 - Maintenance cannot start twice for the same station", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        buildStartBatch(adminDb, {
            notificationId: SECOND_NOTIFICATION_ID,
            reportIds: [REPORT_2]
        }).commit()
    );

    await assertMaintenanceStarted([REPORT_1]);

    assert.equal(
        await readStoredDocument(
            "notifications",
            SECOND_NOTIFICATION_ID
        ),
        null
    );

    const secondReport = await readStoredDocument(
        "reports",
        REPORT_2
    );

    assert.equal(
        secondReport.status,
        "Pending"
    );

    assert.equal(
        Object.hasOwn(
            secondReport,
            "maintenanceNotificationId"
        ),
        false
    );
});

test("MT22 - Maintenance cannot reuse an already associated report", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb).commit()
    );

    await assertFails(
        buildStartBatch(adminDb, {
            notificationId: SECOND_NOTIFICATION_ID,
            reportIds: [REPORT_1]
        }).commit()
    );

    await assertMaintenanceCompleted([REPORT_1]);

    assert.equal(
        await readStoredDocument(
            "notifications",
            SECOND_NOTIFICATION_ID
        ),
        null
    );
});

// ==================================================
// PARTIAL INITIATION AND ATOMICITY PROTECTION
// ==================================================

test("MT23 - Standalone linked notification creation is rejected", async () => {
    await assertFails(
        setDoc(
            doc(
                adminDb,
                "notifications",
                NOTIFICATION_ID
            ),
            notificationData([REPORT_1])
        )
    );

    await assertMaintenanceNotStarted();
});

test("MT24 - Standalone station association is rejected", async () => {
    await assertFails(
        updateDoc(
            doc(adminDb, "stations", STATION_ID),
            {
                status: "Out of Order",
                lastUpdated: serverTimestamp(),
                activeMaintenanceNotificationId:
                    NOTIFICATION_ID
            }
        )
    );

    await assertMaintenanceNotStarted();
});

test("MT25 - Standalone report association is rejected", async () => {
    await assertFails(
        updateDoc(
            doc(adminDb, "reports", REPORT_1),
            {
                status: "In Progress",
                maintenanceNotificationId:
                    NOTIFICATION_ID
            }
        )
    );

    await assertMaintenanceNotStarted();
});

test("MT26 - Initiation without station update is rejected", async () => {
    const batch = writeBatch(adminDb);

    batch.set(
        doc(adminDb, "notifications", NOTIFICATION_ID),
        notificationData([REPORT_1])
    );

    batch.update(
        doc(adminDb, "reports", REPORT_1),
        {
            status: "In Progress",
            maintenanceNotificationId:
                NOTIFICATION_ID
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceNotStarted();
});

test("MT27 - Initiation without report update is rejected", async () => {
    const batch = writeBatch(adminDb);

    batch.set(
        doc(adminDb, "notifications", NOTIFICATION_ID),
        notificationData([REPORT_1])
    );

    batch.update(
        doc(adminDb, "stations", STATION_ID),
        {
            status: "Out of Order",
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId:
                NOTIFICATION_ID
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceNotStarted();
});

test("MT28 - Initiation without notification creation is rejected", async () => {
    const batch = writeBatch(adminDb);

    batch.update(
        doc(adminDb, "stations", STATION_ID),
        {
            status: "Out of Order",
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId:
                NOTIFICATION_ID
        }
    );

    batch.update(
        doc(adminDb, "reports", REPORT_1),
        {
            status: "In Progress",
            maintenanceNotificationId:
                NOTIFICATION_ID
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceNotStarted();
});

test("MT29 - Initiation with only some selected reports updated is rejected", async () => {
    const batch = writeBatch(adminDb);

    batch.set(
        doc(adminDb, "notifications", NOTIFICATION_ID),
        notificationData([
            REPORT_1,
            REPORT_2
        ])
    );

    batch.update(
        doc(adminDb, "stations", STATION_ID),
        {
            status: "Out of Order",
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId:
                NOTIFICATION_ID
        }
    );

    batch.update(
        doc(adminDb, "reports", REPORT_1),
        {
            status: "In Progress",
            maintenanceNotificationId:
                NOTIFICATION_ID
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceNotStarted([
        REPORT_1,
        REPORT_2
    ]);
});

test("MT30 - Initiation with an unlisted associated report is rejected", async () => {
    const batch = buildStartBatch(adminDb);

    batch.update(
        doc(adminDb, "reports", REPORT_2),
        {
            status: "In Progress",
            maintenanceNotificationId:
                NOTIFICATION_ID
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceNotStarted([
        REPORT_1,
        REPORT_2
    ]);
});

// ==================================================
// EXTENDED COMPLETION VALIDATION
// ==================================================

test("MT31 - Student cannot complete coordinated maintenance", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        buildCompletionBatch(studentDb).commit()
    );

    await assertMaintenanceStarted([REPORT_1]);
});

test("MT32 - Guest cannot complete coordinated maintenance", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        buildCompletionBatch(guestDb).commit()
    );

    await assertMaintenanceStarted([REPORT_1]);
});

test("MT33 - Maintenance cannot be completed with an invalid station condition", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        buildCompletionBatch(adminDb, {
            finalStationStatus: "Unknown"
        }).commit()
    );

    await assertMaintenanceStarted([REPORT_1]);
});

test("MT34 - Completed maintenance cannot be completed again", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb).commit()
    );

    await assertFails(
        buildCompletionBatch(adminDb).commit()
    );

    await assertMaintenanceCompleted([REPORT_1]);
});

test("MT35 - Nonexistent maintenance cannot be completed", async () => {
    await assertFails(
        buildCompletionBatch(adminDb).commit()
    );

    await assertMaintenanceNotStarted();
});

test("MT36 - Maintenance completion cannot modify notification content", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    const originalNotification =
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        );

    const batch = buildCompletionBatch(adminDb);

    batch.update(
        doc(
            adminDb,
            "notifications",
            NOTIFICATION_ID
        ),
        {
            title: "Unauthorized title modification"
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceStarted([REPORT_1]);

    assert.deepEqual(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        originalNotification
    );
});

test("MT37 - Maintenance completion cannot modify reportIds", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    const originalNotification =
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        );

    const batch = buildCompletionBatch(adminDb);

    batch.update(
        doc(
            adminDb,
            "notifications",
            NOTIFICATION_ID
        ),
        {
            reportIds: []
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceStarted([REPORT_1]);

    assert.deepEqual(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        originalNotification
    );
});

// ==================================================
// PARTIAL COMPLETION AND ATOMICITY PROTECTION
// ==================================================

test("MT38 - Standalone linked notification completion is rejected", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        updateDoc(
            doc(
                adminDb,
                "notifications",
                NOTIFICATION_ID
            ),
            {
                status: "Repaired"
            }
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});

test("MT39 - Standalone associated report resolution is rejected", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "reports", REPORT_1),
            {
                status: "Resolved"
            }
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});

test("MT40 - Standalone station association removal is rejected", async () => {
    const {
        deleteField: removeAssociation
    } = require("firebase/firestore");

    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "stations", STATION_ID),
            {
                status: "Working",
                lastUpdated: serverTimestamp(),
                activeMaintenanceNotificationId:
                    removeAssociation()
            }
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});

test("MT41 - Completion without station update is rejected", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    const batch = writeBatch(adminDb);

    batch.update(
        doc(
            adminDb,
            "notifications",
            NOTIFICATION_ID
        ),
        {
            status: "Repaired"
        }
    );

    batch.update(
        doc(adminDb, "reports", REPORT_1),
        {
            status: "Resolved"
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceStarted([REPORT_1]);
});

test("MT42 - Completion without report resolution is rejected", async () => {
    const {
        deleteField: removeAssociation
    } = require("firebase/firestore");

    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    const batch = writeBatch(adminDb);

    batch.update(
        doc(
            adminDb,
            "notifications",
            NOTIFICATION_ID
        ),
        {
            status: "Repaired"
        }
    );

    batch.update(
        doc(adminDb, "stations", STATION_ID),
        {
            status: "Working",
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId:
                removeAssociation()
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceStarted([REPORT_1]);
});

test("MT43 - Completion without notification update is rejected", async () => {
    const {
        deleteField: removeAssociation
    } = require("firebase/firestore");

    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    const batch = writeBatch(adminDb);

    batch.update(
        doc(adminDb, "stations", STATION_ID),
        {
            status: "Working",
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId:
                removeAssociation()
        }
    );

    batch.update(
        doc(adminDb, "reports", REPORT_1),
        {
            status: "Resolved"
        }
    );

    await assertFails(batch.commit());

    await assertMaintenanceStarted([REPORT_1]);
});

test("MT44 - Completion with only some associated reports resolved is rejected", async () => {
    const {
        deleteField: removeAssociation
    } = require("firebase/firestore");

    const reportIds = [
        REPORT_1,
        REPORT_2
    ];

    await assertSucceeds(
        buildStartBatch(adminDb, {
            reportIds
        }).commit()
    );

    const batch = writeBatch(adminDb);

    batch.update(
        doc(
            adminDb,
            "notifications",
            NOTIFICATION_ID
        ),
        {
            status: "Repaired"
        }
    );

    batch.update(
        doc(adminDb, "stations", STATION_ID),
        {
            status: "Working",
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId:
                removeAssociation()
        }
    );

    batch.update(
        doc(adminDb, "reports", REPORT_1),
        {
            status: "Resolved"
        }
    );

    // REPORT_2 is deliberately not resolved.

    await assertFails(batch.commit());

    await assertMaintenanceStarted(reportIds);
});
// ==================================================
// MAINTENANCE ASSOCIATION PROTECTION TESTS
// ==================================================

test("MT45 - Active station condition cannot be changed independently", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "stations", STATION_ID),
            {
                status: "Working",
                lastUpdated: serverTimestamp()
            }
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});


test("MT46 - Active station name cannot be modified independently", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    const originalStation = await readStoredDocument(
        "stations",
        STATION_ID
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "stations", STATION_ID),
            {
                name: "Unauthorized Station Name",
                lastUpdated: serverTimestamp()
            }
        )
    );

    const storedStation = await readStoredDocument(
        "stations",
        STATION_ID
    );

    assert.equal(
        storedStation.name,
        originalStation.name
    );

    await assertMaintenanceStarted([REPORT_1]);
});


test("MT47 - Active station association cannot be replaced", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "stations", STATION_ID),
            {
                activeMaintenanceNotificationId:
                    "UNAUTHORIZED-NOTIFICATION",
                lastUpdated: serverTimestamp()
            }
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});


test("MT48 - Active maintenance station cannot be deleted", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        deleteDoc(
            doc(adminDb, "stations", STATION_ID)
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});


test("MT49 - Associated report cannot independently return to Pending", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "reports", REPORT_1),
            {
                status: "Pending"
            }
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});


test("MT50 - Report maintenance association cannot be removed", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "reports", REPORT_1),
            {
                maintenanceNotificationId:
                    deleteField()
            }
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});


test("MT51 - Report maintenance association cannot be replaced", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "reports", REPORT_1),
            {
                maintenanceNotificationId:
                    "UNAUTHORIZED-NOTIFICATION"
            }
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});


test("MT52 - Associated report feedback cannot be modified", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    const originalReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "reports", REPORT_1),
            {
                feedback: "Unauthorized feedback modification"
            }
        )
    );

    const storedReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    assert.equal(
        storedReport.feedback,
        originalReport.feedback
    );

    await assertMaintenanceStarted([REPORT_1]);
});


test("MT53 - Associated report cannot be deleted during maintenance", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        deleteDoc(
            doc(adminDb, "reports", REPORT_1)
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});


test("MT54 - Active linked notification cannot be deleted", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertFails(
        deleteDoc(
            doc(adminDb, "notifications", NOTIFICATION_ID)
        )
    );

    await assertMaintenanceStarted([REPORT_1]);
});


test("MT55 - Completed linked notification cannot be deleted", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb).commit()
    );

    await assertFails(
        deleteDoc(
            doc(adminDb, "notifications", NOTIFICATION_ID)
        )
    );

    await assertMaintenanceCompleted(
        [REPORT_1],
        "Working"
    );
});


test("MT56 - Completed associated report cannot be deleted", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb).commit()
    );

    await assertFails(
        deleteDoc(
            doc(adminDb, "reports", REPORT_1)
        )
    );

    await assertMaintenanceCompleted(
        [REPORT_1],
        "Working"
    );
});


test("MT57 - Completed associated report cannot be reopened independently", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb).commit()
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "reports", REPORT_1),
            {
                status: "Pending"
            }
        )
    );

    await assertMaintenanceCompleted(
        [REPORT_1],
        "Working"
    );
});


test("MT58 - Completed linked notification cannot be reopened", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb).commit()
    );

    await assertFails(
        updateDoc(
            doc(adminDb, "notifications", NOTIFICATION_ID),
            {
                status: "In Progress"
            }
        )
    );

    await assertMaintenanceCompleted(
        [REPORT_1],
        "Working"
    );
});


// ==================================================
// BACKWARD COMPATIBILITY TESTS
// ==================================================

test("MT59 - Administrator can independently update an unassociated report", async () => {
    const originalReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    assert.ok(originalReport);

    assert.equal(
        originalReport.status,
        "Pending"
    );

    assert.equal(
        Object.hasOwn(
            originalReport,
            "maintenanceNotificationId"
        ),
        false
    );

    await assertSucceeds(
        updateDoc(
            doc(adminDb, "reports", REPORT_1),
            {
                status: "In Progress"
            }
        )
    );

    const storedReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    assert.equal(
        storedReport.status,
        "In Progress"
    );

    assert.equal(
        Object.hasOwn(
            storedReport,
            "maintenanceNotificationId"
        ),
        false
    );

    await assertSucceeds(
        updateDoc(
            doc(adminDb, "reports", REPORT_1),
            {
                status: "Resolved"
            }
        )
    );

    const resolvedReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    assert.equal(
        resolvedReport.status,
        "Resolved"
    );

    assert.equal(
        Object.hasOwn(
            resolvedReport,
            "maintenanceNotificationId"
        ),
        false
    );
});


test("MT60 - Administrator cannot permanently delete an unassociated station", async () => {
    const disposableStationId = "MT-DISPOSABLE-STATION";

    const stationRef = doc(
        adminDb,
        "stations",
        disposableStationId
    );

    assert.equal(
        await readStoredDocument(
            "stations",
            disposableStationId
        ),
        null
    );

    await assertSucceeds(
        setDoc(
            stationRef,
            stationData({
                name: "Disposable Test Station"
            })
        )
    );

    const createdStation = await readStoredDocument(
        "stations",
        disposableStationId
    );

    assert.ok(createdStation);

    assert.equal(
        Object.hasOwn(
            createdStation,
            "activeMaintenanceNotificationId"
        ),
        false
    );

    await assertFails(
        deleteDoc(stationRef)
    );

    assert.deepEqual(
        await readStoredDocument(
            "stations",
            disposableStationId
        ),
        createdStation
    );
});
// ==================================================
// INCONSISTENT DATABASE STATE TESTS
// ==================================================

test("MT61 - Initiation cannot reuse a pre-associated report without transitioning it", async () => {
    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            await updateDoc(
                doc(context.firestore(), "reports", REPORT_1),
                {
                    status: "In Progress",
                    maintenanceNotificationId: NOTIFICATION_ID
                }
            );
        }
    );

    const originalReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const originalStation = await readStoredDocument(
        "stations",
        STATION_ID
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        null
    );

    const batch = writeBatch(adminDb);

    batch.set(
        doc(adminDb, "notifications", NOTIFICATION_ID),
        notificationData([REPORT_1])
    );

    batch.update(
        doc(adminDb, "stations", STATION_ID),
        {
            status: "Out of Order",
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId: NOTIFICATION_ID
        }
    );

    await assertFails(batch.commit());

    assert.equal(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        null
    );

    assert.deepEqual(
        await readStoredDocument("stations", STATION_ID),
        originalStation
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_1),
        originalReport
    );
});


test("MT62 - Initiation cannot omit a pre-associated report from the required transitions", async () => {
    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            await updateDoc(
                doc(context.firestore(), "reports", REPORT_2),
                {
                    status: "In Progress",
                    maintenanceNotificationId: NOTIFICATION_ID
                }
            );
        }
    );

    const originalStation = await readStoredDocument(
        "stations",
        STATION_ID
    );

    const originalReport1 = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const originalReport2 = await readStoredDocument(
        "reports",
        REPORT_2
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        null
    );

    const batch = writeBatch(adminDb);

    batch.set(
        doc(adminDb, "notifications", NOTIFICATION_ID),
        notificationData([REPORT_1, REPORT_2])
    );

    batch.update(
        doc(adminDb, "stations", STATION_ID),
        {
            status: "Out of Order",
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId: NOTIFICATION_ID
        }
    );

    batch.update(
        doc(adminDb, "reports", REPORT_1),
        {
            status: "In Progress",
            maintenanceNotificationId: NOTIFICATION_ID
        }
    );

    await assertFails(batch.commit());

    assert.equal(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        null
    );

    assert.deepEqual(
        await readStoredDocument("stations", STATION_ID),
        originalStation
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_1),
        originalReport1
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_2),
        originalReport2
    );
});


test("MT63 - Completion cannot omit a prematurely resolved report", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            await updateDoc(
                doc(context.firestore(), "reports", REPORT_1),
                {
                    status: "Resolved"
                }
            );
        }
    );

    const originalStation = await readStoredDocument(
        "stations",
        STATION_ID
    );

    const originalReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const originalNotification = await readStoredDocument(
        "notifications",
        NOTIFICATION_ID
    );

    await assertFails(
        buildCompletionBatch(adminDb, {
            reportIds: []
        }).commit()
    );

    assert.deepEqual(
        await readStoredDocument("stations", STATION_ID),
        originalStation
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_1),
        originalReport
    );

    assert.deepEqual(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        originalNotification
    );
});


test("MT64 - Completion cannot omit one prematurely resolved report from multiple reports", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb, {
            reportIds: [REPORT_1, REPORT_2]
        }).commit()
    );

    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            await updateDoc(
                doc(context.firestore(), "reports", REPORT_2),
                {
                    status: "Resolved"
                }
            );
        }
    );

    const originalStation = await readStoredDocument(
        "stations",
        STATION_ID
    );

    const originalReport1 = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const originalReport2 = await readStoredDocument(
        "reports",
        REPORT_2
    );

    const originalNotification = await readStoredDocument(
        "notifications",
        NOTIFICATION_ID
    );

    await assertFails(
        buildCompletionBatch(adminDb, {
            reportIds: [REPORT_1]
        }).commit()
    );

    assert.deepEqual(
        await readStoredDocument("stations", STATION_ID),
        originalStation
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_1),
        originalReport1
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_2),
        originalReport2
    );

    assert.deepEqual(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        originalNotification
    );
});


test("MT65 - Completion rejects a report associated with the wrong notification", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            await updateDoc(
                doc(context.firestore(), "reports", REPORT_1),
                {
                    maintenanceNotificationId:
                        SECOND_NOTIFICATION_ID
                }
            );
        }
    );

    const originalStation = await readStoredDocument(
        "stations",
        STATION_ID
    );

    const originalReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const originalNotification = await readStoredDocument(
        "notifications",
        NOTIFICATION_ID
    );

    await assertFails(
        buildCompletionBatch(adminDb).commit()
    );

    assert.deepEqual(
        await readStoredDocument("stations", STATION_ID),
        originalStation
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_1),
        originalReport
    );

    assert.deepEqual(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        originalNotification
    );
});


test("MT66 - Completion rejects a station associated with the wrong notification", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await testEnv.withSecurityRulesDisabled(
        async (context) => {
            await updateDoc(
                doc(context.firestore(), "stations", STATION_ID),
                {
                    activeMaintenanceNotificationId:
                        SECOND_NOTIFICATION_ID,
                    lastUpdated: serverTimestamp()
                }
            );
        }
    );

    const originalStation = await readStoredDocument(
        "stations",
        STATION_ID
    );

    const originalReport = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const originalNotification = await readStoredDocument(
        "notifications",
        NOTIFICATION_ID
    );

    await assertFails(
        buildCompletionBatch(adminDb).commit()
    );

    assert.deepEqual(
        await readStoredDocument("stations", STATION_ID),
        originalStation
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_1),
        originalReport
    );

    assert.deepEqual(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        originalNotification
    );
});

test("MT67 - Administrator can create a general advisory for an existing station", async () => {
    const stationBefore = await readStoredDocument(
        "stations",
        STATION_ID
    );

    assert.ok(stationBefore);

    assert.equal(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        null
    );

    await assertSucceeds(
        setDoc(
            doc(adminDb, "notifications", NOTIFICATION_ID),
            notificationData([])
        )
    );

    const storedNotification = await readStoredDocument(
        "notifications",
        NOTIFICATION_ID
    );

    assert.ok(storedNotification);

    assert.equal(
        storedNotification.stationId,
        STATION_ID
    );

    assert.equal(
        storedNotification.status,
        "In Progress"
    );

    assert.deepEqual(
        storedNotification.reportIds,
        []
    );

    assert.ok(storedNotification.createdAt);

    assert.deepEqual(
        await readStoredDocument("stations", STATION_ID),
        stationBefore
    );
});


test("MT68 - Administrator cannot create a general advisory for a nonexistent station", async () => {
    const missingStationId = "MT-MISSING-ADVISORY-STATION";

    assert.equal(
        await readStoredDocument(
            "stations",
            missingStationId
        ),
        null
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        null
    );

    await assertFails(
        setDoc(
            doc(adminDb, "notifications", NOTIFICATION_ID),
            notificationData([], {
                stationId: missingStationId
            })
        )
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        null
    );

    assert.equal(
        await readStoredDocument(
            "stations",
            missingStationId
        ),
        null
    );
});


test("MT69 - Administrator cannot create a general advisory for a deleted station", async () => {
    const deletedStationId = "MT-DELETED-ADVISORY-STATION";

    const stationRef = doc(
        adminDb,
        "stations",
        deletedStationId
    );

    assert.equal(
        await readStoredDocument(
            "stations",
            deletedStationId
        ),
        null
    );

    await assertSucceeds(
        setDoc(
            stationRef,
            stationData({
                name: "Temporary Advisory Test Station"
            })
        )
    );

    assert.ok(
        await readStoredDocument(
            "stations",
            deletedStationId
        )
    );

    // Simulate a station removed through privileged
    // administrative access outside the client application.
    await testEnv.withSecurityRulesDisabled(
        async context => {
            await deleteDoc(
                doc(
                    context.firestore(),
                    "stations",
                    deletedStationId
                )
            );
        }
    );

    assert.equal(
        await readStoredDocument(
            "stations",
            deletedStationId
        ),
        null
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        null
    );

    await assertFails(
        setDoc(
            doc(adminDb, "notifications", NOTIFICATION_ID),
            notificationData([], {
                stationId: deletedStationId
            })
        )
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        null
    );

    assert.equal(
        await readStoredDocument(
            "stations",
            deletedStationId
        ),
        null
    );
});
async function createConcurrentAdminDb() {
    const secondAdminUid = "maintenance-second-admin";
    const secondAdminEmail = "maintenance-second-admin@example.com";

    await testEnv.withSecurityRulesDisabled(async (context) => {
        await setDoc(
            doc(context.firestore(), "users", secondAdminUid),
            userData(
                "Second Maintenance Administrator",
                secondAdminEmail,
                "FACILITIES_ADMIN"
            )
        );
    });

    return testEnv.authenticatedContext(
        secondAdminUid,
        {
            email: secondAdminEmail
        }
    ).firestore();
}


function assertSingleConcurrentSuccess(results) {
    assert.equal(results.length, 2);

    const successfulResults = results.filter(
        result => result.status === "fulfilled"
    );

    const rejectedResults = results.filter(
        result => result.status === "rejected"
    );

    assert.equal(
        successfulResults.length,
        1,
        "Exactly one concurrent operation must succeed."
    );

    assert.equal(
        rejectedResults.length,
        1,
        "Exactly one concurrent operation must be rejected."
    );

    assert.equal(
        rejectedResults[0].reason.code,
        "permission-denied"
    );

    return results.findIndex(
        result => result.status === "fulfilled"
    );
}
test("MT70 - Concurrent maintenance initiation for the same station and report allows only one operation", async () => {
    const secondAdminDb = await createConcurrentAdminDb();

    await assertMaintenanceNotStarted([REPORT_1]);

    const firstBatch = buildStartBatch(adminDb, {
        notificationId: NOTIFICATION_ID,
        reportIds: [REPORT_1]
    });

    const secondBatch = buildStartBatch(secondAdminDb, {
        notificationId: SECOND_NOTIFICATION_ID,
        reportIds: [REPORT_1]
    });

    const results = await Promise.allSettled([
        firstBatch.commit(),
        secondBatch.commit()
    ]);

    const winnerIndex = assertSingleConcurrentSuccess(results);

    const winningNotificationId =
        winnerIndex === 0
            ? NOTIFICATION_ID
            : SECOND_NOTIFICATION_ID;

    const losingNotificationId =
        winnerIndex === 0
            ? SECOND_NOTIFICATION_ID
            : NOTIFICATION_ID;

    await assertMaintenanceStarted(
        [REPORT_1],
        "Out of Order",
        winningNotificationId
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            losingNotificationId
        ),
        null
    );
});
test("MT71 - Concurrent maintenance initiation for the same station with different reports allows only one operation", async () => {
    const secondAdminDb = await createConcurrentAdminDb();

    await assertMaintenanceNotStarted([
        REPORT_1,
        REPORT_2
    ]);

    const reportOneBefore = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const reportTwoBefore = await readStoredDocument(
        "reports",
        REPORT_2
    );

    const firstBatch = buildStartBatch(adminDb, {
        notificationId: NOTIFICATION_ID,
        reportIds: [REPORT_1]
    });

    const secondBatch = buildStartBatch(secondAdminDb, {
        notificationId: SECOND_NOTIFICATION_ID,
        reportIds: [REPORT_2]
    });

    const results = await Promise.allSettled([
        firstBatch.commit(),
        secondBatch.commit()
    ]);

    const winnerIndex = assertSingleConcurrentSuccess(results);

    const winningNotificationId =
        winnerIndex === 0
            ? NOTIFICATION_ID
            : SECOND_NOTIFICATION_ID;

    const losingNotificationId =
        winnerIndex === 0
            ? SECOND_NOTIFICATION_ID
            : NOTIFICATION_ID;

    const winningReportId =
        winnerIndex === 0
            ? REPORT_1
            : REPORT_2;

    const losingReportId =
        winnerIndex === 0
            ? REPORT_2
            : REPORT_1;

    const losingReportBefore =
        winnerIndex === 0
            ? reportTwoBefore
            : reportOneBefore;

    await assertMaintenanceStarted(
        [winningReportId],
        "Out of Order",
        winningNotificationId
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            losingNotificationId
        ),
        null
    );

    assert.deepEqual(
        await readStoredDocument(
            "reports",
            losingReportId
        ),
        losingReportBefore
    );
});
test("MT72 - Concurrent maintenance initiation for different stations allows both operations", async () => {
    const secondAdminDb = await createConcurrentAdminDb();

    await assertMaintenanceNotStarted([REPORT_1]);

    const otherStationBefore = await readStoredDocument(
        "stations",
        OTHER_STATION_ID
    );

    const otherReportBefore = await readStoredDocument(
        "reports",
        OTHER_REPORT
    );

    assert.ok(otherStationBefore);
    assert.ok(otherReportBefore);

    assert.equal(otherStationBefore.status, "Working");
    assert.equal(otherReportBefore.status, "Pending");

    assert.equal(
        Object.hasOwn(
            otherStationBefore,
            "activeMaintenanceNotificationId"
        ),
        false
    );

    assert.equal(
        Object.hasOwn(
            otherReportBefore,
            "maintenanceNotificationId"
        ),
        false
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            SECOND_NOTIFICATION_ID
        ),
        null
    );

    const firstBatch = buildStartBatch(adminDb, {
        stationId: STATION_ID,
        notificationId: NOTIFICATION_ID,
        reportIds: [REPORT_1]
    });

    const secondBatch = buildStartBatch(secondAdminDb, {
        stationId: OTHER_STATION_ID,
        notificationId: SECOND_NOTIFICATION_ID,
        reportIds: [OTHER_REPORT]
    });

    const results = await Promise.allSettled([
        firstBatch.commit(),
        secondBatch.commit()
    ]);

    assert.equal(results.length, 2);

    for (const result of results) {
        assert.equal(
            result.status,
            "fulfilled",
            result.status === "rejected"
                ? String(result.reason)
                : undefined
        );
    }

    await assertMaintenanceStarted(
        [REPORT_1],
        "Out of Order",
        NOTIFICATION_ID,
        STATION_ID
    );

    await assertMaintenanceStarted(
        [OTHER_REPORT],
        "Out of Order",
        SECOND_NOTIFICATION_ID,
        OTHER_STATION_ID
    );
});
test("MT73 - Concurrent completion of the same maintenance operation allows only one completion", async () => {
    const secondAdminDb = await createConcurrentAdminDb();

    await assertSucceeds(
        buildStartBatch(adminDb, {
            reportIds: [REPORT_1]
        }).commit()
    );

    await assertMaintenanceStarted([REPORT_1]);

    const firstBatch = buildCompletionBatch(adminDb, {
        reportIds: [REPORT_1],
        finalStationStatus: "Working"
    });

    const secondBatch = buildCompletionBatch(secondAdminDb, {
        reportIds: [REPORT_1],
        finalStationStatus: "Low Pressure"
    });

    const results = await Promise.allSettled([
        firstBatch.commit(),
        secondBatch.commit()
    ]);

    const winnerIndex = assertSingleConcurrentSuccess(results);

    const expectedFinalStationStatus =
        winnerIndex === 0
            ? "Working"
            : "Low Pressure";

    await assertMaintenanceCompleted(
        [REPORT_1],
        expectedFinalStationStatus
    );
});

function maintenanceTransactionError(code, message) {
    const error = new Error(message);
    error.code = code;
    return error;
}


function isTransactionStationStatus(status) {
    return [
        "Working",
        "Low Pressure",
        "Out of Order"
    ].includes(status);
}


function isTransactionDocumentId(id) {
    return typeof id === "string"
        && id.length > 0
        && id.length <= 150
        && id === id.trim()
        && !id.includes("/")
        && id !== "."
        && id !== ".."
        && !/^__[\s\S]*__$/.test(id);
}


async function verifyTransactionAdministrator(
    transaction,
    db,
    userId
) {
    const profile = await transaction.get(
        doc(db, "users", userId)
    );

    if (!profile.exists()
        || profile.data().role !== "FACILITIES_ADMIN") {

        throw maintenanceTransactionError(
            "permission-denied",
            "Facilities administrator access is required."
        );
    }
}


function verifyTransactionStation(station) {
    if (!station.exists()) {
        throw maintenanceTransactionError(
            "not-found",
            "The selected water station no longer exists."
        );
    }

    if (!isTransactionStationStatus(station.data().status)) {
        throw maintenanceTransactionError(
            "failed-precondition",
            "The water station has an invalid status."
        );
    }
}


function verifyTransactionReport(
    report,
    expectedStationId,
    expectedStatus
) {
    if (!report.exists()) {
        throw maintenanceTransactionError(
            "not-found",
            "A selected report no longer exists."
        );
    }

    const data = report.data();

    if (data.stationId !== expectedStationId) {
        throw maintenanceTransactionError(
            "failed-precondition",
            "All selected reports must belong to the same water station."
        );
    }

    if (data.status !== expectedStatus) {
        throw maintenanceTransactionError(
            "failed-precondition",
            `A selected report is not in the required ${expectedStatus} state.`
        );
    }
}


function readTransactionReportIds(notification) {
    const reportIds = notification.data().reportIds;

    if (!Array.isArray(reportIds)) {
        throw maintenanceTransactionError(
            "failed-precondition",
            "Invalid maintenance report association."
        );
    }

    if (!reportIds.every(isTransactionDocumentId)
        || new Set(reportIds).size !== reportIds.length) {

        throw maintenanceTransactionError(
            "failed-precondition",
            "Invalid associated report IDs."
        );
    }

    if (reportIds.length === 0) {
        throw maintenanceTransactionError(
            "failed-precondition",
            "General advisories cannot be completed through coordinated maintenance."
        );
    }

    if (reportIds.length > 3) {
        throw maintenanceTransactionError(
            "failed-precondition",
            "Maintenance report limit exceeded."
        );
    }

    return [...reportIds];
}

async function runMaintenanceStartTransaction(
    db,
    userId,
    {
        stationId = STATION_ID,
        notificationId = NOTIFICATION_ID,
        reportIds = [REPORT_1],
        stationStatus = "Out of Order"
    } = {}
) {
    const selectedReportIds = [...reportIds];

    const stationRef = doc(
        db,
        "stations",
        stationId
    );

    const notificationRef = doc(
        db,
        "notifications",
        notificationId
    );

    const reportRefs = selectedReportIds.map(
        reportId => doc(db, "reports", reportId)
    );

    return runTransaction(db, async transaction => {

        // All reads occur before any writes.

        await verifyTransactionAdministrator(
            transaction,
            db,
            userId
        );

        const station = await transaction.get(
            stationRef
        );

        verifyTransactionStation(station);

        if (Object.hasOwn(
            station.data(),
            "activeMaintenanceNotificationId"
        )) {
            throw maintenanceTransactionError(
                "failed-precondition",
                "This station already has an active maintenance association."
            );
        }

        for (const reportRef of reportRefs) {
            const report = await transaction.get(
                reportRef
            );

            verifyTransactionReport(
                report,
                stationId,
                "Pending"
            );

            if (Object.hasOwn(
                report.data(),
                "maintenanceNotificationId"
            )) {
                throw maintenanceTransactionError(
                    "failed-precondition",
                    "A selected report is already associated with maintenance."
                );
            }
        }

        // All validation reads have completed.

        transaction.set(
            notificationRef,
            notificationData(selectedReportIds, {
                stationId: stationId
            })
        );

        transaction.update(stationRef, {
            status: stationStatus,
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId: notificationId
        });

        for (const reportRef of reportRefs) {
            transaction.update(reportRef, {
                status: "In Progress",
                maintenanceNotificationId: notificationId
            });
        }

        return notificationId;
    });
}

async function runMaintenanceCompletionTransaction(
    db,
    userId,
    {
        notificationId = NOTIFICATION_ID,
        finalStationStatus = "Working"
    } = {}
) {
    const notificationRef = doc(
        db,
        "notifications",
        notificationId
    );

    return runTransaction(db, async transaction => {

        await verifyTransactionAdministrator(
            transaction,
            db,
            userId
        );

        const notification = await transaction.get(
            notificationRef
        );

        if (!notification.exists()) {
            throw maintenanceTransactionError(
                "not-found",
                "Maintenance notification no longer exists."
            );
        }

        if (notification.data().status !== "In Progress") {
            throw maintenanceTransactionError(
                "failed-precondition",
                "This maintenance operation is not in progress."
            );
        }

        const reportIds = readTransactionReportIds(
            notification
        );

        const stationId = notification.data().stationId;

        if (!isTransactionDocumentId(stationId)) {
            throw maintenanceTransactionError(
                "failed-precondition",
                "Invalid maintenance station association."
            );
        }

        const stationRef = doc(
            db,
            "stations",
            stationId
        );

        const station = await transaction.get(
            stationRef
        );

        verifyTransactionStation(station);

        if (
            station.data().activeMaintenanceNotificationId
                !== notificationId
        ) {
            throw maintenanceTransactionError(
                "failed-precondition",
                "The station is not associated with this maintenance operation."
            );
        }

        const reportRefs = [];

        for (const reportId of reportIds) {

            const reportRef = doc(
                db,
                "reports",
                reportId
            );

            const report = await transaction.get(
                reportRef
            );

            verifyTransactionReport(
                report,
                stationId,
                "In Progress"
            );

            if (
                report.data().maintenanceNotificationId
                    !== notificationId
            ) {
                throw maintenanceTransactionError(
                    "failed-precondition",
                    "A report belongs to a different maintenance operation."
                );
            }

            reportRefs.push(reportRef);
        }

        // Preserve historical report associations.

        for (const reportRef of reportRefs) {
            transaction.update(reportRef, {
                status: "Resolved"
            });
        }

        transaction.update(stationRef, {
            status: finalStationStatus,
            lastUpdated: serverTimestamp(),
            activeMaintenanceNotificationId: deleteField()
        });

        transaction.update(notificationRef, {
            status: "Repaired"
        });

        return null;
    });
}

test("MT74 - Firestore transaction can initiate maintenance with one report", async () => {
    await assertMaintenanceNotStarted([REPORT_1]);

    const notificationId = await assertSucceeds(
        runMaintenanceStartTransaction(
            adminDb,
            ADMIN_UID,
            {
                reportIds: [REPORT_1]
            }
        )
    );

    assert.equal(
        notificationId,
        NOTIFICATION_ID
    );

    await assertMaintenanceStarted([REPORT_1]);
});

test("MT75 - Firestore transaction can initiate maintenance with three reports", async () => {
    const reportIds = [
        REPORT_1,
        REPORT_2,
        REPORT_3
    ];

    await assertMaintenanceNotStarted(reportIds);

    const fourthReportBefore = await readStoredDocument(
        "reports",
        REPORT_4
    );

    const notificationId = await assertSucceeds(
        runMaintenanceStartTransaction(
            adminDb,
            ADMIN_UID,
            {
                reportIds: reportIds
            }
        )
    );

    assert.equal(
        notificationId,
        NOTIFICATION_ID
    );

    await assertMaintenanceStarted(reportIds);

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_4),
        fourthReportBefore
    );
});

test("MT76 - Firestore transaction can complete maintenance with one report", async () => {
    await assertSucceeds(
        runMaintenanceStartTransaction(
            adminDb,
            ADMIN_UID,
            {
                reportIds: [REPORT_1]
            }
        )
    );

    await assertMaintenanceStarted([REPORT_1]);

    await assertSucceeds(
        runMaintenanceCompletionTransaction(
            adminDb,
            ADMIN_UID
        )
    );

    await assertMaintenanceCompleted(
        [REPORT_1],
        "Working"
    );
});

test("MT77 - Firestore transaction can complete maintenance with three reports", async () => {
    const reportIds = [
        REPORT_1,
        REPORT_2,
        REPORT_3
    ];

    const fourthReportBefore = await readStoredDocument(
        "reports",
        REPORT_4
    );

    await assertSucceeds(
        runMaintenanceStartTransaction(
            adminDb,
            ADMIN_UID,
            {
                reportIds: reportIds
            }
        )
    );

    await assertMaintenanceStarted(reportIds);

    await assertSucceeds(
        runMaintenanceCompletionTransaction(
            adminDb,
            ADMIN_UID,
            {
                finalStationStatus: "Low Pressure"
            }
        )
    );

    await assertMaintenanceCompleted(
        reportIds,
        "Low Pressure"
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_4),
        fourthReportBefore
    );
});

function assertSingleTransactionSuccess(
    results,
    expectedValidationMessage
) {
    assert.equal(results.length, 2);

    const successfulResults = results.filter(
        result => result.status === "fulfilled"
    );

    const rejectedResults = results.filter(
        result => result.status === "rejected"
    );

    assert.equal(
        successfulResults.length,
        1,
        "Exactly one transaction must succeed."
    );

    assert.equal(
        rejectedResults.length,
        1,
        "Exactly one transaction must be rejected."
    );

    const error = rejectedResults[0].reason;

    assert.ok(
        [
            "failed-precondition",
            "permission-denied"
        ].includes(error.code),
        `Unexpected transaction error: ${error.code} - ${error.message}`
    );

    if (error.code === "failed-precondition") {
        assert.equal(
            error.message,
            expectedValidationMessage
        );
    }

    console.log(
        `Concurrent transaction rejection: ${error.code} - ${error.message}`
    );

    return results.findIndex(
        result => result.status === "fulfilled"
    );
}

test("MT78 - Concurrent Firestore initiation transactions allow only one maintenance operation", async () => {
    const secondAdminDb = await createConcurrentAdminDb();

    await assertMaintenanceNotStarted([
        REPORT_1,
        REPORT_2
    ]);

    const reportOneBefore = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const reportTwoBefore = await readStoredDocument(
        "reports",
        REPORT_2
    );

    const results = await Promise.allSettled([
        runMaintenanceStartTransaction(
            adminDb,
            ADMIN_UID,
            {
                notificationId: NOTIFICATION_ID,
                reportIds: [REPORT_1]
            }
        ),

        runMaintenanceStartTransaction(
            secondAdminDb,
            "maintenance-second-admin",
            {
                notificationId: SECOND_NOTIFICATION_ID,
                reportIds: [REPORT_2]
            }
        )
    ]);

    const winnerIndex = assertSingleTransactionSuccess(
        results,
        "This station already has an active maintenance association."
    );

    const winningNotificationId =
        winnerIndex === 0
            ? NOTIFICATION_ID
            : SECOND_NOTIFICATION_ID;

    const losingNotificationId =
        winnerIndex === 0
            ? SECOND_NOTIFICATION_ID
            : NOTIFICATION_ID;

    const winningReportId =
        winnerIndex === 0
            ? REPORT_1
            : REPORT_2;

    const losingReportId =
        winnerIndex === 0
            ? REPORT_2
            : REPORT_1;

    const losingReportBefore =
        winnerIndex === 0
            ? reportTwoBefore
            : reportOneBefore;

    assert.equal(
        results[winnerIndex].value,
        winningNotificationId
    );

    await assertMaintenanceStarted(
        [winningReportId],
        "Out of Order",
        winningNotificationId
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            losingNotificationId
        ),
        null
    );

    assert.deepEqual(
        await readStoredDocument(
            "reports",
            losingReportId
        ),
        losingReportBefore
    );
});

test("MT79 - Concurrent Firestore completion transactions allow only one completion", async () => {
    const secondAdminDb = await createConcurrentAdminDb();

    await assertSucceeds(
        runMaintenanceStartTransaction(
            adminDb,
            ADMIN_UID
        )
    );

    await assertMaintenanceStarted([REPORT_1]);

    const results = await Promise.allSettled([
        runMaintenanceCompletionTransaction(
            adminDb,
            ADMIN_UID,
            {
                finalStationStatus: "Working"
            }
        ),

        runMaintenanceCompletionTransaction(
            secondAdminDb,
            "maintenance-second-admin",
            {
                finalStationStatus: "Low Pressure"
            }
        )
    ]);

    const winnerIndex = assertSingleTransactionSuccess(
        results,
        "This maintenance operation is not in progress."
    );

    const expectedFinalStationStatus =
        winnerIndex === 0
            ? "Working"
            : "Low Pressure";

    await assertMaintenanceCompleted(
        [REPORT_1],
        expectedFinalStationStatus
    );
});

test("MT80 - Firestore transaction rejects initiation for an already-associated station", async () => {
    await assertSucceeds(
        runMaintenanceStartTransaction(
            adminDb,
            ADMIN_UID,
            {
                reportIds: [REPORT_1]
            }
        )
    );

    await assertMaintenanceStarted([REPORT_1]);

    const stationBefore = await readStoredDocument(
        "stations",
        STATION_ID
    );

    const reportOneBefore = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const reportTwoBefore = await readStoredDocument(
        "reports",
        REPORT_2
    );

    const notificationBefore = await readStoredDocument(
        "notifications",
        NOTIFICATION_ID
    );

    await assert.rejects(
        runMaintenanceStartTransaction(
            adminDb,
            ADMIN_UID,
            {
                notificationId: SECOND_NOTIFICATION_ID,
                reportIds: [REPORT_2]
            }
        ),
        {
            code: "failed-precondition",
            message: "This station already has an active maintenance association."
        }
    );

    assert.equal(
        await readStoredDocument(
            "notifications",
            SECOND_NOTIFICATION_ID
        ),
        null
    );

    assert.deepEqual(
        await readStoredDocument("stations", STATION_ID),
        stationBefore
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_1),
        reportOneBefore
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_2),
        reportTwoBefore
    );

    assert.deepEqual(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        notificationBefore
    );
});

test("MT81 - Firestore transaction rejects completion with an inconsistent report association", async () => {
    await assertSucceeds(
        runMaintenanceStartTransaction(
            adminDb,
            ADMIN_UID
        )
    );

    await assertMaintenanceStarted([REPORT_1]);

    // Deliberately introduce inconsistent test data
    // through privileged emulator access.

    await testEnv.withSecurityRulesDisabled(
        async context => {
            await updateDoc(
                doc(
                    context.firestore(),
                    "reports",
                    REPORT_1
                ),
                {
                    maintenanceNotificationId:
                        SECOND_NOTIFICATION_ID
                }
            );
        }
    );

    const stationBefore = await readStoredDocument(
        "stations",
        STATION_ID
    );

    const reportBefore = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const notificationBefore = await readStoredDocument(
        "notifications",
        NOTIFICATION_ID
    );

    assert.equal(
        reportBefore.maintenanceNotificationId,
        SECOND_NOTIFICATION_ID
    );

    await assert.rejects(
        runMaintenanceCompletionTransaction(
            adminDb,
            ADMIN_UID
        ),
        {
            code: "failed-precondition",
            message: "A report belongs to a different maintenance operation."
        }
    );

    assert.deepEqual(
        await readStoredDocument("stations", STATION_ID),
        stationBefore
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_1),
        reportBefore
    );

    assert.deepEqual(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        notificationBefore
    );
});
test("MT82 - Administrator cannot delete a station with completed maintenance history", async () => {
    await assertSucceeds(
        buildStartBatch(adminDb).commit()
    );

    await assertSucceeds(
        buildCompletionBatch(adminDb).commit()
    );

    await assertMaintenanceCompleted(
        [REPORT_1],
        "Working"
    );

    const stationBefore = await readStoredDocument(
        "stations",
        STATION_ID
    );

    const reportBefore = await readStoredDocument(
        "reports",
        REPORT_1
    );

    const notificationBefore = await readStoredDocument(
        "notifications",
        NOTIFICATION_ID
    );

    await assertFails(
        deleteDoc(
            doc(adminDb, "stations", STATION_ID)
        )
    );

    assert.deepEqual(
        await readStoredDocument("stations", STATION_ID),
        stationBefore
    );

    assert.deepEqual(
        await readStoredDocument("reports", REPORT_1),
        reportBefore
    );

    assert.deepEqual(
        await readStoredDocument(
            "notifications",
            NOTIFICATION_ID
        ),
        notificationBefore
    );
});