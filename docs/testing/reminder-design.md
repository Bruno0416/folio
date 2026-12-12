# Reminder design audit

The approved page contains 17 individual 360 × 800 frames. This audit inspected each node's geometry, actions and copy, rendered all 17 reference frames, and compared them against the Android captures listed below. [Figma reminder page](https://www.figma.com/design/ojUydkIbTWqUutYzhvW6xK/Folio?node-id=6-7)

Five instrumented tests passed on the disposable API 33 x86_64 emulator. They use the production Compose picker, real Material dialogs, synthetic note content, a fixed date, and injected scheduling and permission outcomes. The captured window measures 540 × 1200 pixels. The Android locale is English while Folio's current text resources are Spanish. Sample times differ from Figma. The delay warning, grab handle, color scheme, title hierarchy and tonal fields are visible throughout the flow.

**VERIFIED** means the named state and controls were seen in the corresponding capture. The last column records remaining visual differences and the boundaries of the check. It does not certify pixel equivalence. Each capture is under `build/qa/device/reminder-states/`.

| State and Figma node | Android evidence | Visual result and remaining differences |
|---|---|---|
| 1. Create · 17:6 | VERIFIED · 01-create.png | Date and time tiles, the full-width advance row, warning and primary action appear without a summary. The title uses an uncontained alarm icon and the date includes the year. |
| 2. No advance · 17:57 | VERIFIED · 02-none.png | Changing the date adds one tonal main-time summary. The summary value includes the year and wraps sooner than the reference. |
| 3. Advance by 30 minutes · 17:110 | VERIFIED · 03-advance.png | The tonal summary shows main time followed by advance time. The selected row uses a neutral surface where Figma uses the primary container. |
| 4. Choose interval · 17:166 | VERIFIED · 04-intervals.png | A dedicated bottom sheet offers all nine choices with a selected indicator. It uses separate radio rows. Figma groups the rows and shows a trailing check on the chosen item and a back arrow by the title. |
| 5. Custom interval · 17:212 | VERIFIED · 05-custom.png | The dialog shows invalid empty input, three units and a disabled confirm action. The same dialog accepts a positive amount. The design illustrates valid and invalid examples side by side on the canvas. |
| 6. Date picker · 17:252 | VERIFIED · 06-date.png | An actual Material date picker allows choosing another date or cancelling. Its system-localized calendar uses an English heading and a larger surface than the reference on this device. |
| 7. 24-hour time picker · 17:352 | VERIFIED · 07-time.png | The clock face supports 24-hour selection with confirmation and cancellation. The app title reads “Hora”. Figma adds the explicit 24-hour hint. |
| 8. Main time in past · 17:389 | VERIFIED · 08-past-main.png | Choosing the previous day displays an error above the date/time controls and disables scheduling. The controls retain their neutral fill where Figma highlights them in the error tone. |
| 9. Advance time in past · 17:446 | VERIFIED · 09-past-advance.png | The warning includes the computed time and both change-interval and main-only actions. The test uses an existing reminder. Its edit header and remove action differ from the reference creation example. |
| 10. Previous-day advance · 17:506 | VERIFIED · 10-cross-midnight.png | The temporal summary lists the two dates and annotates the previous day. The test enters from an existing reminder and therefore includes edit actions. |
| 11. Edit · 17:562 | VERIFIED · 11-edit.png | An existing reminder populates date, time and interval. The header and save action distinguish editing. The outlined remove action differs from the error-toned reference action. |
| 12. Early delivered, main pending · 17:622 | VERIFIED · 12-early-delivered.png | The interval includes “enviado”. Independent summaries show the pending main and previously emitted early notification. Long dates wrap on this width. |
| 13. Main overdue · 17:682 | VERIFIED · 13-overdue.png | The overdue header, dated explanation, remove action and disabled reschedule action are visible. Date/time controls retain neutral fills. |
| 14. Remove · 17:741 | VERIFIED · 14-remove.png | The confirmation lists the main time and advance interval. The test checks that cancellation preserves the reminder and that confirmation invokes removal once. The screenshot precedes the host snackbar. The reference also illustrates the subsequent snackbar. |
| 15. Permission denied · 17:767 | VERIFIED · 15-permission.png | The permission-specific banner, app settings action and save-without-notification label are visible. The fixture uses no advance interval. The reference uses 30 minutes. |
| 16. Channel disabled · 17:825 | VERIFIED · 16-channel.png | The named channel, dedicated settings action and save-changes label are visible. The fixture uses no advance interval. Targeting the channel-specific Settings intent was inspected in source. This test did not open Android Settings. |
| 17. Registration error · 17:883 | VERIFIED · 17-error.png | A simulated registration failure displays localized guidance and a retry action. Retrying after recovery succeeds in the instrumented test. Figma uses an icon and a filled warning action. The test uses no advance interval. |

The native date, time, custom and remove dialogs appear above the underlying sheet on Android. The approved dialog frames place them over the note. Banner actions and the selected interval row also differ tonally. Large text, RTL and dark variants of all 17 combinations require separate visual coverage.

## Reproduction

Build `:app:assembleDebug :app:assembleDebugAndroidTest` and install those APKs on a disposable Folio emulator. Run the class and collect the app-private synthetic captures before resetting the test fixture.

```sh
adb -s SERIAL shell am instrument -w -e class dev.folio.notes.reminders.ReminderPickerStatesTest \
    dev.folio.notes.test/androidx.test.runner.AndroidJUnitRunner
mkdir -p build/qa/device/reminder-states
adb -s SERIAL exec-out run-as dev.folio.notes tar -C cache/reminder-states -cf - . \
    | tar -C build/qa/device/reminder-states -xf -
```

The API 33 run log is `build/qa/device/api33-reminder-states.txt`. A separate integration test selects an interval through the picker and verifies persistence in Room. The scheduler unit suite includes registration failure recovery and preservation of a delivered early notification when saving the same schedule. [Picker implementation](../../app/src/main/java/dev/folio/notes/feature/reminders/ui/ReminderPickerSheet.kt) · [State tests](../../app/src/androidTest/java/dev/folio/notes/reminders/ReminderPickerStatesTest.kt) · [Room integration](../../app/src/androidTest/java/dev/folio/notes/app/RealNotificationAndAccessibilityTest.kt)

The README uses a separate unmodified capture from Folio's actual editor on API 33, in dark mode. The synthetic note “Entrega del viernes” is visible behind the sheet. Selecting a 30-minute advance interval shows 03:39 for the advance and 04:09 for the main reminder. [Real editor capture](../screenshots/0.2.0/early-summary.png)
