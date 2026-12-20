
import getpass
import uuid
import requests

from test_firestore_security import (
    PROJECT_ID,
    STUDENT_EMAIL,
    ADMIN_EMAIL,
    load_api_key,
    sign_in,
    verify_profile,
    create_document,
    read_document,
    list_documents,
    update_document,
    delete_document,
    document_name,
    firestore_fields,
    headers,
    DOCUMENTS_URL
)


RUN_ID = uuid.uuid4().hex[:12]
PREFIX = f"SEC-NOTIFICATION-{RUN_ID}"

TOTAL_TESTS = 32
RESULTS = []
TEMPORARY_IDS = set()
CLEANUP_ERRORS = []


def get_error_status(response):
    try:
        return response.json().get(
            "error", {}
        ).get("status", "")
    except ValueError:
        return ""


def check_result(test_id, description, response, allowed):

    error_status = get_error_status(response)

    if allowed:
        passed = 200 <= response.status_code < 300
    else:
        passed = (
            response.status_code == 403
            and error_status == "PERMISSION_DENIED"
        )

    RESULTS.append({
        "id": test_id,
        "description": description,
        "passed": passed
    })

    result = "PASS" if passed else "FAIL"

    print(
        f"[{result}] {test_id}: {description} "
        f"(HTTP {response.status_code})"
    )

    if not passed:
        print(
            "  Expected:",
            "Allowed" if allowed else "Permission denied"
        )

        print(
            "  Firebase error status:",
            error_status or "None"
        )

        try:
            print(
                "  Details:",
                response.json().get(
                    "error", {}
                ).get("message", "Unexpected response")
            )
        except ValueError:
            print("  Response was not valid JSON.")

    return passed


def create_test_notification(
    suffix,
    data,
    token,
    server_timestamp=True
):

    notification_id = f"{PREFIX}-{suffix}"
    TEMPORARY_IDS.add(notification_id)

    response = create_document(
        "notifications",
        notification_id,
        data,
        token,
        timestamp_field=(
            "createdAt" if server_timestamp else None
        )
    )

    return notification_id, response


def write_incorrect_timestamp(
    notification_id,
    data,
    token,
    creating=False
):

    fields = firestore_fields(data)

    fields["createdAt"] = {
        "timestampValue": "2020-01-01T00:00:00Z"
    }

    write = {
        "update": {
            "name": document_name(
                "notifications",
                notification_id
            ),
            "fields": fields
        },
        "currentDocument": {
            "exists": not creating
        }
    }

    if not creating:
        write["updateMask"] = {
            "fieldPaths": ["createdAt"]
        }

    return requests.post(
        f"{DOCUMENTS_URL}:commit",
        headers=headers(token),
        json={"writes": [write]},
        timeout=30
    )


def verify_empty_report_ids(notification_id, token):

    response = read_document(
        "notifications",
        notification_id,
        token
    )

    if response.status_code != 200:
        raise RuntimeError(
            "Unable to verify notification report associations."
        )

    fields = response.json().get("fields", {})
    report_ids_field = fields.get("reportIds")

    if (
        not isinstance(report_ids_field, dict)
        or "arrayValue" not in report_ids_field
    ):
        raise RuntimeError(
            "Notification reportIds field is missing "
            "or is not an array."
        )

    array_value = report_ids_field["arrayValue"]

    if not isinstance(array_value, dict):
        raise RuntimeError(
            "Invalid stored reportIds array."
        )

    values = array_value.get("values", [])

    if values != []:
        raise RuntimeError(
            "Notification unexpectedly contains "
            "associated reports."
        )

    print("  Verified stored reportIds: []")


