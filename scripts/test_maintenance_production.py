import getpass
import os
import uuid
from pathlib import Path

import requests
import firebase_admin
from firebase_admin import credentials, firestore

from test_firestore_security import (
    PROJECT_ID,
    STUDENT_EMAIL,
    ADMIN_EMAIL,
    load_api_key,
    sign_in,
    verify_profile,
    create_document,
    read_document,
    delete_document,
    document_name,
    firestore_fields,
    headers,
    DOCUMENTS_URL,
    check_result,
    RESULTS
)


RUN_ID = uuid.uuid4().hex[:12]
PREFIX = f"SEC-MAINT-{RUN_ID}"

KEY_PATH = (
    Path.home()
    / ".safesip-credentials"
    / "firebase-admin-key.json"
)

TOTAL_TESTS = 6
CLEANUP_ERRORS = []
TEMPORARY_DOCUMENTS = []


def initialize_privileged_cleanup():

    if PROJECT_ID != "safesip-um":
        raise RuntimeError("Incorrect production project.")

    if os.environ.get("FIRESTORE_EMULATOR_HOST"):
        raise RuntimeError(
            "Firestore emulator environment variable is active."
        )

    if not KEY_PATH.is_file():
        raise RuntimeError("Service account key unavailable.")

    credential = credentials.Certificate(str(KEY_PATH))

    if credential.project_id != PROJECT_ID:
        raise RuntimeError("Service account project mismatch.")

    app = firebase_admin.initialize_app(
        credential,
        {"projectId": PROJECT_ID},
        name="maintenance-production-test"
    )

    db = firestore.client(app=app)

    # Read-only connectivity and credential check.
    db.collection("stations").document("ST-01").get()

    print("Privileged cleanup connection verified.")

    return db


def reserve_documents(db, documents):

    for collection, document_id in documents:

        if not document_id.startswith(PREFIX + "-"):
            raise RuntimeError("Unsafe temporary document ID.")

        reference = db.collection(collection).document(document_id)

        if reference.get().exists:
            raise RuntimeError(
                f"Temporary document already exists: {document_id}"
            )

    TEMPORARY_DOCUMENTS.extend(documents)


def require_success(response, description):

    if not 200 <= response.status_code < 300:
        raise RuntimeError(
            f"{description}: HTTP {response.status_code}. "
            f"{response.text}"
        )


def build_write(
    collection,
    document_id,
    data,
    creating=False,
    timestamp_field=None,
    remove_fields=None
):

    write = {
        "update": {
            "name": document_name(collection, document_id),
            "fields": firestore_fields(data)
        },
        "currentDocument": {
            "exists": not creating
        }
    }

    if not creating:
        write["updateMask"] = {
            "fieldPaths": (
                list(data.keys()) + (remove_fields or [])
            )
        }

    if timestamp_field:
        write["updateTransforms"] = [
            {
                "fieldPath": timestamp_field,
                "setToServerValue": "REQUEST_TIME"
            }
        ]

    return write


def commit(writes, token):

    return requests.post(
        f"{DOCUMENTS_URL}:commit",
        headers=headers(token),
        json={"writes": writes},
        timeout=30
    )


def start_maintenance(
    station_id,
    notification_id,
    report_ids,
    token
):

    writes = [
        build_write(
            "notifications",
            notification_id,
            {
                "stationId": station_id,
                "title": "Temporary Maintenance Security Test",
                "message": f"Automated production test {RUN_ID}",
                "status": "In Progress",
                "reportIds": report_ids
            },
            creating=True,
            timestamp_field="createdAt"
        ),
        build_write(
            "stations",
            station_id,
            {
                "status": "Out of Order",
                "activeMaintenanceNotificationId": notification_id
            },
            timestamp_field="lastUpdated"
        )
    ]

    for report_id in report_ids:
        writes.append(
            build_write(
                "reports",
                report_id,
                {
                    "status": "In Progress",
                    "maintenanceNotificationId": notification_id
                }
            )
        )

    return commit(writes, token)


def complete_maintenance(
    station_id,
    notification_id,
    report_ids,
    token
):

    writes = []

    for report_id in report_ids:
        writes.append(
            build_write(
                "reports",
                report_id,
                {"status": "Resolved"}
            )
        )

    writes.extend([
        build_write(
            "stations",
            station_id,
            {"status": "Working"},
            timestamp_field="lastUpdated",
            remove_fields=["activeMaintenanceNotificationId"]
        ),
        build_write(
            "notifications",
            notification_id,
            {"status": "Repaired"}
        )
    ])

    return commit(writes, token)


