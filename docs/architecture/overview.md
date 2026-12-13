# Architecture and UI

The application uses one Android module. AppContainer constructs the Room database, preferences store, Markdown engine, notification adapters and repositories. The navigation host passes contracts into screens and ViewModels. Shared models represent library summaries, full notes, reminders, appearance and UTF-16 editor selections.

The library feature owns note persistence and list presentation. The folders feature owns organization writes. The settings feature owns its DataStore adapter. The editor domain owns Markdown operations and undo history. Shared database code projects note summaries for lists without reading every full body. The reminders feature owns domain scheduling rules, Room and Android adapters, and the picker. Manifest receiver entry points retain their original class names for existing installations. Reminder scheduling coordinates persisted delivery state with Android alarms and notification capabilities.

ViewModels publish state through StateFlow. Composables collect state with the lifecycle and retain transient interaction state locally. Keep persisted content updates distinct from organizational writes. The Room database class retains its original package and identity.

FolioTheme resolves brightness separately from color source. Android supplies dynamic colors beginning at API 31. Otherwise the official Folio theme comes from FolioBrandColors, derived from the brand seed Folio Coral #FF817B; there are no manual palettes. AMOLED is an independent switch applied to whichever dark scheme results, dynamic or official. AppIcons resolves Fluent vectors lazily. Expressive shapes, tonal surfaces and connected controls share Material roles. Private motion effects respect system motion settings. Screen-reader actions should describe the operation, decorative icons should be silent, and gesture-only actions need an accessible alternative.

The editor receives the current Markdown and selection for structural commands. A selection ending at a line start excludes that line. Existing tasks retain their checked state during mixed conversions. History groups a toolbar command into one reversible change. See the editor runtime decision for measurements and remaining full-document costs.

For large notes the Markdown engine reuses unchanged ranges of parsed lines and spans. The text field keeps a continuous UTF-16 source and renders styles and interactive controls for the visible line window with a scroll margin. Output transformation, cursor mapping and checkbox placement share a projection so a formatting delimiter cannot shift a tap onto another task. Distant cursor jumps still require Android text layout and scrolling.

## Private storage in 0.3.0

Kotlin and Room remain the production backend for both libraries. The earlier [Rust evaluation](../engineering/rust-core-evaluation.md) remains experimental evidence. The locked feature owns vault access, session revocation, encrypted writes and a private editor adapter. Both editors issue structural commands to the same Kotlin Markdown engine. Room schema 3 separates private ciphertext from public note summaries. The reminder adapter can schedule a generic notification while the vault is closed. Access to note content requires an authenticated session. See the [key hierarchy and threat model](../security/private-notes.md).
