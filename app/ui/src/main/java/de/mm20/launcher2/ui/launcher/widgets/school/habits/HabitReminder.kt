package de.mm20.launcher2.ui.launcher.widgets.school.habits

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import de.mm20.launcher2.ui.R
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The evening nudge (round 37, opt-in in the habits view; since round 46 per habit, one time for all): at the
 * chosen time, if habits of today that asked for it are still open, one quiet notification names them, with a tick button for each (up to three). Nothing when
 * everything is done or nothing is planned. Rescheduled every day and whenever the launcher starts (an
 * alarm does not survive a reboot; the launcher, being home, starts right after one).
 */
object HabitReminder {
    private const val Prefs = "school_habits"
    private const val Channel = "habits"
    private const val NotificationId = 4711
    internal const val ActionTick = "de.mm20.launcher2.habits.TICK"
    internal const val ExtraId = "id"

    /** Times the user can pick, in minutes after midnight. */
    val Times = listOf(19 * 60, 20 * 60, 20 * 60 + 30, 21 * 60, 21 * 60 + 30, 22 * 60)

    /** [ids] = the habits to remind of; null = all of them (the one switch of rounds 37 to 45, until one is changed). */
    data class Settings(val ids: Set<String>? = emptySet(), val minutes: Int = 20 * 60 + 30) {
        val any get() = ids == null || ids.isNotEmpty()
        fun isOn(id: String) = ids == null || id in ids

        /** One habit on or off; [all] = every habit there is, for the first change after the one switch. */
        fun with(id: String, on: Boolean, all: Collection<String>) = copy(ids = (ids ?: all.toSet()).let { if (on) it + id else it - id })

        /** Habits that got the other device's id ([HabitSyncData.adopt]) keep their reminder. */
        fun renamed(ids: Map<String, String>) = copy(ids = this.ids?.map { ids[it] ?: it }?.toSet())
    }

    val settings = MutableStateFlow(Settings())

    fun load(context: Context) {
        val p = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        // "remind" is the one switch of before; on without a list means every habit.
        val ids = p.getStringSet("remind_ids", null)?.toSet() ?: if (p.getBoolean("remind", false)) null else emptySet()
        settings.value = Settings(ids, p.getInt("remind_at", 20 * 60 + 30))
    }

    fun set(context: Context, s: Settings) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit()
            .putBoolean("remind", s.any).putStringSet("remind_ids", s.ids).putInt("remind_at", s.minutes).apply()
        settings.value = s
        schedule(context)
        refreshIfShown(context)
    }

    /** The next alarm, or none when off. Inexact on purpose: a nudge, not an appointment. */
    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = alarm(context)
        am.cancel(pi)
        val minutes = settings.value.minutes
        if (!settings.value.any) return
        val now = LocalDateTime.now()
        var at = now.toLocalDate().atStartOfDay().plusMinutes(minutes.toLong())
        if (!at.isAfter(now)) at = at.plusDays(1)
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi) }
    }

    /** Shows (or updates, or removes) the notification for what is still open today. */
    internal fun notifyOpen(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val today = LocalDate.now()
        val open = HabitRules.forDay(HabitStore.habits.value, today).filter { today !in it.done && settings.value.isOn(it.id) }
        if (open.isEmpty()) { nm.cancel(NotificationId); return }
        nm.createNotificationChannel(NotificationChannel(Channel, context.getString(R.string.habits_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, NotificationId, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val b = NotificationCompat.Builder(context, Channel)
            .setSmallIcon(R.drawable.check_circle_24px)
            .setContentTitle(context.resources.getQuantityString(R.plurals.habits_reminder_title, open.size, open.size))
            .setContentText(open.joinToString(", ") { it.name })
            .setContentIntent(launch)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        for (h in open.take(3)) {
            val tick = PendingIntent.getBroadcast(
                context, h.id.hashCode(),
                Intent(context, HabitReminderReceiver::class.java).setAction(ActionTick).putExtra(ExtraId, h.id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            b.addAction(0, h.name, tick)
        }
        runCatching { nm.notify(NotificationId, b.build()) }
    }

    /** A tick in the launcher updates the evening notification if it is on screen. */
    internal fun refreshIfShown(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (runCatching { nm.activeNotifications.any { it.id == NotificationId } }.getOrDefault(false)) notifyOpen(context)
    }

    private fun alarm(context: Context) = PendingIntent.getBroadcast(
        context, NotificationId, Intent(context, HabitReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

class HabitReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val c = context.applicationContext
        HabitStore.load(c)
        HabitReminder.load(c)
        when (intent?.action) {
            // A tick from the notification: done today; the notification then lists the rest, or goes.
            HabitReminder.ActionTick -> intent.getStringExtra(HabitReminder.ExtraId)?.let { id ->
                val h = HabitStore.habits.value.firstOrNull { it.id == id }
                if (h != null && LocalDate.now() !in h.done) HabitStore.toggle(id)
                HabitReminder.notifyOpen(c)
            }
            else -> {
                HabitReminder.notifyOpen(c)
                HabitReminder.schedule(c)
            }
        }
    }
}
