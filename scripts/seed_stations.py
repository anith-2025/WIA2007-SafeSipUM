
import json
import os
from pathlib import Path

import firebase_admin
from firebase_admin import firestore


PROJECT_ID = "safesip-um"

# Initial water station data from the original MapFragment.kt
STATIONS = [
    ("ST-01", "FSKTM Block A", "Faculty", "Working", 3.1282, 101.6506),
    ("ST-02", "Main Library", "Library", "Working", 3.1205, 101.6532),
    ("ST-03", "KK12 Residential College", "Residential College", "Low Pressure", 3.1235, 101.6480),
    ("ST-04", "Faculty of Engineering", "Faculty", "Working", 3.1260, 101.6520),
    ("ST-05", "Faculty of Science", "Faculty", "Working", 3.1220, 101.6550),
    ("ST-06", "Dewan Tunku Canselor (DTC)", "Event Hall", "Out of Order", 3.1190, 101.6510),
    ("ST-07", "Perdana Siswa Complex", "Student Center", "Working", 3.1215, 101.6490),
    ("ST-08", "Akademi Pengajian Islam", "Faculty", "Low Pressure", 3.1245, 101.6560),
    ("ST-09", "KK8 Residential College", "Residential College", "Working", 3.1160, 101.6470),
    ("ST-10", "Sports Complex", "Sports", "Working", 3.1175, 101.6580),
    ("ST-11", "Faculty of Medicine", "Faculty", "Out of Order", 3.1150, 101.6540),
    ("ST-12", "Faculty of Dentistry", "Faculty", "Working", 3.1155, 101.6525),
    ("ST-13", "Faculty of Law", "Faculty", "Working", 3.1250, 101.6500),
    ("ST-14", "Economics & Administration", "Faculty", "Low Pressure", 3.1270, 101.6515),
    ("ST-15", "Computer Centre", "IT Hub", "Working", 3.1275, 101.6495),
    ("ST-16", "Pusat Asasi UM", "Foundation", "Working", 3.1300, 101.6460),
    ("ST-17", "KK10 Residential College", "Residential College", "Working", 3.1140, 101.6490),
    ("ST-18", "Rimba Ilmu Botanical Garden", "Nature", "Low Pressure", 3.1210, 101.6590),
]


def initialize_firebase():
    credential_path = os.environ.get(
        "GOOGLE_APPLICATION_CREDENTIALS"
    )

    if not credential_path:
        raise RuntimeError(
            "GOOGLE_APPLICATION_CREDENTIALS is not configured."
        )

    if not Path(credential_path).is_file():
        raise RuntimeError("Firebase credentials file not found.")

    with open(credential_path, "r", encoding="utf-8") as file:
        credential = json.load(file)

    if credential.get("project_id") != PROJECT_ID:
        raise RuntimeError(
            "Credentials belong to the wrong Firebase project."
        )

    firebase_admin.initialize_app(
        options={"projectId": PROJECT_ID}
    )

    return firestore.client()


def seed_stations(db):
    collection = db.collection("stations")
    batch = db.batch()

    created = 0
    skipped = 0

    print("Preparing water station records...\n")

    for station_id, name, category, status, lat, lng in STATIONS:

        document = collection.document(station_id)

        # Preserve existing station records.
        if document.get().exists:
            print(f"SKIPPED: {station_id} - {name}")
            skipped += 1
            continue

        station_data = {
            "name": name,
            "category": category,
            "status": status,
            "lat": lat,
            "lng": lng,
            "lastUpdated": firestore.SERVER_TIMESTAMP,
        }

        # Create only if the document does not already exist.
        batch.create(document, station_data)

        print(f"PREPARED: {station_id} - {name}")
        created += 1

    if created > 0:
        batch.commit()
        print("\nBatch write successful.")
    else:
        print("\nNo new station records required.")

    print("\n--- SEEDING SUMMARY ---")
    print(f"Project ID: {PROJECT_ID}")
    print(f"Stations created: {created}")
    print(f"Stations skipped: {skipped}")


def verify_stations(db):
    documents = list(db.collection("stations").stream())

    status_counts = {
        "Working": 0,
        "Low Pressure": 0,
        "Out of Order": 0,
    }

    actual_ids = set()

    print("\n--- DATABASE VERIFICATION ---")

    for document in sorted(documents, key=lambda doc: doc.id):
        data = document.to_dict()
        actual_ids.add(document.id)

        status = data.get("status", "Unknown")

        status_counts[status] = status_counts.get(status, 0) + 1

        print(
            f"{document.id} | "
            f"{data.get('name', 'Unknown')} | "
            f"{status}"
        )

    expected_ids = {station[0] for station in STATIONS}
    missing_ids = expected_ids - actual_ids

    print("\n--- DATABASE SUMMARY ---")
    print(f"Total stations: {len(documents)}")

    for status, count in status_counts.items():
        print(f"{status}: {count}")

    if missing_ids:
        raise RuntimeError(
            f"Missing station IDs: {sorted(missing_ids)}"
        )

    print("\nAll 18 required station IDs are present.")


def main():
    print("SafeSip UM - Firestore Station Seeder")
    print(f"Target project: {PROJECT_ID}\n")

    db = initialize_firebase()

    seed_stations(db)
    verify_stations(db)

    print("\nDatabase seeding completed successfully.")


if __name__ == "__main__":
    main()
