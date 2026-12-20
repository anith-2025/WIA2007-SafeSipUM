import json
import getpass
import uuid
from pathlib import Path

import requests


PROJECT_ID = "safesip-um"

STUDENT_EMAIL = "student.test@safesip.example"
ADMIN_EMAIL = "admin.test@safesip.example"

ROOT_DIR = Path(__file__).resolve().parent.parent
CONFIG_PATH = ROOT_DIR / "app" / "google-services.json"

DATABASE_URL = (
    f"https://firestore.googleapis.com/v1/"
    f"projects/{PROJECT_ID}/databases/(default)"
)

DOCUMENTS_URL = f"{DATABASE_URL}/documents"

RUN_ID = uuid.uuid4().hex[:12]

TEST_STATION_ID = f"SEC-TEST-{RUN_ID}"
TEST_REPORT_ID = f"SEC-REPORT-{RUN_ID}"
TEST_NOTIFICATION_ID = f"SEC-NOTIFICATION-{RUN_ID}"

RESULTS = []
CLEANUP_ERRORS = []

# --------------------------------------------------
# FIREBASE CONFIGURATION
# --------------------------------------------------

def load_api_key():

    if not CONFIG_PATH.exists():
        raise RuntimeError("google-services.json not found.")

    with CONFIG_PATH.open(encoding="utf-8-sig") as file:
        config = json.load(file)

    actual_project = config["project_info"]["project_id"]

    if actual_project != PROJECT_ID:
        raise RuntimeError(
            f"Incorrect Firebase project: {actual_project}"
        )

    for client in config["client"]:

        package_name = (
            client["client_info"]
            ["android_client_info"]
            ["package_name"]
        )

        if package_name == "com.safesip.um":
            return client["api_key"][0]["current_key"]

    raise RuntimeError("SafeSip UM Android client not found.")


# --------------------------------------------------
# AUTHENTICATION
# --------------------------------------------------

def sign_in(api_key, email, password):

    url = (
        "https://identitytoolkit.googleapis.com/v1/"
        f"accounts:signInWithPassword?key={api_key}"
    )

    response = requests.post(
        url,
        json={
            "email": email,
            "password": password,
            "returnSecureToken": True
        },
        timeout=30
    )

    if response.status_code != 200:

        error = response.json().get("error", {})

        raise RuntimeError(
            f"Login failed for {email}: "
            f"{error.get('message', 'Unknown error')}"
        )

    data = response.json()

    return {
        "uid": data["localId"],
        "token": data["idToken"]
    }


def headers(token=None):

    result = {
        "Content-Type": "application/json"
    }

    if token:
        result["Authorization"] = f"Bearer {token}"

    return result


# --------------------------------------------------
# FIRESTORE DATA CONVERSION
# --------------------------------------------------


def firestore_value(value):
    if isinstance(value, bool):
        return {"booleanValue": value}

    if isinstance(value, int):
        return {"integerValue": str(value)}

    if isinstance(value, float):
        return {"doubleValue": value}

    if isinstance(value, str):
        return {"stringValue": value}

    if isinstance(value, list):
        return {
            "arrayValue": {
                "values": [
                    firestore_value(item)
                    for item in value
                ]
            }
        }

    raise TypeError(
        f"Unsupported Firestore value type: {type(value).__name__}"
    )


def firestore_fields(data):

    return {
        key: firestore_value(value)
        for key, value in data.items()
    }


def document_name(collection, document_id):

    return (
        f"projects/{PROJECT_ID}/databases/(default)"
        f"/documents/{collection}/{document_id}"
    )


# --------------------------------------------------
# FIRESTORE REQUESTS
# --------------------------------------------------

def read_document(collection, document_id, token=None):

    return requests.get(
        f"{DOCUMENTS_URL}/{collection}/{document_id}",
        headers=headers(token),
        timeout=30
    )


def list_documents(collection, token=None):

    return requests.get(
        f"{DOCUMENTS_URL}/{collection}",
        headers=headers(token),
        timeout=30
    )


def create_document(
        collection,
        document_id,
        data,
        token,
        timestamp_field=None
):

    write = {
        "update": {
            "name": document_name(collection, document_id),
            "fields": firestore_fields(data)
        },
        "currentDocument": {
            "exists": False
        }
    }

    if timestamp_field:

        write["updateTransforms"] = [
            {
                "fieldPath": timestamp_field,
                "setToServerValue": "REQUEST_TIME"
            }
        ]

    return requests.post(
        f"{DOCUMENTS_URL}:commit",
        headers=headers(token),
        json={"writes": [write]},
        timeout=30
    )


