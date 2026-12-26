package de.mm20.launcher2.ui.launcher.widgets.school.home

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.widgets.school.Links
import de.mm20.launcher2.ui.settings.SettingsActivity

/** Holding a free spot on the new home: the wallpaper, the settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeMenu(onDismiss: () -> Unit) {
    val context = LocalContext.current
    fun start(i: Intent) { runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }; onDismiss() }
    androidx.compose.runtime.LaunchedEffect(Unit) { de.mm20.launcher2.ui.launcher.widgets.school.pages.PageVeil.home.collect { onDismiss() } }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            MenuRow(R.drawable.wallpaper_24px, stringResource(R.string.wallpaper)) { start(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), null)) }
            MenuRow(R.drawable.school_24px, stringResource(R.string.school_settings)) { Links.openSchoolSettings(context); onDismiss() }
            MenuRow(R.drawable.settings_24px, stringResource(R.string.settings)) { start(Intent(context, SettingsActivity::class.java)) }
        }
    }
}

@Composable
private fun MenuRow(icon: Int, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(18.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** The two switches of round 40 in the school settings. */
@Composable
fun HomeSettings() {
    val context = LocalContext.current
    val isNew by remember { HomeStore.isNew(context) }.collectAsState()
    val tv by remember { TvSnapshot.enabled(context) }.collectAsState()
    Text(stringResource(R.string.home_settings), style = MaterialTheme.typography.titleMedium)
    SwitchRow(stringResource(R.string.home_new), stringResource(R.string.home_new_info), isNew == true) { HomeStore.setNew(context, it) }
    SwitchRow(stringResource(R.string.tv_send), stringResource(R.string.tv_send_info), tv == true) { TvSnapshot.setEnabled(context, it) }
    if (tv == true) {
        val health by remember { TvSnapshot.healthEnabled(context) }.collectAsState()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        // On only with at least one of the permissions; what was not allowed is left out.
        val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.health.connect.client.PermissionController.createRequestPermissionResultContract()) { granted ->
            TvSnapshot.setHealth(context, granted.any { it in TvHealth.Permissions })
        }
        SwitchRow(stringResource(R.string.tv_health), stringResource(R.string.tv_health_info), health == true) { want ->
            if (!want) TvSnapshot.setHealth(context, false)
            else scope.launch {
                if (TvHealth.granted(context).containsAll(TvHealth.Permissions)) TvSnapshot.setHealth(context, true)
                else runCatching { ask.launch(TvHealth.Permissions) }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, info: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Switch) { onChange(!on) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(info, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = on, onCheckedChange = null)
    }
}
