package com.tyler.selfcontrol.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.tyler.selfcontrol.domain.LockTime
import com.tyler.selfcontrol.ui.components.AppIcon
import com.tyler.selfcontrol.ui.viewmodel.AppPickerViewModel
import com.tyler.selfcontrol.ui.viewmodel.InstalledAppUi
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@Composable
fun AppPickerScreen(
    onClose: () -> Unit,
    viewModel: AppPickerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val apps by viewModel.apps.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val lockedPackages by viewModel.lockedPackages.collectAsState()

    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDurationSheet by remember { mutableStateOf(false) }
    var isLocking by remember { mutableStateOf(false) }
    var lockError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val filteredApps = remember(apps, query) {
        val keyword = query.trim()
        if (keyword.isEmpty()) {
            apps
        } else {
            apps.filter {
                it.label.contains(keyword, ignoreCase = true) ||
                    it.packageName.contains(keyword, ignoreCase = true)
            }
        }
    }
    val selectedApps = remember(apps, selected) {
        apps.filter { it.packageName in selected }
    }

    BackHandler(enabled = !showDurationSheet) {
        onClose()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回"
                    )
                }
                Text(
                    text = "选择应用",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    Text(
                        text = "已选 ${selected.size} 个",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            lockError = null
                            showDurationSheet = true
                        },
                        enabled = selected.isNotEmpty(),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("下一步")
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 24.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索应用") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                filteredApps.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "没有找到应用",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isLocked = app.packageName in lockedPackages
                            val isSelected = app.packageName in selected
                            AppSelectableRow(
                                app = app,
                                isLocked = isLocked,
                                isSelected = isSelected,
                                onToggle = {
                                    if (!isLocked) {
                                        selected = if (isSelected) {
                                            selected - app.packageName
                                        } else {
                                            selected + app.packageName
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDurationSheet) {
        DurationSetupSheet(
            selectedApps = selectedApps,
            isLocking = isLocking,
            errorMessage = lockError,
            nowProvider = { viewModel.nowTrusted() },
            onDismiss = {
                if (!isLocking) {
                    showDurationSheet = false
                    lockError = null
                }
            },
            onConfirm = { unlockAtMillis ->
                scope.launch {
                    isLocking = true
                    lockError = null
                    val outcome = viewModel.lockSelected(selectedApps, unlockAtMillis)
                    isLocking = false
                    if (outcome.isSuccess) {
                        Toast.makeText(
                            context,
                            "已锁定 ${outcome.lockedPackages.size} 个应用",
                            Toast.LENGTH_SHORT
                        ).show()
                        selected = emptySet()
                        showDurationSheet = false
                        onClose()
                    } else {
                        lockError = outcome.errorMessage ?: "锁定失败"
                    }
                }
            }
        )
    }
}

@Composable
private fun AppSelectableRow(
    app: InstalledAppUi,
    isLocked: Boolean,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val background = when {
        isSelected -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> Color.Transparent
    }
    Surface(
        color = background,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = !isLocked, onClick = onToggle)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            AppIcon(packageName = app.packageName, size = 42.dp)
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isLocked) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (isLocked) {
                    Text(
                        text = "已锁定",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isLocked) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "已锁定",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggle() }
                )
            }
        }
    }
}

private data class DurationPreset(
    val label: String,
    val years: Int,
    val days: Int,
    val hours: Int,
    val minutes: Int
)

