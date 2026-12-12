package com.dayline.calendar

import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.dayline.calendar.data.Recurrence
import com.dayline.calendar.data.ReminderOptions
import com.dayline.calendar.data.Schedule
import com.dayline.calendar.data.ScheduleCategories
import com.dayline.calendar.data.ScheduleDatabase
import com.dayline.calendar.data.ScheduleException
import com.dayline.calendar.data.ScheduleOccurrence
import com.dayline.calendar.data.formatDuration
import com.dayline.calendar.data.formatMinute
import com.dayline.calendar.data.occurrenceOn
import com.dayline.calendar.data.recurrenceSummary
import com.dayline.calendar.data.weekdayBit
import com.dayline.calendar.reminders.ReminderScheduler
import com.dayline.calendar.ui.AccentCoral
import com.dayline.calendar.ui.AccentLavender
import com.dayline.calendar.ui.AccentMint
import com.dayline.calendar.ui.DaylineTheme
import com.dayline.calendar.ui.InkPrimary
import com.dayline.calendar.ui.InkSecondary
import com.dayline.calendar.ui.NightBackground
import com.dayline.calendar.ui.NightOutline
import com.dayline.calendar.ui.NightSurface
import com.dayline.calendar.ui.NightSurfaceRaised
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class AgendaItem(
    val schedule: Schedule,
    val occurrence: ScheduleOccurrence
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(13, 16, 24)
        window.navigationBarColor = android.graphics.Color.rgb(13, 16, 24)
        window.decorView.systemUiVisibility = 0
        val launchDate = intent.getStringExtra("selected_date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
        setContent { DaylineTheme { DaylineApp(launchDate) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DaylineApp(initialDate: LocalDate) {
    val context = LocalContext.current
    val database = remember { ScheduleDatabase(context.applicationContext) }
    val coroutineScope = rememberCoroutineScope()

    var schedules by remember { mutableStateOf(emptyList<Schedule>()) }
    var exceptions by remember { mutableStateOf(emptyList<ScheduleException>()) }
    var selectedDate by remember { mutableStateOf(initialDate) }
    var displayedMonth by remember { mutableStateOf(YearMonth.from(initialDate)) }
    var showEditor by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<Schedule?>(null) }
    var editingOccurrence by remember { mutableStateOf<ScheduleOccurrence?>(null) }
    var editingOneOccurrence by remember { mutableStateOf(false) }
    var scopeSchedule by remember { mutableStateOf<Schedule?>(null) }
    var scopeOccurrence by remember { mutableStateOf<ScheduleOccurrence?>(null) }
    var deleteSeriesTarget by remember { mutableStateOf<Schedule?>(null) }
    var deleteOccurrenceTarget by remember { mutableStateOf<Pair<Schedule, LocalDate>?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("All") }

    suspend fun readData() {
        val data = withContext(Dispatchers.IO) {
            database.getAll() to database.getAllExceptions()
        }
        schedules = data.first
        exceptions = data.second
    }

    LaunchedEffect(Unit) {
        readData()
        ReminderScheduler.sync(context, emptyList(), schedules, exceptions)
    }

    fun openEditor(schedule: Schedule? = null, occurrence: ScheduleOccurrence? = null, oneOccurrence: Boolean = false) {
        editingSchedule = schedule
        editingOccurrence = occurrence
        editingOneOccurrence = oneOccurrence
        showEditor = true
    }

    fun refreshAfterScheduleSave(schedule: Schedule) {
        coroutineScope.launch {
            val oldSchedules = schedules
            val data = withContext(Dispatchers.IO) {
                database.save(schedule)
                database.getAll() to database.getAllExceptions()
            }
            ReminderScheduler.sync(context, oldSchedules, data.first, data.second)
            schedules = data.first
            exceptions = data.second
            if (schedule.reminderMinutesBefore > 0 && Build.VERSION.SDK_INT >= 33) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (!granted) (context as? Activity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4102)
            }
            showEditor = false
        }
    }

    fun refreshAfterOccurrenceSave(exception: ScheduleException) {
        coroutineScope.launch {
            val data = withContext(Dispatchers.IO) {
                database.saveException(exception)
                database.getAll() to database.getAllExceptions()
            }
            ReminderScheduler.sync(context, schedules, data.first, data.second)
            schedules = data.first
            exceptions = data.second
            if ((exception.reminderMinutesBefore ?: 0) > 0 && Build.VERSION.SDK_INT >= 33) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                if (!granted) (context as? Activity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4102)
            }
            showEditor = false
        }
    }

    fun deleteSchedule(schedule: Schedule) {
        coroutineScope.launch {
            val oldSchedules = schedules
            val data = withContext(Dispatchers.IO) {
                database.delete(schedule.id)
                database.getAll() to database.getAllExceptions()
            }
            ReminderScheduler.sync(context, oldSchedules, data.first, data.second)
            schedules = data.first
            exceptions = data.second
            deleteSeriesTarget = null
        }
    }

    fun deleteOccurrence(schedule: Schedule, date: LocalDate) {
        coroutineScope.launch {
            val data = withContext(Dispatchers.IO) {
                database.saveException(ScheduleException(scheduleId = schedule.id, occurrenceDate = date, isCancelled = true))
                database.getAll() to database.getAllExceptions()
            }
            ReminderScheduler.sync(context, schedules, data.first, data.second)
            schedules = data.first
            exceptions = data.second
            deleteOccurrenceTarget = null
        }
    }

    val exceptionMap = exceptions.associateBy { it.scheduleId to it.occurrenceDate }
    val agendaItems = schedules.mapNotNull { schedule ->
        schedule.occurrenceOn(selectedDate, exceptionMap[schedule.id to selectedDate])?.let { AgendaItem(schedule, it) }
    }.sortedWith(
        compareBy<AgendaItem> { if (it.occurrence.isAllDay) 0 else 1 }
            .thenBy { it.occurrence.startMinute }
            .thenBy { it.occurrence.endMinute }
            .thenBy { it.occurrence.title.lowercase() }
    )
    val filteredAgenda = agendaItems.filter {
        categoryFilter == "All" || it.occurrence.category == categoryFilter
    }
    val searchResults = schedules.filter {
        val query = searchQuery.trim().lowercase()
        query.isNotEmpty() && (
            it.title.lowercase().contains(query) ||
                it.description.lowercase().contains(query) ||
                it.category.lowercase().contains(query)
            )
    }.sortedWith(compareBy<Schedule> { it.startDate }.thenBy { it.startMinute })

    Scaffold(
        containerColor = NightBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { openEditor() },
                containerColor = AccentLavender,
                contentColor = Color(0xFF171329),
                shape = RoundedCornerShape(18.dp),
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add schedule", fontWeight = FontWeight.SemiBold) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NightBackground)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 110.dp)
        ) {
            AppHeader(onToday = {
                selectedDate = LocalDate.now()
                displayedMonth = YearMonth.now()
                searchQuery = ""
                categoryFilter = "All"
            })
            Spacer(Modifier.height(18.dp))
            SearchField(value = searchQuery, onValueChange = { searchQuery = it })

            if (searchQuery.isNotBlank()) {
                Spacer(Modifier.height(22.dp))
                SectionHeading("Search results", "${searchResults.size} ${if (searchResults.size == 1) "match" else "matches"}")
                Spacer(Modifier.height(12.dp))
                if (searchResults.isEmpty()) {
                    EmptySearchState()
                } else {
                    searchResults.forEach { schedule ->
                        SearchResultCard(schedule) { openEditor(schedule) }
                        Spacer(Modifier.height(9.dp))
                    }
                }
            } else {
                Spacer(Modifier.height(22.dp))
                MonthCalendar(
                    month = displayedMonth,
                    selectedDate = selectedDate,
                    schedules = schedules,
                    exceptions = exceptionMap,
                    onPrevious = { displayedMonth = displayedMonth.minusMonths(1) },
                    onNext = { displayedMonth = displayedMonth.plusMonths(1) },
                    onSelectDate = { date ->
                        selectedDate = date
                        displayedMonth = YearMonth.from(date)
                    }
                )
                Spacer(Modifier.height(22.dp))
                DayAgendaHeader(date = selectedDate, count = filteredAgenda.size)
                Spacer(Modifier.height(11.dp))
                CategoryFilters(selected = categoryFilter, onSelect = { categoryFilter = it })
                Spacer(Modifier.height(12.dp))

                if (filteredAgenda.isEmpty()) {
                    EmptyDayState()
                } else {
                    filteredAgenda.forEach { item ->
                        ScheduleCard(item) {
                            if (item.schedule.recurrence == Recurrence.NONE) {
                                openEditor(item.schedule, item.occurrence)
                            } else {
                                scopeSchedule = item.schedule
                                scopeOccurrence = item.occurrence
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
    }

    if (showEditor) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showEditor = false },
            sheetState = sheetState,
            containerColor = NightSurface,
            contentColor = InkPrimary,
            dragHandle = {
                Box(
                    Modifier.padding(top = 12.dp, bottom = 4.dp).size(width = 38.dp, height = 4.dp)
                        .clip(CircleShape).background(NightOutline)
                )
            }
        ) {
            ScheduleEditor(
                initial = editingSchedule,
                initialOccurrence = editingOccurrence,
                oneOccurrence = editingOneOccurrence,
                defaultDate = selectedDate,
                onDismiss = { showEditor = false },
                onSaveSchedule = ::refreshAfterScheduleSave,
                onSaveOccurrence = ::refreshAfterOccurrenceSave,
                onDelete = { schedule, date, oneOccurrence ->
                    showEditor = false
                    if (oneOccurrence) deleteOccurrenceTarget = schedule to date else deleteSeriesTarget = schedule
                }
            )
        }
    }

    scopeSchedule?.let { schedule ->
        val occurrence = scopeOccurrence
        AlertDialog(
            onDismissRequest = { scopeSchedule = null; scopeOccurrence = null },
            containerColor = NightSurfaceRaised,
            title = { Text("Repeating schedule") },
            text = { Text("Would you like to change just this date or the entire series?", color = InkSecondary) },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        openEditor(schedule, occurrence, true)
                        scopeSchedule = null
                        scopeOccurrence = null
                    }) { Text("This occurrence", color = AccentMint) }
                    TextButton(onClick = {
                        openEditor(schedule)
                        scopeSchedule = null
                        scopeOccurrence = null
                    }) { Text("Entire series", color = AccentLavender) }
                }
            },
            dismissButton = {
                TextButton(onClick = { scopeSchedule = null; scopeOccurrence = null }) { Text("Cancel", color = InkSecondary) }
            }
        )
    }

    deleteSeriesTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteSeriesTarget = null },
            containerColor = NightSurfaceRaised,
            title = { Text("Delete schedule series?") },
            text = { Text("“${target.title}” and all its repeating occurrences will be removed.", color = InkSecondary) },
            confirmButton = {
                TextButton(onClick = { deleteSchedule(target) }) { Text("Delete series", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteSeriesTarget = null }) { Text("Cancel", color = InkSecondary) } }
        )
    }

    deleteOccurrenceTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteOccurrenceTarget = null },
            containerColor = NightSurfaceRaised,
            title = { Text("Remove this occurrence?") },
            text = { Text("Only this date will be removed. The rest of the repeating schedule will stay unchanged.", color = InkSecondary) },
            confirmButton = {
                TextButton(onClick = { deleteOccurrence(target.first, target.second) }) { Text("Remove date", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteOccurrenceTarget = null }) { Text("Cancel", color = InkSecondary) } }
        )
    }
}

