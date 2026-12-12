# RC2 Android Lint review

The clean RC1 run reported 25 warnings and one hint. The audit below accounts for every finding in its archived XML. No lint baseline or global severity override was introduced.

| RC1 finding | Target | Classification | Disposition |
|---|---|---|---|
| OldTargetApi | targetSdk 36 | Compatibility | Keep the target of the validated MVP and RC1. API 37 is in the device test matrix. |
| AndroidGradlePluginVersion | Gradle | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| AndroidGradlePluginVersion | com.android.application | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.compose:compose-bom | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.compose.material3:material3 | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.core:core-ktx | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.lifecycle:lifecycle-runtime-compose | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.lifecycle:lifecycle-runtime-ktx | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.lifecycle:lifecycle-viewmodel-compose | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.lifecycle:lifecycle-viewmodel-ktx | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.navigation:navigation-compose | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.room:room-compiler | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.room:room-ktx | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.room:room-runtime | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.room:room-testing | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| GradleDependency | androidx.datastore:datastore-preferences | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| NewerVersionAvailable | org.jetbrains.kotlin.plugin.compose | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| NewerVersionAvailable | org.jetbrains.kotlinx:kotlinx-coroutines-android | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| NewerVersionAvailable | org.jetbrains.kotlinx:kotlinx-coroutines-test | External dependency | Keep the reviewed pin. Upgrade separately with compatibility tests. |
| Typos | Spanish “momento” | False positive | Declared the actual Spanish resource locale for lint. |
| ObsoleteSdkInt | Launcher mipmaps | Maintainability | Removed redundant v26 qualifier. A fresh AAPT resource generation verified both adaptive icons. |
| AutoboxingStateCreation | Reminder interval state | Maintainability | Use primitive state for the saved long value. |
| UnusedResources | R.string.reminder_permission_blocked_body | Maintainability | Removed after checking application and test references. |
| UnusedResources | R.string.reminder_action_update | Maintainability | Removed after checking application and test references. |
| UnusedResources | R.string.reminder_confirm_preview | Maintainability | Removed after checking application and test references. |
| UnusedResources | R.string.reminder_early_summary | Maintainability | Removed after checking application and test references. |

The first integrated offline run emitted twelve warnings and zero errors. Two newly reported uses of Configuration screen dimensions in the reminder picker were replaced with measured window bounds and safe-drawing insets. The remaining findings in that run concerned target SDK compatibility or dependency-update suggestions. The final release QA report records the count for the frozen source.
