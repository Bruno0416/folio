"""Measure library projection and substring search on synthetic host SQLite data.

Run from any directory with Python 3. The database is held in memory. Results
include fetching every matching summary into Python but exclude Room and UI.
"""
import json
import math
from pathlib import Path
import sqlite3
import statistics
import time

ROOT = Path(__file__).resolve().parents[2]
SCHEMAS = ROOT / "app/schemas/dev.folio.notes.data.db.FolioDatabase"
SOURCE = next((ROOT / "app/src/main").rglob("Daos.kt")).read_text()


def active_notes_query(version):
    projection = SOURCE.split('private const val NOTE_SUMMARY_SELECT = """')[1].split('"""')[0]
    predicate = SOURCE.split('NOTE_SUMMARY_SELECT + """')[1].split('"""')[0]
    if version == 1:
        projection = projection.replace(
            ",\n        r.earlyMinutes AS reminderEarlyMinutes,\n"
            "        r.earlyDeliveryState AS reminderEarlyDeliveryState", ""
        )
        predicate = predicate.replace(
            "\n               OR f.searchName LIKE '%' || :escapedQuery || '%' ESCAPE '\\'", ""
        )
    return projection + predicate


def create_fixture(db, version, count):
    schema = json.loads((SCHEMAS / f"{version}.json").read_text())["database"]
    for entity in schema["entities"]:
        for item in [entity, *entity["indices"]]:
            db.execute(item["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
    for index in range(count):
        body = "meeting agenda " * 60 + ("garden" if index % 20 == 0 else "travel")
        db.execute(
            "INSERT INTO notes VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            (str(index), f"note {index}", body, body[:80], f"note {index} {body}",
             None, index, index, index % 17 == 0, 0, 0, 0, None, 0, 0, 0),
        )
    db.commit()


def measure(db, query, term):
    args = dict(hasQuery=int(bool(term)), escapedQuery=term)
    plan = [r[3] for r in db.execute("EXPLAIN QUERY PLAN " + query, args)]
    timings = []
    for iteration in range(34):
        start = time.perf_counter_ns()
        results = db.execute(query, args).fetchall()
        elapsed_ms = (time.perf_counter_ns() - start) / 1e6
        if iteration >= 4:
            timings.append(elapsed_ms)
    timings.sort()
    return len(results), statistics.median(timings), timings[math.ceil(.95 * len(timings)) - 1], plan


if __name__ == "__main__":
    print("SQLite", sqlite3.sqlite_version)
    print("notes schema term matches median_ms p95_ms plan")
    for size in (100, 1000, 10000):
        for version in (1, 2):
            with sqlite3.connect(":memory:") as connection:
                create_fixture(connection, version, size)
                for term in ("garden", ""):
                    count, median, p95, plan = measure(connection, active_notes_query(version), term)
                    print(size, version, term or "all", count, round(median, 2), round(p95, 2), plan)
            connection.close()