private val DURATION_PRESETS = listOf(
    DurationPreset("1小时", 0, 0, 1, 0),
    DurationPreset("1天", 0, 1, 0, 0),
    DurationPreset("7天", 0, 7, 0, 0),
    DurationPreset("30天", 0, 30, 0, 0),
    DurationPreset("1年", 1, 0, 0, 0),
    DurationPreset("2年", 2, 0, 0, 0),
    DurationPreset("3年", 3, 0, 0, 0)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DurationSetupSheet(
    selectedApps: List<InstalledAppUi>,
    isLocking: Boolean,
    errorMessage: String?,
    nowProvider: () -> Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zone = remember { ZoneId.systemDefault() }
    val nowMillis = nowProvider()

    var mode by remember { mutableStateOf(0) } // 0 = 时长，1 = 截止日期
    var selectedPreset by remember { mutableStateOf(1) }
    var yearsText by remember { mutableStateOf("0") }
    var daysText by remember { mutableStateOf("1") }
    var hoursText by remember { mutableStateOf("0") }
    var minutesText by remember { mutableStateOf("0") }

    var selectedDate by remember { mutableStateOf(LocalDate.now().plusDays(1)) }
    var selectedHour by remember { mutableStateOf(9) }
    var selectedMinute by remember { mutableStateOf(0) }

    var showConfirm by remember { mutableStateOf(false) }

    val years = yearsText.toIntOrNull() ?: 0
    val days = daysText.toIntOrNull() ?: 0
    val hours = hoursText.toIntOrNull() ?: 0
    val minutes = minutesText.toIntOrNull() ?: 0

    val durationUnlockAt = remember(mode, nowMillis, years, days, hours, minutes) {
        LockTime.durationUnlockAt(nowMillis, years, days, hours, minutes, zone)
    }
    val deadlineUnlockAt = remember(mode, selectedDate, selectedHour, selectedMinute, nowMillis) {
        val candidate = LockTime.dateTimeUnlockAt(selectedDate, selectedHour, selectedMinute, zone)
        if (candidate > nowMillis) candidate else null
    }
    val unlockAtMillis = if (mode == 0) durationUnlockAt else deadlineUnlockAt
    val canLock = !isLocking && selectedApps.isNotEmpty() && unlockAtMillis != null

    ModalBottomSheet(
        onDismissRequest = { if (!isLocking) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "设置锁定时间",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "已选择 ${selectedApps.size} 个应用",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ModeTab(
                    title = "时长",
                    selected = mode == 0,
                    modifier = Modifier.weight(1f),
                    onClick = { mode = 0 }
                )
                ModeTab(
                    title = "截止日期",
                    selected = mode == 1,
                    modifier = Modifier.weight(1f),
                    onClick = { mode = 1 }
                )
            }

            if (mode == 0) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    DURATION_PRESETS.forEachIndexed { index, preset ->
                        FilterChip(
                            selected = selectedPreset == index,
                            onClick = {
                                selectedPreset = index
                                yearsText = preset.years.toString()
                                daysText = preset.days.toString()
                                hoursText = preset.hours.toString()
                                minutesText = preset.minutes.toString()
                            },
                            label = { Text(preset.label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(
                        label = "年",
                        value = yearsText,
                        onValueChange = {
                            yearsText = it
                            selectedPreset = -1
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(
                        label = "天",
                        value = daysText,
                        onValueChange = {
                            daysText = it
                            selectedPreset = -1
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(
                        label = "小时",
                        value = hoursText,
                        onValueChange = {
                            hoursText = it
                            selectedPreset = -1
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NumberField(
                        label = "分钟",
                        value = minutesText,
                        onValueChange = {
                            minutesText = it
                            selectedPreset = -1
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PickerField(
                        label = "日期",
                        value = selectedDate.toString(),
                        onClick = {
                            DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    selectedDate = LocalDate.of(year, month + 1, day)
                                },
                                selectedDate.year,
                                selectedDate.monthValue - 1,
                                selectedDate.dayOfMonth
                            ).show()
                        },
                        modifier = Modifier.weight(1.4f)
                    )
                    PickerField(
                        label = "时间",
                        value = String.format(Locale.US, "%02d:%02d", selectedHour, selectedMinute),
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    selectedHour = hour
                                    selectedMinute = minute
                                },
                                selectedHour,
                                selectedMinute,
                                true
                            ).show()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (unlockAtMillis != null) {
                        "将于 ${LockTime.formatDateTime(unlockAtMillis)} 自动解锁"
                    } else if (mode == 0) {
                        "请输入有效的锁定时长"
                    } else {
                        "解锁时间必须晚于当前时间"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (unlockAtMillis != null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.padding(16.dp)
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = { showConfirm = true },
                enabled = canLock,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                if (isLocking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("正在锁定…")
                } else {
                    Text("锁定 ${selectedApps.size} 个应用")
                }
            }
        }
    }

    if (showConfirm && unlockAtMillis != null) {
        AlertDialog(
            onDismissRequest = { if (!isLocking) showConfirm = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("确认锁定") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "将锁定 ${selectedApps.size} 个应用",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = selectedApps.take(6).joinToString("、") { it.label } +
                            if (selectedApps.size > 6) " 等" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "解锁时间",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = LockTime.formatDateTime(unlockAtMillis),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "锁定期间无法提前解锁；卸载重装后仍会自动锁定。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirm = false
                        onConfirm(unlockAtMillis)
                    },
                    enabled = !isLocking
                ) {
                    Text("确认锁定")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showConfirm = false },
                    enabled = !isLocking
                ) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun ModeTab(
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { newValue ->
            onValueChange(newValue.filter { it.isDigit() }.take(4))
        },
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

@Composable
private fun PickerField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}