def read_fields(collection, document_id, token):

    response = read_document(
        collection,
        document_id,
        token
    )

    require_success(response, "Document verification failed")

    return response.json()["fields"]


def require_field(fields, name, expected):

    actual = fields.get(name)

    if actual != firestore_fields({name: expected})[name]:
        raise RuntimeError(
            f"Unexpected stored field: {name}. "
            f"Expected {expected}, received {actual}"
        )


def verify_maintenance(
    station_id,
    notification_id,
    report_ids,
    token,
    completed=False
):

    station = read_fields(
        "stations",
        station_id,
        token
    )

    notification = read_fields(
        "notifications",
        notification_id,
        token
    )

    require_field(
        station,
        "status",
        "Working" if completed else "Out of Order"
    )

    if completed:
        if "activeMaintenanceNotificationId" in station:
            raise RuntimeError(
                "Station association was not removed."
            )
    else:
        require_field(
            station,
            "activeMaintenanceNotificationId",
            notification_id
        )

    require_field(
        notification,
        "status",
        "Repaired" if completed else "In Progress"
    )

    require_field(notification, "stationId", station_id)
    require_field(notification, "reportIds", report_ids)

    for report_id in report_ids:

        report = read_fields(
            "reports",
            report_id,
            token
        )

        require_field(report, "stationId", station_id)

        require_field(
            report,
            "status",
            "Resolved" if completed else "In Progress"
        )

        require_field(
            report,
            "maintenanceNotificationId",
            notification_id
        )

    print("  Stored maintenance state independently verified.")


def prepare_fixture(db, student, admin, count):

    station_id = f"{PREFIX}-STATION-{count}"
    notification_id = f"{PREFIX}-NOTIFICATION-{count}"

    report_ids = [
        f"{PREFIX}-REPORT-{count}-{number}"
        for number in range(1, count + 1)
    ]

    documents = [
        ("stations", station_id),
        ("notifications", notification_id)
    ]

    documents.extend(
        ("reports", report_id)
        for report_id in report_ids
    )

    reserve_documents(db, documents)

    station_data = {
        "name": f"Temporary Maintenance Test {count}",
        "category": "Testing",
        "status": "Working",
        "lat": 3.1209,
        "lng": 101.6538
    }

    response = create_document(
        "stations",
        station_id,
        station_data,
        admin["token"],
        "lastUpdated"
    )

    require_success(response, "Station creation failed")

    for report_id in report_ids:

        report_data = {
            "userId": student["uid"],
            "stationId": station_id,
            "issueCategory": "Dirty Filter",
            "rating": 2,
            "feedback": f"Temporary maintenance test {RUN_ID}",
            "photoUrl": "",
            "status": "Pending"
        }

        response = create_document(
            "reports",
            report_id,
            report_data,
            student["token"],
            "createdAt"
        )

        require_success(response, "Report creation failed")

    print(f"Prepared fixture with {count} report(s).")

    return station_id, notification_id, report_ids


def require_test(test_id, description, response, allowed):

    if not check_result(
        test_id,
        description,
        response,
        allowed
    ):
        raise RuntimeError(
            f"{test_id} failed. Stopping dependent tests."
        )