def run_tests(student, admin):

    verify_profile(student, "STUDENT_STAFF")
    verify_profile(admin, "FACILITIES_ADMIN")

    student_token = student["token"]
    admin_token = admin["token"]

    # Verify that the original reference stations exist.
    for station_id in ["ST-01", "ST-02"]:

        response = read_document(
            "stations",
            station_id,
            admin_token
        )

        if response.status_code != 200:
            raise RuntimeError(
                f"Required station {station_id} is unavailable."
            )

    valid_data = {
        "stationId": "ST-01",
        "title": "Automated Security Test",
        "message": f"Temporary notification {RUN_ID}",
        "status": "In Progress",
        "reportIds": []
    }

    print("\nRUNNING NOTIFICATION SECURITY TESTS\n")

    # NS-01: Guest cannot read notifications.
    check_result(
        "NS-01",
        "Unauthenticated user reads notifications",
        list_documents("notifications", None),
        False
    )

    # NS-02: Student can read notifications.
    check_result(
        "NS-02",
        "Student reads notifications",
        list_documents("notifications", student_token),
        True
    )

    # NS-03: Administrator can read notifications.
    check_result(
        "NS-03",
        "Administrator reads notifications",
        list_documents("notifications", admin_token),
        True
    )

    # NS-04: Student cannot create notifications.
    _, response = create_test_notification(
        "student-create",
        valid_data,
        student_token
    )

    check_result(
        "NS-04",
        "Student creates valid notification",
        response,
        False
    )

    # NS-05: Administrator can create general advisories.
    main_id, response = create_test_notification(
        "valid",
        valid_data,
        admin_token
    )

    created = check_result(
        "NS-05",
        "Administrator creates valid notification",
        response,
        True
    )

    if not created:
        raise RuntimeError(
            "Valid notification creation failed. "
            "Dependent tests cannot continue safely."
        )

    verify_empty_report_ids(main_id, admin_token)

    # NS-06 to NS-13: Invalid field values.
    invalid_cases = [
        (
            "NS-06",
            "Administrator uses nonexistent station",
            "missing-station",
            "stationId",
            f"NONEXISTENT-{RUN_ID}"
        ),
        (
            "NS-07",
            "Administrator uses invalid status",
            "invalid-status",
            "status",
            "Pending"
        ),
        (
            "NS-08",
            "Administrator submits empty title",
            "empty-title",
            "title",
            ""
        ),
        (
            "NS-09",
            "Administrator submits whitespace-only title",
            "blank-title",
            "title",
            "   "
        ),
        (
            "NS-10",
            "Administrator submits excessively long title",
            "long-title",
            "title",
            "a" * 151
        ),
        (
            "NS-11",
            "Administrator submits empty message",
            "empty-message",
            "message",
            ""
        ),
        (
            "NS-12",
            "Administrator submits whitespace-only message",
            "blank-message",
            "message",
            "   "
        ),
        (
            "NS-13",
            "Administrator submits excessively long message",
            "long-message",
            "message",
            "a" * 2001
        )
    ]

    for test_id, description, suffix, field, value in invalid_cases:

        invalid_data = valid_data.copy()
        invalid_data[field] = value

        _, response = create_test_notification(
            suffix,
            invalid_data,
            admin_token
        )

        check_result(
            test_id,
            description,
            response,
            False
        )

    # NS-14: Missing required field.
    missing_field_data = valid_data.copy()
    del missing_field_data["message"]

    _, response = create_test_notification(
        "missing-field",
        missing_field_data,
        admin_token
    )

    check_result(
        "NS-14",
        "Administrator omits required field",
        response,
        False
    )

    # NS-15: Unexpected extra field.
    extra_field_data = valid_data.copy()
    extra_field_data["unauthorizedField"] = "Invalid"

    _, response = create_test_notification(
        "extra-field",
        extra_field_data,
        admin_token
    )

    check_result(
        "NS-15",
        "Administrator includes unauthorized extra field",
        response,
        False
    )

    # NS-16: Incorrect creation timestamp.
    incorrect_time_id = f"{PREFIX}-incorrect-time"
    TEMPORARY_IDS.add(incorrect_time_id)

    check_result(
        "NS-16",
        "Administrator submits incorrect timestamp",
        write_incorrect_timestamp(
            incorrect_time_id,
            valid_data,
            admin_token,
            creating=True
        ),
        False
    )

    # NS-17: Student cannot update notification status.
    check_result(
        "NS-17",
        "Student updates notification status",
        update_document(
            "notifications",
            main_id,
            {"status": "Repaired"},
            student_token
        ),
        False
    )

    # NS-18: Administrator can update valid status.
    check_result(
        "NS-18",
        "Administrator updates valid status",
        update_document(
            "notifications",
            main_id,
            {"status": "Repaired"},
            admin_token
        ),
        True
    )

    # Independently verify the updated document.
    response = read_document(
        "notifications",
        main_id,
        admin_token
    )

    if response.status_code != 200:
        raise RuntimeError(
            "Unable to verify updated notification."
        )

    actual_status = response.json().get(
        "fields", {}
    ).get(
        "status", {}
    ).get("stringValue")

    if actual_status != "Repaired":
        raise RuntimeError(
            "Notification status was not updated correctly."
        )

    print("  Verified stored status: Repaired")

    verify_empty_report_ids(main_id, admin_token)

    # NS-19: Invalid status update.
    check_result(
        "NS-19",
        "Administrator updates invalid status",
        update_document(
            "notifications",
            main_id,
            {"status": "Invalid Status"},
            admin_token
        ),
        False
    )

    # NS-20: Original title cannot be changed.
    check_result(
        "NS-20",
        "Administrator changes notification title",
        update_document(
            "notifications",
            main_id,
            {"title": "Modified Title"},
            admin_token
        ),
        False
    )

    # NS-21: Linked station cannot be changed.
    check_result(
        "NS-21",
        "Administrator changes linked station",
        update_document(
            "notifications",
            main_id,
            {"stationId": "ST-02"},
            admin_token
        ),
        False
    )

    # NS-22: Original timestamp cannot be changed.
    check_result(
        "NS-22",
        "Administrator changes creation timestamp",
        write_incorrect_timestamp(
            main_id,
            {},
            admin_token
        ),
        False
    )

    # --------------------------------------------------
    # ENHANCED NOTIFICATION SCHEMA TESTS
    # --------------------------------------------------

    print("\nRUNNING REPORT ASSOCIATION SECURITY TESTS\n")

    # NS-25: reportIds is a required field.
    missing_report_ids = valid_data.copy()
    del missing_report_ids["reportIds"]

    _, response = create_test_notification(
        "missing-report-ids",
        missing_report_ids,
        admin_token
    )

    check_result(
        "NS-25",
        "Administrator omits reportIds",
        response,
        False
    )

    # NS-26 to NS-31: Invalid or prohibited associations.
    #
    # During the intermediate schema stage, all non-empty
    # report arrays are prohibited. Therefore, rejection
    # of NS-27 to NS-30 does not independently establish
    # which individual array constraint caused the denial.

    association_cases = [
        (
            "NS-26",
            "Administrator supplies string instead of array",
            "string-report-ids",
            "REPORT-A"
        ),
        (
            "NS-27",
            "Administrator supplies numeric report ID",
            "numeric-report-id",
            [123]
        ),
        (
            "NS-28",
            "Administrator supplies duplicate report IDs",
            "duplicate-report-ids",
            ["REPORT-A", "REPORT-A"]
        ),
        (
            "NS-29",
            "Administrator supplies more than ten report IDs",
            "excessive-report-ids",
            [
                f"REPORT-{number}"
                for number in range(1, 12)
            ]
        ),
        (
            "NS-30",
            "Administrator supplies invalid report document path",
            "invalid-report-path",
            ["reports/REPORT-A"]
        ),
        (
            "NS-31",
            "Administrator attempts premature linked notification",
            "premature-linked",
            [f"REPORT-{RUN_ID}"]
        )
    ]

    for test_id, description, suffix, report_ids in association_cases:

        invalid_data = valid_data.copy()
        invalid_data["reportIds"] = report_ids

        _, response = create_test_notification(
            suffix,
            invalid_data,
            admin_token
        )

        check_result(
            test_id,
            description,
            response,
            False
        )

    # NS-32: Existing associations cannot be changed.
    association_update_denied = check_result(
        "NS-32",
        "Administrator modifies notification report associations",
        update_document(
            "notifications",
            main_id,
            {"reportIds": [f"REPORT-{RUN_ID}"]},
            admin_token
        ),
        False
    )

    if not association_update_denied:
        raise RuntimeError(
            "Report association modification was not denied. "
            "Dependent deletion tests cannot continue safely."
        )

    verify_empty_report_ids(main_id, admin_token)

    # --------------------------------------------------
    # ORIGINAL NOTIFICATION DELETION TESTS
    # --------------------------------------------------

    print("\nRUNNING NOTIFICATION DELETION TESTS\n")

    # NS-23: Student cannot delete notifications.
    student_delete_denied = check_result(
        "NS-23",
        "Student deletes notification",
        delete_document(
            "notifications",
            main_id,
            student_token
        ),
        False
    )

    if not student_delete_denied:
        raise RuntimeError(
            "Student deletion was not correctly denied. "
            "Administrator deletion test cannot be trusted."
        )

    # NS-24: Administrator can delete general advisories.
    check_result(
        "NS-24",
        "Administrator deletes notification",
        delete_document(
            "notifications",
            main_id,
            admin_token
        ),
        True
    )

    # Independently verify deletion.
    response = read_document(
        "notifications",
        main_id,
        admin_token
    )

    if response.status_code != 404:
        raise RuntimeError(
            "Deleted notification still exists "
            "or could not be verified."
        )

    print("  Verified notification deletion.")


