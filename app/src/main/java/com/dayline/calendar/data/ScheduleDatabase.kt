package com.dayline.calendar.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate


class ScheduleDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE schedules (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                description TEXT NOT NULL,
                start_date TEXT NOT NULL,
                start_minute INTEGER NOT NULL,
                end_minute INTEGER NOT NULL,
                recurrence TEXT NOT NULL,
                weekday_mask INTEGER NOT NULL DEFAULT 0,
                repeat_until TEXT,
                category TEXT NOT NULL DEFAULT 'Personal',
                is_all_day INTEGER NOT NULL DEFAULT 0,
                reminder_minutes INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        createExceptionsTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE schedules ADD COLUMN category TEXT NOT NULL DEFAULT 'Personal'")
            db.execSQL("ALTER TABLE schedules ADD COLUMN is_all_day INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE schedules ADD COLUMN reminder_minutes INTEGER NOT NULL DEFAULT 0")
            createExceptionsTable(db)
        }
    }

    private fun createExceptionsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS schedule_exceptions (
                schedule_id INTEGER NOT NULL,
                occurrence_date TEXT NOT NULL,
                is_cancelled INTEGER NOT NULL DEFAULT 0,
                title TEXT,
                description TEXT,
                start_minute INTEGER,
                end_minute INTEGER,
                is_all_day INTEGER,
                category TEXT,
                reminder_minutes INTEGER,
                PRIMARY KEY(schedule_id, occurrence_date)
            )
            """.trimIndent()
        )
    }

    fun getAll(): List<Schedule> {
        val schedules = mutableListOf<Schedule>()
        readableDatabase.query(TABLE, null, null, null, null, null, "start_date ASC, start_minute ASC, id ASC").use { cursor ->
            val id = cursor.getColumnIndexOrThrow("id")
            val title = cursor.getColumnIndexOrThrow("title")
            val description = cursor.getColumnIndexOrThrow("description")
            val date = cursor.getColumnIndexOrThrow("start_date")
            val start = cursor.getColumnIndexOrThrow("start_minute")
            val end = cursor.getColumnIndexOrThrow("end_minute")
            val recurrence = cursor.getColumnIndexOrThrow("recurrence")
            val mask = cursor.getColumnIndexOrThrow("weekday_mask")
            val until = cursor.getColumnIndexOrThrow("repeat_until")
            val category = cursor.getColumnIndexOrThrow("category")
            val allDay = cursor.getColumnIndexOrThrow("is_all_day")
            val reminder = cursor.getColumnIndexOrThrow("reminder_minutes")

            while (cursor.moveToNext()) {
                val untilValue = if (cursor.isNull(until)) null else LocalDate.parse(cursor.getString(until))
                schedules += Schedule(
                    id = cursor.getLong(id),
                    title = cursor.getString(title),
                    description = cursor.getString(description),
                    startDate = LocalDate.parse(cursor.getString(date)),
                    startMinute = cursor.getInt(start),
                    endMinute = cursor.getInt(end),
                    recurrence = Recurrence.fromWire(cursor.getString(recurrence)),
                    weekdayMask = cursor.getInt(mask),
                    repeatUntil = untilValue,
                    category = cursor.getString(category),
                    isAllDay = cursor.getInt(allDay) != 0,
                    reminderMinutesBefore = cursor.getInt(reminder)
                )
            }
        }
        return schedules
    }

    fun getAllExceptions(): List<ScheduleException> {
        val exceptions = mutableListOf<ScheduleException>()
        readableDatabase.query("schedule_exceptions", null, null, null, null, null, "occurrence_date ASC").use { cursor ->
            val scheduleId = cursor.getColumnIndexOrThrow("schedule_id")
            val date = cursor.getColumnIndexOrThrow("occurrence_date")
            val cancelled = cursor.getColumnIndexOrThrow("is_cancelled")
            val title = cursor.getColumnIndexOrThrow("title")
            val description = cursor.getColumnIndexOrThrow("description")
            val start = cursor.getColumnIndexOrThrow("start_minute")
            val end = cursor.getColumnIndexOrThrow("end_minute")
            val allDay = cursor.getColumnIndexOrThrow("is_all_day")
            val category = cursor.getColumnIndexOrThrow("category")
            val reminder = cursor.getColumnIndexOrThrow("reminder_minutes")

            while (cursor.moveToNext()) {
                exceptions += ScheduleException(
                    scheduleId = cursor.getLong(scheduleId),
                    occurrenceDate = LocalDate.parse(cursor.getString(date)),
                    isCancelled = cursor.getInt(cancelled) != 0,
                    title = cursor.getStringOrNull(title),
                    description = cursor.getStringOrNull(description),
                    startMinute = cursor.getNullableInt(start),
                    endMinute = cursor.getNullableInt(end),
                    isAllDay = if (cursor.isNull(allDay)) null else cursor.getInt(allDay) != 0,
                    category = cursor.getStringOrNull(category),
                    reminderMinutesBefore = cursor.getNullableInt(reminder)
                )
            }
        }
        return exceptions
    }

    fun save(schedule: Schedule): Long {
        val values = ContentValues().apply {
            put("title", schedule.title.trim())
            put("description", schedule.description.trim())
            put("start_date", schedule.startDate.toString())
            put("start_minute", schedule.startMinute)
            put("end_minute", schedule.endMinute)
            put("recurrence", schedule.recurrence.wireValue)
            put("weekday_mask", schedule.weekdayMask)
            if (schedule.repeatUntil == null) putNull("repeat_until") else put("repeat_until", schedule.repeatUntil.toString())
            put("category", schedule.category)
            put("is_all_day", if (schedule.isAllDay) 1 else 0)
            put("reminder_minutes", schedule.reminderMinutesBefore)
        }

        return if (schedule.id == 0L) {
            writableDatabase.insertOrThrow(TABLE, null, values)
        } else {
            writableDatabase.update(TABLE, values, "id = ?", arrayOf(schedule.id.toString()))
            schedule.id
        }
    }

    fun saveException(exception: ScheduleException) {
        val values = ContentValues().apply {
            put("schedule_id", exception.scheduleId)
            put("occurrence_date", exception.occurrenceDate.toString())
            put("is_cancelled", if (exception.isCancelled) 1 else 0)
            putNullable("title", exception.title)
            putNullable("description", exception.description)
            putNullable("start_minute", exception.startMinute)
            putNullable("end_minute", exception.endMinute)
            putNullable("is_all_day", exception.isAllDay?.let { if (it) 1 else 0 })
            putNullable("category", exception.category)
            putNullable("reminder_minutes", exception.reminderMinutesBefore)
        }
        writableDatabase.insertWithOnConflict("schedule_exceptions", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun delete(id: Long) {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete(TABLE, "id = ?", arrayOf(id.toString()))
            writableDatabase.delete("schedule_exceptions", "schedule_id = ?", arrayOf(id.toString()))
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    fun deleteException(scheduleId: Long, date: LocalDate) {
        writableDatabase.delete(
            "schedule_exceptions",
            "schedule_id = ? AND occurrence_date = ?",
            arrayOf(scheduleId.toString(), date.toString())
        )
    }

    private fun android.database.Cursor.getStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)
    private fun android.database.Cursor.getNullableInt(index: Int): Int? = if (isNull(index)) null else getInt(index)
    private fun ContentValues.putNullable(key: String, value: String?) { if (value == null) putNull(key) else put(key, value) }
    private fun ContentValues.putNullable(key: String, value: Int?) { if (value == null) putNull(key) else put(key, value) }

    companion object {
        private const val DATABASE_NAME = "dayline.db"
        private const val DATABASE_VERSION = 2
        private const val TABLE = "schedules"
    }
}
