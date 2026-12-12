# Local storage and reminders

Room owns folio_notes.db. The application ID and database name are stable across the MVP upgrade. Notes retain IDs, raw Markdown, organization flags, folder relationships and timestamps. DataStore persists appearance independently. Library queries project previews and task totals. Full bodies are read on demand when opening a note. Content saves update text, derived fields and content timestamps independently from organization and reminders.

## Migration

Schema exports live in app/schemas. Migration 1 → 2 adds nullable advance notice minutes and delivery state to reminders. Existing primary alarms retain their revision, timestamp and PendingIntent URI. Two null advance fields represent the MVP alarm. The migration adds a folder search column and computes it from each original name using the normalizer for new writes. Folder uniqueness keys and display names retain their original values.

Library queries use the archive/trash filters followed by descending pin and edit time and ascending ID. The index can be rebuilt from source columns using the SQL in the schema export. Each scoped search includes normalized title/body and current folder name. The LIKE pattern escapes percent, underscore and backslash. A leading wildcard preserves internal substring matches.

MvpMigrationTest creates a populated v1 database from the original export and opens it through the production builder. Keep v1.json as the immutable migration reference.

## Delivery

A nonexistent local time needs a new selection. During a repeated hour the user can choose either offset. The chosen UTC instant remains stable when traveling. An advance interval counts elapsed minutes across day and DST boundaries.

The note ID, schedule revision and alarm kind identify each immutable PendingIntent. Replacing a reminder cancels both old alarm kinds. A newly created reminder uses a random positive revision to distinguish callbacks from a deleted reminder. Inexact RTC_WAKEUP alarms can arrive late during idle mode. A late advance alarm is suppressed once the primary time arrives.

The service checks the live note, revision and delivery state before posting. Each signal has its own delivery state. The primary notification replaces the advance alert in the note's notification slot. The public lock-screen version omits note content. Boot reconciliation rebuilds future alarms and marks elapsed alarms missed. Ordinary process startup preserves in-flight signals. App, channel and runtime permissions determine availability. Permission changes reconcile eligible future reminders.

## SQLite measurements

Run python scripts/benchmarks/storage.py. These are host-side, warm, in-memory SQLite 3.54.1 results on x86-64 Linux, Ryzen 7 7700X. Each run took four warmups and 30 timed fetches. Synthetic notes contained roughly 900 characters, with 5% matching an internal substring. Folders and reminders were empty. Each timed fetch materialized every matching summary in Python. Mobile startup, Room mapping, disk IO, allocations and frame latency require separate device measurements.

| Notes | Operation | v1 median / P95 ms | v2 median / P95 ms |
|---:|---|---:|---:|
| 100 | Search | 0.07 / 0.13 | 0.08 / 0.15 |
| 100 | Library | 0.11 / 0.19 | 0.11 / 0.16 |
| 1,000 | Search | 0.73 / 0.82 | 0.77 / 0.96 |
| 1,000 | Library | 1.20 / 1.46 | 1.08 / 1.75 |
| 10,000 | Search | 9.06 / 11.58 | 11.33 / 13.29 |
| 10,000 | Library | 16.70 / 19.84 | 15.27 / 21.33 |

EXPLAIN QUERY PLAN changed from index_notes_isArchived plus a temporary B-tree to index_notes_active_order with two equality filters. Folder and reminder joins use primary keys. The expanded projection reads additional reminder fields and checks a folder name per candidate. The explicit sort disappeared. P95 increased on the large fixture. Token-prefix FTS would change search semantics. These distributions do not justify a second storage engine.

## Version 3

The v2→v3 migration adds vault configuration and encrypted-note tables without replacing public note identifiers. Kotlin and Room remain the sole production owners of editing and persistence. A compatible review update uses dev.folio.notes.review and the existing local review signer. Test both the exported v2 fixture and an actual retained installation. See the [private-note format and threat model](../security/private-notes.md).

On Android 13 and later the library requests notification permission after its first eligible resumed composition. Folio records an attempt before launching the native prompt. Install and update times distinguish an existing installation. A denial leaves the library accessible; reopening the reminder picker checks Android permission and channel state again. The picker targets channel or app notification settings and keeps the selected date, time and lead interval while away.
