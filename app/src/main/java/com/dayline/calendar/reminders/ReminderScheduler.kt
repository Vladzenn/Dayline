package com.dayline.calendar.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dayline.calendar.MainActivity
import com.dayline.calendar.data.Schedule
import com.dayline.calendar.data.ScheduleDatabase
import com.dayline.calendar.data.ScheduleException
import com.dayline.calendar.data.occurrenceOn
import com.dayline.calendar.data.occursOn
import java.time.LocalDate


object ReminderScheduler {
    private const val HORIZON_DAYS = 90L
    const val CHANNEL_ID = "dayline_reminders"
    const val EXTRA_SCHEDULE_ID = "schedule_id"
    const val EXTRA_OCCURRENCE_DATE = "occurrence_date"
    const val EXTRA_EXPECTED_TRIGGER = "expected_trigger"

    fun sync(
        context: Context,
        oldSchedules: List<Schedule>,
        newSchedules: List<Schedule>,
        exceptions: List<ScheduleException>
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val today = LocalDate.now()
        val end = today.plusDays(HORIZON_DAYS)
        oldSchedules.forEach { schedule ->
            var date = today
            while (!date.isAfter(end)) {
                if (schedule.occursOn(date)) cancel(context, alarmManager, schedule.id, date)
                date = date.plusDays(1)
            }
        }

        val exceptionMap = exceptions.associateBy { it.scheduleId to it.occurrenceDate }
        newSchedules.forEach { schedule ->
            var date = today
            while (!date.isAfter(end)) {
                if (schedule.occursOn(date)) {
                    val occurrence = schedule.occurrenceOn(date, exceptionMap[schedule.id to date])
                    val triggerAt = occurrence?.reminderAtMillis() ?: 0L
                    if (triggerAt > System.currentTimeMillis()) {
                        scheduleAlarm(context, alarmManager, schedule.id, date, triggerAt)
                    }
                }
                date = date.plusDays(1)
            }
        }
    }

    private fun scheduleAlarm(context: Context, alarmManager: AlarmManager, scheduleId: Long, date: LocalDate, triggerAt: Long) {
        val pendingIntent = reminderPendingIntent(context, scheduleId, date, triggerAt, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
    }

    private fun cancel(context: Context, alarmManager: AlarmManager, scheduleId: Long, date: LocalDate) {
        val pendingIntent = reminderPendingIntent(context, scheduleId, date, 0L, PendingIntent.FLAG_NO_CREATE) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun reminderPendingIntent(
        context: Context,
        scheduleId: Long,
        date: LocalDate,
        triggerAt: Long,
        flag: Int
    ): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = "com.dayline.calendar.REMIND"
            data = android.net.Uri.parse("dayline://reminder/$scheduleId/$date")
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_OCCURRENCE_DATE, date.toString())
            putExtra(EXTRA_EXPECTED_TRIGGER, triggerAt)
        }
        val actualFlags = flag or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(context, 0, intent, actualFlags)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getLongExtra(ReminderScheduler.EXTRA_SCHEDULE_ID, -1L)
        val dateText = intent.getStringExtra(ReminderScheduler.EXTRA_OCCURRENCE_DATE) ?: return
        val expectedTrigger = intent.getLongExtra(ReminderScheduler.EXTRA_EXPECTED_TRIGGER, -1L)
        if (scheduleId <= 0L || expectedTrigger <= 0L) return

        val date = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return
        val database = ScheduleDatabase(context.applicationContext)
        val schedule = database.getAll().firstOrNull { it.id == scheduleId } ?: return
        val exception = database.getAllExceptions().firstOrNull { it.scheduleId == scheduleId && it.occurrenceDate == date }
        val occurrence = schedule.occurrenceOn(date, exception) ?: return
        if (occurrence.reminderAtMillis() != expectedTrigger) return
        if (System.currentTimeMillis() < expectedTrigger) return

        createNotificationChannel(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("selected_date", date.toString())
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            (scheduleId xor date.toEpochDay()).toInt(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val body = occurrence.description.ifBlank { "${occurrence.category} · ${if (occurrence.isAllDay) "All day" else "Scheduled for today"}" }
        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(occurrence.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        try {
            NotificationManagerCompat.from(context).notify((scheduleId xor date.toEpochDay()).toInt(), notification)
        } catch (_: SecurityException) {
        }
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            val channel = android.app.NotificationChannel(
                ReminderScheduler.CHANNEL_ID,
                "Schedule reminders",
                android.app.NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Reminders for your Dayline schedules" }
            manager.createNotificationChannel(channel)
        }
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val database = ScheduleDatabase(context.applicationContext)
        val schedules = database.getAll()
        val exceptions = database.getAllExceptions()
        ReminderScheduler.sync(context.applicationContext, emptyList(), schedules, exceptions)
    }
}