def run_tests(db, student, admin):

    verify_profile(student, "STUDENT_STAFF")
    verify_profile(admin, "FACILITIES_ADMIN")

    student_token = student["token"]
    admin_token = admin["token"]

    station, notification, reports = prepare_fixture(
        db, student, admin, 1
    )

    require_test(
        "PM01",
        "Student cannot initiate coordinated maintenance",
        start_maintenance(
            station, notification, reports, student_token
        ),
        False
    )

    if db.collection("notifications").document(notification).get().exists:
        raise RuntimeError("Denied operation created a notification.")

    require_field(
        read_fields("stations", station, admin_token),
        "status",
        "Working"
    )

    require_field(
        read_fields("reports", reports[0], admin_token),
        "status",
        "Pending"
    )

    require_test(
        "PM02",
        "Administrator initiates maintenance with one report",
        start_maintenance(
            station, notification, reports, admin_token
        ),
        True
    )

    verify_maintenance(
        station, notification, reports, admin_token
    )

    require_test(
        "PM03",
        "Administrator completes maintenance with one report",
        complete_maintenance(
            station, notification, reports, admin_token
        ),
        True
    )

    verify_maintenance(
        station, notification, reports, admin_token,
        completed=True
    )

    station, notification, reports = prepare_fixture(
        db, student, admin, 3
    )

    require_test(
        "PM04",
        "Administrator initiates maintenance with three reports",
        start_maintenance(
            station, notification, reports, admin_token
        ),
        True
    )

    verify_maintenance(
        station, notification, reports, admin_token
    )

    require_test(
        "PM05",
        "Administrator completes maintenance with three reports",
        complete_maintenance(
            station, notification, reports, admin_token
        ),
        True
    )

    verify_maintenance(
        station, notification, reports, admin_token,
        completed=True
    )

    require_test(
        "PM06",
        "Administrator cannot permanently delete historical station",
        delete_document(
            "stations", station, admin_token
        ),
        False
    )

    verify_maintenance(
        station, notification, reports, admin_token,
        completed=True
    )


def cleanup(db):

    print("\nCLEANING UP TEMPORARY PRODUCTION DOCUMENTS")

    order = {
        "reports": 0,
        "notifications": 1,
        "stations": 2
    }

    documents = sorted(
        TEMPORARY_DOCUMENTS,
        key=lambda item: order[item[0]]
    )

    for collection, document_id in documents:

        try:

            if not document_id.startswith(PREFIX + "-"):
                raise RuntimeError("Unsafe cleanup document ID.")

            reference = db.collection(collection).document(document_id)

            if reference.get().exists:
                reference.delete()

            if reference.get().exists:
                raise RuntimeError("Document still exists.")

            print(f"[OK] Absent: {collection}/{document_id}")

        except Exception as error:

            CLEANUP_ERRORS.append(
                f"{collection}/{document_id}"
            )

            print(
                f"[WARNING] Cleanup failed: "
                f"{collection}/{document_id}: {error}"
            )


def main():

    print("=" * 60)
    print("SAFESIP UM - PRODUCTION MAINTENANCE VERIFICATION")
    print("=" * 60)
    print(f"Project: {PROJECT_ID}")
    print(f"Run ID: {RUN_ID}")

    db = None
    run_error = False

    try:

        confirmation = input(
            "\nType safesip-um to authorize temporary "
            "production test records: "
        )

        if confirmation != PROJECT_ID:
            raise RuntimeError("Production test cancelled.")

        db = initialize_privileged_cleanup()

        api_key = load_api_key()

        student = sign_in(
            api_key,
            STUDENT_EMAIL,
            getpass.getpass("Student test account password: ")
        )

        admin = sign_in(
            api_key,
            ADMIN_EMAIL,
            getpass.getpass("Administrator test account password: ")
        )

        run_tests(db, student, admin)

    except Exception as error:

        run_error = True
        print(f"\nTEST EXECUTION STOPPED: {error}")

    finally:

        if db is not None and TEMPORARY_DOCUMENTS:
            cleanup(db)

    passed = sum(result["passed"] for result in RESULTS)
    failed = len(RESULTS) - passed
    not_run = TOTAL_TESTS - len(RESULTS)

    success = (
        passed == TOTAL_TESTS
        and failed == 0
        and not_run == 0
        and not CLEANUP_ERRORS
        and not run_error
    )

    print("\n" + "=" * 60)
    print("PRODUCTION MAINTENANCE VERIFICATION SUMMARY")
    print("=" * 60)

    print(f"Planned tests: {TOTAL_TESTS}")
    print(f"Executed tests: {len(RESULTS)}")
    print(f"Passed: {passed}")
    print(f"Failed: {failed}")
    print(f"Not executed: {not_run}")
    print(f"Cleanup failures: {len(CLEANUP_ERRORS)}")
    print(f"Execution error: {'Yes' if run_error else 'No'}")

    if success:
        print("\nALL PRODUCTION MAINTENANCE TESTS PASSED.")
    else:
        print("\nPRODUCTION VERIFICATION REQUIRES REVIEW.")

    return 0 if success else 1


if __name__ == "__main__":
    raise SystemExit(main())