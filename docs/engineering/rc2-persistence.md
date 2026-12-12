# RC2 content-save readback

RC1 reads the entire note entity before and after every update. Each result contains the body, the complete preview and the normalized search string, although the caller only receives the public Note fields. The observable editor-note query also projects these derived columns. Parsing the content and normalizing its search string run inside the database write transaction on updates and on the caller's coroutine during creation.

A warm in-memory SQLite check exercised those two reads against the exported v2 schema and compared a single public-note projection. Each record held equally long synthetic source, preview and search strings. The host fetched the result into Python, warmed up 20 times and recorded 100 observations. The local table is build/qa/rc2/save-projection.tsv. This isolates storage readback and excludes Android layout, rendering and the actual write. It cannot account for the full delay between a key and visible ink.

An update can return its affected row count and fetch the public note once inside the same transaction. A missing row still follows the existing explicit draft-creation policy. Building derived fields before acquiring the writer on the default dispatcher avoids blocking unrelated Room writes during Markdown parsing. Organization and content retain separate SQL updates. No schema or stored representation changes are required.

| Characters | RC1 median / P95 (ms) | RC2 median / P95 (ms) |
|---:|---:|---:|
| 1,000 | 0.012 / 0.024 | 0.003 / 0.004 |
| 20,000 | 0.066 / 0.112 | 0.012 / 0.013 |
| 100,000 | 0.273 / 0.424 | 0.045 / 0.076 |
| 500,000 | 1.490 / 1.841 | 0.248 / 0.381 |