def update_document(
        collection,
        document_id,
        data,
        token,
        timestamp_field=None
):

    write = {
        "update": {
            "name": document_name(collection, document_id),
            "fields": firestore_fields(data)
        },
        "updateMask": {
            "fieldPaths": list(data.keys())
        },
        "currentDocument": {
            "exists": True
        }
    }

    if timestamp_field:

        write["updateTransforms"] = [
            {
                "fieldPath": timestamp_field,
                "setToServerValue": "REQUEST_TIME"
            }
        ]

    return requests.post(
        f"{DOCUMENTS_URL}:commit",
        headers=headers(token),
        json={"writes": [write]},
        timeout=30
    )


def delete_document(collection, document_id, token):

    return requests.delete(
        f"{DOCUMENTS_URL}/{collection}/{document_id}",
        headers=headers(token),
        timeout=30
    )


# --------------------------------------------------
# TEST RESULT HANDLING
# --------------------------------------------------

def check_result(test_id, description, response, allowed):


    if allowed:
        passed = 200 <= response.status_code < 300
    else:
        try:
            error_status = response.json().get(
                "error", {}
            ).get("status", "")
        except ValueError:
            error_status = ""

        passed = (
            response.status_code == 403
            and error_status == "PERMISSION_DENIED"
        )


    result = "PASS" if passed else "FAIL"

    RESULTS.append({
        "id": test_id,
        "description": description,
        "passed": passed,
        "http_status": response.status_code
    })

    print(
        f"[{result}] {test_id}: {description} "
        f"(HTTP {response.status_code})"
    )

    if not passed:

        try:
            error = response.json().get("error", {})

            print(
                "       Details:",
                error.get("message", "Unexpected response.")
            )

        except ValueError:
            print("       Unexpected non-JSON response.")

    return passed


def verify_profile(account, expected_role):

    response = read_document(
        "users",
        account["uid"],
        account["token"]
    )

    if response.status_code != 200:
        raise RuntimeError("Unable to retrieve test user profile.")

    fields = response.json()["fields"]
    actual_role = fields["role"]["stringValue"]

    if actual_role != expected_role:

        raise RuntimeError(
            f"Incorrect role: expected {expected_role}, "
            f"received {actual_role}"
        )

    print(f"Profile verified: {expected_role}")

    return fields


# --------------------------------------------------
# SECURITY TESTS
# --------------------------------------------------