@Composable
private fun AppHeader(onToday: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(NightSurfaceRaised),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = AccentLavender, modifier = Modifier.size(23.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("dayline", fontSize = 23.sp, fontWeight = FontWeight.Bold, color = InkPrimary, letterSpacing = (-0.6).sp)
                Text("A little more in rhythm.", fontSize = 12.sp, color = InkSecondary)
            }
        }
        TextButton(onClick = onToday) {
            Icon(Icons.Default.Today, contentDescription = null, tint = AccentMint, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Today", color = AccentMint, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Search schedules, notes, categories") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = InkSecondary) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search", tint = InkSecondary)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(15.dp)
    )
}

@Composable
private fun SectionHeading(title: String, detail: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = InkPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Text(detail, color = InkSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun MonthCalendar(
    month: YearMonth,
    selectedDate: LocalDate,
    schedules: List<Schedule>,
    exceptions: Map<Pair<Long, LocalDate>, ScheduleException>,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(month.format(DateTimeFormatter.ofPattern("MMMM", Locale.getDefault())), fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
            Text(month.year.toString(), fontSize = 12.sp, color = InkSecondary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrevious, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month", tint = InkSecondary)
            }
            IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Next month", tint = InkSecondary)
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    val dayLabels = listOf("S", "M", "T", "W", "T", "F", "S")
    Row(Modifier.fillMaxWidth()) {
        dayLabels.forEachIndexed { index, label ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(label, color = if (index == 0 || index == 6) Color(0xFF758095) else InkSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
    Spacer(Modifier.height(7.dp))

    val firstOfMonth = month.atDay(1)
    val leadingDays = firstOfMonth.dayOfWeek.value % 7
    val firstCell = firstOfMonth.minusDays(leadingDays.toLong())

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(6) { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { dayIndex ->
                    val date = firstCell.plusDays((week * 7 + dayIndex).toLong())
                    val isSelected = date == selectedDate
                    val isToday = date == LocalDate.now()
                    val inMonth = YearMonth.from(date) == month
                    val hasSchedule = inMonth && schedules.any { schedule ->
                        schedule.occurrenceOn(date, exceptions[schedule.id to date]) != null
                    }
                    Box(
                        modifier = Modifier.weight(1f).height(43.dp).clickable { onSelectDate(date) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Box(
                                modifier = Modifier.size(33.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) AccentLavender else Color.Transparent),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    date.dayOfMonth.toString(),
                                    color = when {
                                        isSelected -> Color(0xFF171329)
                                        !inMonth -> Color(0xFF4E586B)
                                        isToday -> AccentMint
                                        else -> InkPrimary
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                            Box(
                                Modifier.padding(top = 2.dp).size(width = 4.dp, height = 4.dp)
                                    .clip(CircleShape)
                                    .background(if (hasSchedule) if (isSelected) AccentMint else AccentLavender else Color.Transparent)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayAgendaHeader(date: LocalDate, count: Int) {
    val dateLabel = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault()))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (date == LocalDate.now()) "Today’s agenda" else dateLabel, color = InkPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            if (date == LocalDate.now()) Text(dateLabel, color = InkSecondary, fontSize = 12.sp)
        }
        Surface(color = NightSurfaceRaised, shape = RoundedCornerShape(20.dp)) {
            Text(
                "$count ${if (count == 1) "schedule" else "schedules"}",
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                color = InkSecondary,
                fontSize = 11.sp
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryFilters(selected: String, onSelect: (String) -> Unit) {
    val options = listOf("All") + ScheduleCategories.all
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelect(option) },
                label = { Text(option, fontSize = 11.sp) }
            )
        }
    }
}

@Composable
private fun ScheduleCard(item: AgendaItem, onClick: () -> Unit) {
    val schedule = item.schedule
    val occurrence = item.occurrence
    val accent = when ((schedule.id % 3).toInt()) {
        0 -> AccentLavender
        1 -> AccentMint
        else -> AccentCoral
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = NightSurface),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, NightOutline.copy(alpha = 0.55f))
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(76.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (occurrence.isAllDay) {
                    Text("All day", color = InkPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    Text(formatMinute(occurrence.startMinute), color = InkPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(formatMinute(occurrence.endMinute), color = InkSecondary, fontSize = 11.sp, maxLines = 1)
                    Text(formatDuration(occurrence.startMinute, occurrence.endMinute), color = InkSecondary.copy(alpha = 0.72f), fontSize = 10.sp)
                }
            }
            Box(Modifier.width(3.dp).height(58.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(occurrence.title, color = InkPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (occurrence.description.isNotBlank()) {
                    Text(occurrence.description, color = InkSecondary, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(occurrence.category, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    if (schedule.recurrence != Recurrence.NONE) {
                        Text("· ${schedule.recurrenceSummary()}", color = InkSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (occurrence.reminderMinutesBefore > 0) {
                        Text("· Reminder", color = InkSecondary, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(schedule: Schedule, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = NightSurface,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, NightOutline.copy(alpha = 0.55f))
    ) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(schedule.title, color = InkPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (schedule.description.isNotBlank()) Text(schedule.description, color = InkSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${schedule.category} · ${schedule.recurrenceSummary()} · Starts ${schedule.startDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))}",
                color = AccentMint,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun EmptyDayState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(NightSurfaceRaised), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(22.dp))
        }
        Text("A little breathing room.", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text("Nothing scheduled for this day yet.", color = InkSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun EmptySearchState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Default.Search, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(28.dp))
        Text("No matching schedules", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text("Try another title, note, or category.", color = InkSecondary, fontSize = 12.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditor(
    initial: Schedule?,
    initialOccurrence: ScheduleOccurrence?,
    oneOccurrence: Boolean,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSaveSchedule: (Schedule) -> Unit,
    onSaveOccurrence: (ScheduleException) -> Unit,
    onDelete: (Schedule, LocalDate, Boolean) -> Unit
) {
    val context = LocalContext.current
    var title by remember(initial?.id, oneOccurrence) { mutableStateOf(initialOccurrence?.title ?: initial?.title.orEmpty()) }
    var description by remember(initial?.id, oneOccurrence) { mutableStateOf(initialOccurrence?.description ?: initial?.description.orEmpty()) }
    var startDate by remember(initial?.id) { mutableStateOf(initial?.startDate ?: defaultDate) }
    var startMinute by remember(initial?.id, oneOccurrence) { mutableStateOf(initialOccurrence?.startMinute ?: initial?.startMinute ?: 570) }
    var endMinute by remember(initial?.id, oneOccurrence) { mutableStateOf(initialOccurrence?.endMinute ?: initial?.endMinute ?: 630) }
    var recurrence by remember(initial?.id) { mutableStateOf(initial?.recurrence ?: Recurrence.NONE) }
    var weekdayMask by remember(initial?.id) {
        mutableStateOf(initial?.weekdayMask?.takeIf { it != 0 } ?: weekdayBit((initial?.startDate ?: defaultDate).dayOfWeek))
    }
    var repeatUntil by remember(initial?.id) { mutableStateOf(initial?.repeatUntil) }
    var category by remember(initial?.id, oneOccurrence) { mutableStateOf(initialOccurrence?.category ?: initial?.category ?: ScheduleCategories.PERSONAL) }
    var isAllDay by remember(initial?.id, oneOccurrence) { mutableStateOf(initialOccurrence?.isAllDay ?: initial?.isAllDay ?: false) }
    var reminderMinutes by remember(initial?.id, oneOccurrence) { mutableStateOf(initialOccurrence?.reminderMinutesBefore ?: initial?.reminderMinutesBefore ?: 0) }
    var recurrenceMenuExpanded by remember { mutableStateOf(false) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var reminderMenuExpanded by remember { mutableStateOf(false) }
    var validationMessage by remember { mutableStateOf<String?>(null) }

    fun pickDate(current: LocalDate, onPicked: (LocalDate) -> Unit) {
        DatePickerDialog(
            context,
            { _, year, month, day -> onPicked(LocalDate.of(year, month + 1, day)) },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth
        ).show()
    }

    fun pickTime(currentMinute: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(
            context,
            { _, hour, minute -> onPicked(hour * 60 + minute) },
            currentMinute / 60,
            currentMinute % 60,
            false
        ).show()
    }

    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 760.dp).verticalScroll(rememberScrollState()).imePadding()
            .padding(horizontal = 22.dp).padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                when {
                    initial == null -> "New schedule"
                    oneOccurrence -> "Edit this occurrence"
                    else -> "Edit schedule series"
                },
                color = InkPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (oneOccurrence) "Changes will apply to this date only." else "Give this part of your day a place.",
                color = InkSecondary,
                fontSize = 12.sp
            )
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it; validationMessage = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Title") },
            placeholder = { Text("Morning exercise") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Description") },
            placeholder = { Text("A few details or a reminder to yourself…") },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        )

        EditorSectionLabel("DATE")
        if (oneOccurrence) {
            EditorChoiceRow(
                title = "This occurrence",
                value = defaultDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())),
                onClick = {}
            )
        } else {
            EditorChoiceRow(
                title = "Starts",
                value = startDate.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())),
                onClick = { pickDate(startDate) { startDate = it } }
            )
        }

        EditorSectionLabel("TIMING")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = isAllDay, onCheckedChange = { isAllDay = it })
            Text("All-day event", color = InkPrimary, fontSize = 13.sp)
        }
        if (!isAllDay) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeChoiceCard("Starts", formatMinute(startMinute), Modifier.weight(1f)) { pickTime(startMinute) { startMinute = it; validationMessage = null } }
                TimeChoiceCard("Ends", formatMinute(endMinute), Modifier.weight(1f)) { pickTime(endMinute) { endMinute = it; validationMessage = null } }
            }
        }

        EditorSectionLabel("CATEGORY")
        Box {
            EditorChoiceRow(
                title = "Category",
                value = category,
                onClick = { categoryMenuExpanded = true }
            )
            DropdownMenu(expanded = categoryMenuExpanded, onDismissRequest = { categoryMenuExpanded = false }) {
                ScheduleCategories.all.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = { category = option; categoryMenuExpanded = false }
                    )
                }
            }
        }

        EditorSectionLabel("REMINDER")
        Box {
            EditorChoiceRow(
                title = "Notify me",
                value = ReminderOptions.label(reminderMinutes),
                onClick = { reminderMenuExpanded = true }
            )
            DropdownMenu(expanded = reminderMenuExpanded, onDismissRequest = { reminderMenuExpanded = false }) {
                ReminderOptions.minutes.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(ReminderOptions.label(option)) },
                        onClick = { reminderMinutes = option; reminderMenuExpanded = false }
                    )
                }
            }
        }

        if (!oneOccurrence) {
            EditorSectionLabel("REPEAT")
            Box {
                EditorChoiceRow(
                    title = "Repeats",
                    value = recurrence.label,
                    onClick = { recurrenceMenuExpanded = true }
                )
                DropdownMenu(expanded = recurrenceMenuExpanded, onDismissRequest = { recurrenceMenuExpanded = false }) {
                    Recurrence.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = { recurrence = option; recurrenceMenuExpanded = false }
                        )
                    }
                }
            }
            if (recurrence == Recurrence.WEEKLY) {
                Text("Repeat on", color = InkSecondary, fontSize = 12.sp)
                val days = listOf(
                    DayOfWeek.MONDAY to "Mon", DayOfWeek.TUESDAY to "Tue", DayOfWeek.WEDNESDAY to "Wed",
                    DayOfWeek.THURSDAY to "Thu", DayOfWeek.FRIDAY to "Fri", DayOfWeek.SATURDAY to "Sat", DayOfWeek.SUNDAY to "Sun"
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    days.forEach { (day, label) ->
                        val selected = weekdayMask and weekdayBit(day) != 0
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val bit = weekdayBit(day)
                                weekdayMask = if (selected) weekdayMask and bit.inv() else weekdayMask or bit
                            },
                            label = { Text(label, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }
            }
            if (recurrence != Recurrence.NONE) {
                EditorChoiceRow(
                    title = "Ends repeating",
                    value = repeatUntil?.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())) ?: "Never",
                    trailing = {
                        if (repeatUntil != null) {
                            IconButton(onClick = { repeatUntil = null }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Clear end date", tint = InkSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    onClick = { pickDate(repeatUntil ?: startDate.plusMonths(1)) { repeatUntil = it } }
                )
            }
        }

        validationMessage?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (initial != null) {
                IconButton(onClick = { onDelete(initial, defaultDate, oneOccurrence) }) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete schedule", tint = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
            Button(
                onClick = {
                    when {
                        title.isBlank() -> validationMessage = "Give your schedule a title first."
                        !isAllDay && endMinute <= startMinute -> validationMessage = "The end time needs to be after the start time."
                        !oneOccurrence && recurrence == Recurrence.WEEKLY && weekdayMask == 0 -> validationMessage = "Choose at least one day for this weekly schedule."
                        !oneOccurrence && repeatUntil != null && repeatUntil!!.isBefore(startDate) -> validationMessage = "The repeat end date cannot be before the start date."
                        else -> {
                            if (oneOccurrence && initial != null) {
                                onSaveOccurrence(
                                    ScheduleException(
                                        scheduleId = initial.id,
                                        occurrenceDate = defaultDate,
                                        title = title.trim(),
                                        description = description.trim(),
                                        startMinute = startMinute,
                                        endMinute = endMinute,
                                        isAllDay = isAllDay,
                                        category = category,
                                        reminderMinutesBefore = reminderMinutes
                                    )
                                )
                            } else {
                                onSaveSchedule(
                                    Schedule(
                                        id = initial?.id ?: 0L,
                                        title = title.trim(),
                                        description = description.trim(),
                                        startDate = startDate,
                                        startMinute = startMinute,
                                        endMinute = endMinute,
                                        recurrence = recurrence,
                                        weekdayMask = if (recurrence == Recurrence.WEEKLY) weekdayMask else 0,
                                        repeatUntil = if (recurrence == Recurrence.NONE) null else repeatUntil,
                                        category = category,
                                        isAllDay = isAllDay,
                                        reminderMinutesBefore = reminderMinutes
                                    )
                                )
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentLavender, contentColor = Color(0xFF171329)),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Save schedule", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun EditorSectionLabel(label: String) {
    Text(label, color = InkSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
}

@Composable
private fun EditorChoiceRow(
    title: String,
    value: String,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = NightSurfaceRaised,
        shape = RoundedCornerShape(13.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, NightOutline.copy(alpha = 0.65f))
    ) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 13.dp, bottom = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = InkSecondary, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text(value, color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (trailing != null) trailing()
        }
    }
}

@Composable
private fun TimeChoiceCard(title: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = NightSurfaceRaised,
        shape = RoundedCornerShape(13.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, NightOutline.copy(alpha = 0.65f))
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = InkSecondary, fontSize = 11.sp)
            Text(value, color = InkPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
