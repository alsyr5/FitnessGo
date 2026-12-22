import json
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
APP = ROOT.parent.parent / "app"

DATASET = ROOT / "data" / "exercises.json"
SCHEMA_DIR = APP / "schemas" / "com.example.fitnessgo.data.LibraryDatabase"
OUT = APP / "src" / "main" / "assets" / "databases" / "fitnessgo.db"
IMAGE_ROOT = APP / "src" / "main" / "assets" / "exercise_images"


def latest_schema_file() -> Path:
    files = [p for p in SCHEMA_DIR.glob("*.json") if p.stem.isdigit()]
    if not files:
        sys.exit(f"No Room schema JSON in {SCHEMA_DIR} - build the app once first.")
    return max(files, key=lambda p: int(p.stem))


def main() -> None:
    schema_file = latest_schema_file()
    schema = json.loads(schema_file.read_text(encoding="utf-8"))["database"]
    version = schema["version"]
    dataset = json.loads(DATASET.read_text(encoding="utf-8"))

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.unlink(missing_ok=True)

    conn = sqlite3.connect(OUT)
    try:
        conn.execute("PRAGMA foreign_keys = ON")

        with conn:  # one transaction, committed on success
            # Tables and indices come straight from Room's exported SQL
            for entity in schema["entities"]:
                table = entity["tableName"]
                conn.execute(entity["createSql"].replace("${TABLE_NAME}", table))
                for index in entity.get("indices", []):
                    conn.execute(index["createSql"].replace("${TABLE_NAME}", table))
            # Room's identity-hash table
            for query in schema["setupQueries"]:
                conn.execute(query)

            conn.executemany(
                "INSERT INTO exercises "
                "(id, name, level, category, force, mechanic, equipment) "
                "VALUES (?,?,?,?,?,?,?)",
                [
                    (
                        d["id"],
                        d["name"],
                        d.get("level") or "unknown",
                        d.get("category") or "unknown",
                        d.get("force"),
                        d.get("mechanic"),
                        d.get("equipment"),
                    )
                    for d in dataset
                ],
            )
            conn.executemany(
                "INSERT INTO exercise_muscles (exerciseId, muscle, isPrimary) VALUES (?,?,?)",
                [(d["id"], m, 1) for d in dataset for m in d.get("primaryMuscles", [])]
                + [(d["id"], m, 0) for d in dataset for m in d.get("secondaryMuscles", [])],
                )
            conn.executemany(
                "INSERT INTO exercise_instructions (exerciseId, stepIndex, text) VALUES (?,?,?)",
                [
                    (d["id"], i, text)
                    for d in dataset
                    for i, text in enumerate(d.get("instructions", []))
                ],
            )
            conn.executemany(
                "INSERT INTO exercise_images (exerciseId, position, path) VALUES (?,?,?)",
                [
                    (d["id"], i, path)
                    for d in dataset
                    for i, path in enumerate(d.get("images", []))
                ],
            )

        # Room checks this number when it opens a prebuilt database
        conn.execute(f"PRAGMA user_version = {version}")

        if conn.execute("PRAGMA foreign_key_check").fetchall():
            sys.exit("Foreign key violations found in generated database")
        count = conn.execute("SELECT COUNT(*) FROM exercises").fetchone()[0]
        if count != len(dataset):
            sys.exit(f"Row count {count} does not match dataset size {len(dataset)}")

        conn.execute("VACUUM")
    finally:
        conn.close()

    missing = sum(
        1
        for d in dataset
        for path in d.get("images", [])
        if not (IMAGE_ROOT / path).exists()
    )
    print(f"Schema version {version} from {schema_file.name}")
    print(f"Wrote {len(dataset)} exercises to {OUT} ({OUT.stat().st_size // 1024} KB)")
    print(f"Image paths missing on disk: {missing} (expected while using a sample subset)")


if __name__ == "__main__":
    main()