def run_tests(student, admin):

    student_token = student["token"]
    admin_token = admin["token"]

    student_uid = student["uid"]
    admin_uid = admin["uid"]

    student_fields = verify_profile(
        student,
        "STUDENT_STAFF"
    )

    verify_profile(
        admin,
        "FACILITIES_ADMIN"
    )

    original_campus = (
        student_fields["campusLocation"]["stringValue"]
    )

    station_data = {
        "name": "Temporary Security Test Station",
        "category": "Testing",
        "status": "Working",
        "lat": 3.1209,
        "lng": 101.6538
    }

    report_data = {
        "userId": student_uid,
        "stationId": "ST-01",
        "issueCategory": "Dirty Filter",
        "rating": 2,
        "feedback": f"Automated security test {RUN_ID}",
        "photoUrl": "",
        "status": "Pending"
    }

    temporary_reports = [
        TEST_REPORT_ID,
        f"{TEST_REPORT_ID}-spoofed",
        f"{TEST_REPORT_ID}-missing",
        f"{TEST_REPORT_ID}-rating",
        f"{TEST_REPORT_ID}-photo"
    ]

    try:

        # Prepare a temporary station.
        response = create_document(
            "stations",
            TEST_STATION_ID,
            station_data,
            admin_token,
            "lastUpdated"
        )

        if response.status_code != 200:
            raise RuntimeError(
                "Unable to create temporary test station. "
                f"HTTP {response.status_code}"
            )

        print("\nTemporary test station created.")
        print("\nRUNNING SECURITY TESTS\n")

        # SEC-01
        check_result(
            "SEC-01",
            "Unauthenticated user reads stations",
            list_documents("stations"),
            False
        )

        # SEC-02
        check_result(
            "SEC-02",
            "Student reads stations",
            list_documents("stations", student_token),
            True
        )

        # SEC-03
        check_result(
            "SEC-03",
            "Student changes station status",
            update_document(
                "stations",
                TEST_STATION_ID,
                {"status": "Out of Order"},
                student_token,
                "lastUpdated"
            ),
            False
        )

        # SEC-04
        role_denied = check_result(
            "SEC-04",
            "Student changes own role to administrator",
            update_document(
                "users",
                student_uid,
                {"role": "FACILITIES_ADMIN"},
                student_token
            ),
            False
        )

        if not role_denied:
            raise RuntimeError(
                "Role protection test failed. "
                "Stopping remaining tests."
            )

        # SEC-05
        check_result(
            "SEC-05",
            "Student updates own campus location",
            update_document(
                "users",
                student_uid,
                {"campusLocation": "Security Test Location"},
                student_token
            ),
            True
        )

        # SEC-06
        report_created = check_result(
            "SEC-06",
            "Student submits valid report",
            create_document(
                "reports",
                TEST_REPORT_ID,
                report_data,
                student_token,
                "createdAt"
            ),
            True
        )

        if not report_created:
            raise RuntimeError(
                "Valid report creation failed. "
                "Stopping dependent tests."
            )

        # SEC-07
        spoofed_report = dict(report_data)
        spoofed_report["userId"] = admin_uid

        check_result(
            "SEC-07",
            "Student submits report under another UID",
            create_document(
                "reports",
                f"{TEST_REPORT_ID}-spoofed",
                spoofed_report,
                student_token,
                "createdAt"
            ),
            False
        )

        # SEC-08
        missing_station_report = dict(report_data)
        missing_station_report["stationId"] = (
            f"NONEXISTENT-{RUN_ID}"
        )

        check_result(
            "SEC-08",
            "Student reports nonexistent station",
            create_document(
                "reports",
                f"{TEST_REPORT_ID}-missing",
                missing_station_report,
                student_token,
                "createdAt"
            ),
            False
        )

        # SEC-09
        invalid_rating_report = dict(report_data)
        invalid_rating_report["rating"] = 6

        check_result(
            "SEC-09",
            "Student submits invalid rating",
            create_document(
                "reports",
                f"{TEST_REPORT_ID}-rating",
                invalid_rating_report,
                student_token,
                "createdAt"
            ),
            False
        )

        # SEC-10
        invalid_photo_report = dict(report_data)
        invalid_photo_report["photoUrl"] = (
            "content://media/photo/123"
        )

        check_result(
            "SEC-10",
            "Student submits invalid photo URL",
            create_document(
                "reports",
                f"{TEST_REPORT_ID}-photo",
                invalid_photo_report,
                student_token,
                "createdAt"
            ),
            False
        )

        # Prepare a report owned by another account.
        admin_report_id = f"{TEST_REPORT_ID}-admin"
        temporary_reports.append(admin_report_id)

        admin_report = dict(report_data)
        admin_report["userId"] = admin_uid

        response = create_document(
            "reports",
            admin_report_id,
            admin_report,
            admin_token,
            "createdAt"
        )

        if response.status_code != 200:
            raise RuntimeError(
                "Unable to create second test report."
            )

        # SEC-11
        check_result(
            "SEC-11",
            "Student reads another user's report",
            read_document(
                "reports",
                admin_report_id,
                student_token
            ),
            False
        )

        # SEC-12
        check_result(
            "SEC-12",
            "Administrator reads all reports",
            list_documents("reports", admin_token),
            True
        )

        # SEC-13
        check_result(
            "SEC-13",
            "Administrator updates report status",
            update_document(
                "reports",
                TEST_REPORT_ID,
                {"status": "In Progress"},
                admin_token
            ),
            True
        )

        # SEC-14
        check_result(
            "SEC-14",
            "Administrator writes invalid station status",
            update_document(
                "stations",
                TEST_STATION_ID,
                {"status": "Invalid Status"},
                admin_token,
                "lastUpdated"
            ),
            False
        )

        # SEC-15
        check_result(
            "SEC-15",
            "Administrator updates valid station status",
            update_document(
                "stations",
                TEST_STATION_ID,
                {"status": "Low Pressure"},
                admin_token,
                "lastUpdated"
            ),
            True
        )

        # SEC-16
        notification_data = {
            "stationId": TEST_STATION_ID,
            "title": "Security Test",
            "message": "Temporary test notification",
            "status": "In Progress",
            "reportIds": [],
        }

        check_result(
            "SEC-16",
            "Student creates maintenance notification",
            create_document(
                "notifications",
                TEST_NOTIFICATION_ID,
                notification_data,
                student_token,
                "createdAt"
            ),
            False
        )


    finally:

        print("\nCLEANING UP TEMPORARY TEST DATA\n")

        def cleanup_request(label, operation):

            try:
                response = operation()

                if 200 <= response.status_code < 300:
                    print(f"[OK] {label}")
                else:
                    CLEANUP_ERRORS.append(label)
                    print(
                        f"[WARNING] {label}: "
                        f"HTTP {response.status_code}"
                    )

            except requests.RequestException:
                CLEANUP_ERRORS.append(label)
                print(f"[WARNING] {label}: request failed")

        def cleanup_document(collection, document_id):

            label = f"Remove {collection}/{document_id}"

            try:
                response = read_document(
                    collection,
                    document_id,
                    admin_token
                )

                if response.status_code == 404:
                    print(f"[OK] Already absent: {document_id}")
                    return

                if response.status_code != 200:
                    CLEANUP_ERRORS.append(label)
                    print(
                        f"[WARNING] Unable to check {document_id}: "
                        f"HTTP {response.status_code}"
                    )
                    return

                response = delete_document(
                    collection,
                    document_id,
                    admin_token
                )

                if response.status_code not in (200, 204, 404):
                    CLEANUP_ERRORS.append(label)
                    print(
                        f"[WARNING] Unable to remove {document_id}: "
                        f"HTTP {response.status_code}"
                    )
                    return

                verification = read_document(
                    collection,
                    document_id,
                    admin_token
                )

                if verification.status_code == 404:
                    print(f"[OK] Removed and verified: {document_id}")
                else:
                    CLEANUP_ERRORS.append(label)
                    print(
                        f"[WARNING] Unable to verify removal "
                        f"of {document_id}"
                    )

            except requests.RequestException:
                CLEANUP_ERRORS.append(label)
                print(f"[WARNING] {label}: request failed")

        cleanup_request(
            "Restore student campus location",
            lambda: update_document(
                "users",
                student_uid,
                {"campusLocation": original_campus},
                student_token
            )
        )

        # Verify that the original campus location was restored.
        try:
            response = read_document(
                "users",
                student_uid,
                student_token
            )

            restored_campus = None

            if response.status_code == 200:
                restored_campus = response.json().get(
                    "fields", {}
                ).get(
                    "campusLocation", {}
                ).get("stringValue")

            if (
                response.status_code == 200
                and restored_campus == original_campus
            ):
                print("[OK] Original campus location verified")
            else:
                CLEANUP_ERRORS.append(
                    "Verify original campus location"
                )
                print(
                    "[WARNING] Campus location restoration "
                    "could not be verified"
                )

        except (requests.RequestException, ValueError):
            CLEANUP_ERRORS.append(
                "Verify original campus location"
            )
            print(
                "[WARNING] Campus location verification failed"
            )

        for report_id in temporary_reports:
            cleanup_document("reports", report_id)

        cleanup_document(
            "notifications",
            TEST_NOTIFICATION_ID
        )

        cleanup_document(
            "stations",
            TEST_STATION_ID
        )

        if CLEANUP_ERRORS:
            print("\nManual cleanup may be required.")
        else:
            print("\nCleanup completed and verified.")