def cleanup(admin):

    print("\nCLEANING UP TEMPORARY NOTIFICATIONS\n")

    for notification_id in sorted(TEMPORARY_IDS):

        try:
            # Check whether the document exists before deletion.
            verification = read_document(
                "notifications",
                notification_id,
                admin["token"]
            )

            if verification.status_code == 404:
                print(f"[OK] Absent: {notification_id}")
                continue

            if verification.status_code != 200:
                CLEANUP_ERRORS.append(notification_id)

                print(
                    f"[WARNING] Unable to check "
                    f"{notification_id}"
                )

                continue

            response = delete_document(
                "notifications",
                notification_id,
                admin["token"]
            )

            if response.status_code not in (200, 204, 404):

                CLEANUP_ERRORS.append(notification_id)

                print(
                    f"[WARNING] Unable to remove "
                    f"{notification_id}"
                )

                continue

            verification = read_document(
                "notifications",
                notification_id,
                admin["token"]
            )

            if verification.status_code == 404:
                print(f"[OK] Removed {notification_id}")
            else:
                CLEANUP_ERRORS.append(notification_id)

                print(
                    f"[WARNING] Unable to verify removal "
                    f"of {notification_id}"
                )

        except requests.RequestException:

            CLEANUP_ERRORS.append(notification_id)

            print(
                f"[WARNING] Network error while removing "
                f"{notification_id}"
            )

    if CLEANUP_ERRORS:
        print("\nManual cleanup may be required.")
    else:
        print("\nCleanup completed and verified.")


