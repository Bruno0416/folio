# Localization

Folio ships 20 languages:

| Language | Locale |
| --- | --- |
| Spanish (default) | `values/` |
| English | `values-en/` |
| Portuguese (Brazil) | `pt-BR` |
| French | `fr` |
| German | `de` |
| Italian | `it` |
| Russian | `ru` |
| Japanese | `ja` |
| Korean | `ko` |
| Chinese (Simplified) | `zh-Hans` |
| Chinese (Traditional) | `zh-Hant` |
| Arabic | `ar` |
| Hindi | `hi` |
| Indonesian | `id` |
| Turkish | `tr` |
| Vietnamese | `vi` |
| Polish | `pl` |
| Dutch | `nl` |
| Thai | `th` |
| Bengali | `bn` |

Resource directories use Android qualifiers: `values-pt-rBR`, `values-b+zh+Hans` and `values-b+zh+Hant`. Indonesian uses the legacy `values-in` directory, because Android does not resolve `values-id`. `res/xml/locales_config.xml` lists the same set and is referenced by the manifest's `android:localeConfig`.

## Choosing a language

Settings › Language offers **System** followed by each language under its native name. `AppLocales` applies the choice:

- **API 33 and later:** `LocaleManager.applicationLocales`, which also appears in Android's per-app language settings.
- **API 26–32:** a private preference that `MainActivity` and `FolioApplication` read in `attachBaseContext`, followed by an activity recreate.

## Adding or changing strings

1. Add the English string to `values-en/` and the Spanish one to `values/`, in the file for the feature.
2. Add the key to every other locale. Missing keys fail validation. Android would otherwise silently fall back to Spanish.
3. Keep placeholders positional (`%1$s`, `%2$d`). Translators may reorder them.
4. Write plurals with every CLDR category the language needs. For example, Spanish, Portuguese, French and Italian need `many`, Polish and Russian need `few` and `many`, and Arabic needs all six.
5. Escape apostrophes as `\'`.
6. Run `python3 scripts/check-translations.py`.

The validator checks the following and fails on any error:

- XML parsing;
- missing, extra and empty keys;
- placeholder sets;
- plural categories;
- unescaped apostrophes;
- hard-coded `Text("…")` literals in Kotlin.

## Right-to-left

Layouts use `start` and `end` throughout. Directional icons, such as back arrows and the chevrons in rows, are auto-mirrored. The Markdown editor follows the layout direction. In an Arabic UI, checklist boxes sit at the start (right) edge and text aligns to the start, including Latin notes.

## Terminology

Translators kept these concepts distinct in every language:

- pinning a note, versus the security PIN;
- locking a note, versus archiving it;
- a reminder, versus its early notification;
- haptic feedback;
- reduce motion.

Items flagged for native review are listed in the release localization report.