# --------------------------------------------------
# FINAL SUMMARY
# --------------------------------------------------


def print_summary(run_error=False):

    passed = sum(
        result["passed"]
        for result in RESULTS
    )

    failed = len(RESULTS) - passed
    not_run = 16 - len(RESULTS)

    success = (
        passed == 16
        and failed == 0
        and not_run == 0
        and not CLEANUP_ERRORS
        and not run_error
    )

    print("\n" + "=" * 55)
    print("SAFESIP UM - SECURITY TEST SUMMARY")
    print("=" * 55)

    print("Planned tests:", 16)
    print("Executed tests:", len(RESULTS))
    print("Passed:", passed)
    print("Failed:", failed)
    print("Not executed:", not_run)
    print("Cleanup failures:", len(CLEANUP_ERRORS))
    print("Execution error:", "Yes" if run_error else "No")

    if success:
        print("\nALL 16 SECURITY TESTS PASSED.")
    else:
        print("\nSECURITY TESTING REQUIRES REVIEW.")

    print("=" * 55)

    return success



def main():

    print("=" * 55)
    print("SAFESIP UM - FIRESTORE SECURITY TESTING")
    print("=" * 55)

    print("Firebase project:", PROJECT_ID)
    print("Test run ID:", RUN_ID)

    run_error = False

    try:

        api_key = load_api_key()

        student_password = getpass.getpass(
            "\nEnter student test account password: "
        )

        admin_password = getpass.getpass(
            "Enter administrator test account password: "
        )

        student = sign_in(
            api_key,
            STUDENT_EMAIL,
            student_password
        )

        print("\nStudent authentication successful.")

        admin = sign_in(
            api_key,
            ADMIN_EMAIL,
            admin_password
        )

        print("Administrator authentication successful.")

        del student_password
        del admin_password

        run_tests(student, admin)

    except RuntimeError as error:

        run_error = True
        print("\nTEST EXECUTION STOPPED:", error)

    except requests.RequestException:

        run_error = True
        print("\nTEST EXECUTION STOPPED: Network error.")

    except Exception as error:

        run_error = True
        print(
            "\nTEST EXECUTION STOPPED: Unexpected error:",
            type(error).__name__
        )

    finally:

        success = print_summary(run_error)

    return 0 if success else 1


if __name__ == "__main__":
    raise SystemExit(main())