def print_summary(run_error):

    passed = sum(
        1 for result in RESULTS
        if result["passed"]
    )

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
    print("SAFESIP UM - NOTIFICATION SECURITY TEST SUMMARY")
    print("=" * 60)

    print(f"Planned tests: {TOTAL_TESTS}")
    print(f"Executed tests: {len(RESULTS)}")
    print(f"Passed: {passed}")
    print(f"Failed: {failed}")
    print(f"Not executed: {not_run}")
    print(f"Cleanup failures: {len(CLEANUP_ERRORS)}")
    print(f"Execution error: {'Yes' if run_error else 'No'}")

    if success:
        print(
            f"\nALL {TOTAL_TESTS} "
            "NOTIFICATION SECURITY TESTS PASSED."
        )
    else:
        print("\nNOTIFICATION SECURITY TESTING REQUIRES REVIEW.")

    print("=" * 60)

    return success


def main():

    print("=" * 60)
    print("SAFESIP UM - NOTIFICATION SECURITY TESTING")
    print("=" * 60)

    print(f"Firebase project: {PROJECT_ID}")
    print(f"Test run ID: {RUN_ID}\n")

    admin = None
    run_error = False

    try:

        api_key = load_api_key()

        student_password = getpass.getpass(
            "Enter student test account password: "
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
        print(f"\nTesting stopped: {error}")

    except requests.RequestException:

        run_error = True
        print("\nTesting stopped due to a network error.")

    except Exception as error:

        run_error = True
        print(
            "\nTesting stopped due to unexpected error: "
            f"{type(error).__name__}"
        )

    finally:

        if admin is not None and TEMPORARY_IDS:
            cleanup(admin)

        success = print_summary(run_error)

    return 0 if success else 1


if __name__ == "__main__":
    raise SystemExit(main())
