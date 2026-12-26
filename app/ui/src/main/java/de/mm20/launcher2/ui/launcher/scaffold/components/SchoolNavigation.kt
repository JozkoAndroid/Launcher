package de.mm20.launcher2.ui.launcher.scaffold.components

import android.content.Context
import android.content.Intent
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.widgets.school.home.SchoolPage

/** Leads from the home screen and the functions above the apps to the launcher's pages (round 40). */
internal suspend fun LauncherScaffoldState.open(page: SchoolPage, context: Context) {
    val opened = when (page) {
        SchoolPage.Day -> openPage { it is SchoolChatComponent }
        SchoolPage.Widgets -> openPage { it is WidgetsComponent }
        SchoolPage.Apps -> { onSearchBarTap(); true }
    }
    // The user gave the page's swipe another job: say where to set it instead of doing nothing.
    if (!opened) context.startActivity(
        Intent(context, de.mm20.launcher2.ui.settings.SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}
