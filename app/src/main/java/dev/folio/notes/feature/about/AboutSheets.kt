package dev.folio.notes.feature.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.folio.notes.R
import dev.folio.notes.core.model.NotificationAvailability
import dev.folio.notes.design.AppHaptic
import dev.folio.notes.design.AppIcons
import dev.folio.notes.design.GroupPosition
import dev.folio.notes.design.InstantMaterialMotionWhenReduced
import dev.folio.notes.design.LocalFolioHaptics
import dev.folio.notes.design.ReducedMaterialMotionInside
import dev.folio.notes.design.SettingsGeometry
import dev.folio.notes.design.SettingsGroup
import dev.folio.notes.design.SettingsIcon
import dev.folio.notes.design.SettingsListItem
import dev.folio.notes.feature.reminders.ui.openNotificationSettings

/** Bottom sheet for one [AboutSheet]. Reduced motion opens and closes it at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutInfoSheet(sheet: AboutSheet, onDismiss: () -> Unit, onLink: (String) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    InstantMaterialMotionWhenReduced {
        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
            ReducedMaterialMotionInside {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (sheet) {
                        AboutSheet.Storage -> AboutSheetContent(
                            R.string.about_storage,
                            R.string.about_storage_local,
                            R.string.about_storage_backup,
                            R.string.about_storage_deletion,
                            R.string.about_storage_export,
                        )
                        AboutSheet.PrivateSecurity -> AboutSheetContent(
                            R.string.about_private_security,
                            R.string.about_private_encryption,
                            R.string.about_private_biometrics,
                            R.string.about_private_recovery,
                            R.string.about_private_limits,
                        )
                        AboutSheet.Permissions -> PermissionsContent()
                        AboutSheet.Credits -> CreditsContent(onLink)
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun AboutSheetContent(title: Int, vararg paragraphs: Int) {
    SheetTitle(title)
    paragraphs.forEach { paragraph ->
        Text(stringResource(paragraph), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PermissionsContent() {
    val context = LocalContext.current
    val haptics = LocalFolioHaptics.current
    var notificationsOn by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    // Returning from system settings refreshes the status.
    LifecycleResumeEffect(context) {
        notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    SheetTitle(R.string.about_permissions)
    Text(stringResource(R.string.about_permissions_intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SettingsGroup {
        PermissionRow(AppIcons.NotificationsActive, R.string.about_perm_notifications, R.string.about_perm_notifications_body, GroupPosition.First) {
            Text(
                stringResource(if (notificationsOn) R.string.about_perm_allowed else R.string.about_perm_not_allowed),
                style = MaterialTheme.typography.labelLarge,
                color = if (notificationsOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
            FilledTonalButton(
                onClick = {
                    haptics.perform(AppHaptic.Navigation)
                    val availability = if (notificationsOn) NotificationAvailability.AVAILABLE else NotificationAvailability.NOTIFICATIONS_DISABLED
                    openNotificationSettings(context, availability)
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.about_perm_open_settings)) }
        }
        PermissionRow(AppIcons.Schedule, R.string.about_perm_alarms, R.string.about_perm_alarms_body, GroupPosition.Middle)
        PermissionRow(AppIcons.RestartAlt, R.string.about_perm_boot, R.string.about_perm_boot_body, GroupPosition.Middle)
        PermissionRow(AppIcons.Biometrics, R.string.about_perm_biometrics, R.string.about_perm_biometrics_body, GroupPosition.Last)
    }
    Text(stringResource(R.string.about_perm_no_internet), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Informational row with the Settings geometry; not pressable. */
@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: Int,
    body: Int,
    position: GroupPosition,
    extra: (@Composable () -> Unit)? = null,
) {
    Surface(Modifier.fillMaxWidth(), shape = SettingsGeometry.shape(position), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().padding(SettingsGeometry.ContentPadding),
            horizontalArrangement = Arrangement.spacedBy(SettingsGeometry.IconToText),
            verticalAlignment = Alignment.Top,
        ) {
            SettingsIcon(icon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                extra?.invoke()
            }
        }
    }
}

private data class Credit(val name: Int, val role: Int, val icon: ImageVector, val url: String?)

@Composable
private fun CreditsContent(onLink: (String) -> Unit) {
    val credits = listOf(
        Credit(R.string.about_credit_developer_name, R.string.about_credit_developer_role, AppIcons.Person, AboutLinks.DEVELOPER_PROFILE),
        Credit(R.string.about_credit_fluent_name, R.string.about_credit_fluent_role, AppIcons.Palette, null),
        Credit(R.string.about_credit_material_name, R.string.about_credit_material_role, AppIcons.Code, null),
        Credit(R.string.about_credit_libraries_name, R.string.about_credit_libraries_role, AppIcons.Library, null),
    )
    SheetTitle(R.string.about_credits)
    SettingsGroup {
        credits.forEachIndexed { index, credit ->
            val position = SettingsGeometry.position(index, credits.size)
            if (credit.url != null) {
                SettingsListItem(
                    title = stringResource(credit.name),
                    supporting = stringResource(credit.role),
                    icon = credit.icon,
                    position = position,
                    onClick = { onLink(credit.url) },
                    trailing = {
                        Icon(
                            AppIcons.OpenExternal,
                            contentDescription = stringResource(R.string.about_opens_browser),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
            } else {
                PermissionRow(credit.icon, credit.name, credit.role, position)
            }
        }
    }
    Text(stringResource(R.string.about_credit_fonts), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
