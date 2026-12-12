package com.studylock.app.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.studylock.app.core.StudyLockConfig
import com.studylock.app.core.StudyLockEngine
import com.studylock.app.core.StudyLockSnapshot
import com.studylock.app.data.StudyLockLocator
import com.studylock.app.service.StudyLockForegroundService
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BgDark = Color(0xFF0B1120)
private val CardDark = Color(0xFF111827)
private val CardBorder = Color(0xFF1E293B)
private val AccentBlue = Color(0xFF38BDF8)
private val AccentEmerald = Color(0xFF10B981)
private val AccentAmber = Color(0xFFF59E0B)
private val AccentRed = Color(0xFFEF4444)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextMuted = Color(0xFF94A3B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AccentBlue,
                    background = BgDark,
                    surface = CardDark,
                    onBackground = TextPrimary,
                    onSurface = TextPrimary
                )
            ) {
                StudyLockScreen()
            }
        }
    }
}

@Composable
private fun StudyLockScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val engine = remember { StudyLockLocator.engine(context) }

    var snapshot by remember { mutableStateOf(engine.getSnapshot()) }
    var selectedMinutes by remember { mutableIntStateOf(StudyLockConfig.DEFAULT_DURATION_MINUTES) }
    var tamperGuardEnabled by remember { mutableStateOf(true) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    var accessibilityEnabled by remember {
        mutableStateOf(PermissionUtils.isAccessibilityServiceEnabled(context))
    }
    var notificationsGranted by remember {
        mutableStateOf(PermissionUtils.isNotificationPermissionGranted(context))
    }
    var batteryIgnored by remember {
        mutableStateOf(PermissionUtils.isIgnoringBatteryOptimizations(context))
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted
    }

    fun refreshState() {
        accessibilityEnabled = PermissionUtils.isAccessibilityServiceEnabled(context)
        notificationsGranted = PermissionUtils.isNotificationPermissionGranted(context)
        batteryIgnored = PermissionUtils.isIgnoringBatteryOptimizations(context)
        val latest = engine.getSnapshot()
        snapshot = latest
        if (latest.isLocked) {
            StudyLockForegroundService.start(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(snapshot.isLocked) {
        if (snapshot.isLocked) {
            StudyLockForegroundService.start(context)
            while (true) {
                val latest = engine.getSnapshot()
                snapshot = latest
                if (!latest.isLocked) break
                delay(250L)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HeaderSection(isLocked = snapshot.isLocked, accessibilityEnabled = accessibilityEnabled)

        if (!accessibilityEnabled || !notificationsGranted || !batteryIgnored) {
            SetupChecklistCard(
                accessibilityEnabled = accessibilityEnabled,
                notificationsGranted = notificationsGranted,
                batteryIgnored = batteryIgnored,
                onEnableAccessibility = { PermissionUtils.openAccessibilitySettings(context) },
                onOpenAppInfo = { PermissionUtils.openAppInfoSettings(context) },
                onRequestNotifications = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onRequestBattery = { PermissionUtils.openBatteryOptimizationPrompt(context) }
            )
        }

        if (snapshot.isLocked) {
            ActiveLockCard(snapshot = snapshot)
        } else {
            SetupStudyModeCard(
                selectedMinutes = selectedMinutes,
                onSelectMinutes = { selectedMinutes = it },
                tamperGuardEnabled = tamperGuardEnabled,
                onToggleTamperGuard = { tamperGuardEnabled = it },
                accessibilityEnabled = accessibilityEnabled,
                onRequestAccessibility = { PermissionUtils.openAccessibilitySettings(context) },
                onStartClick = { showConfirmDialog = true }
            )
        }

        LockedTargetsCard(isLocked = snapshot.isLocked)
        Spacer(modifier = Modifier.height(12.dp))
    }

    if (showConfirmDialog && !snapshot.isLocked) {
        val durationLabel = StudyLockEngine.formatDurationLabel(selectedMinutes)
        val endTimeText = formatClockTime(System.currentTimeMillis() + selectedMinutes * 60_000L)
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = CardDark,
            titleContentColor = TextPrimary,
            textContentColor = TextMuted,
            title = {
                Text(
                    text = "Start Study Mode ($durationLabel)?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Instagram and YouTube will be locked until $endTimeText. " +
                        "Once started, you CANNOT unlock or cancel Study Mode early."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        val started = engine.startStudyMode(
                            durationMinutes = selectedMinutes,
                            tamperGuardEnabled = tamperGuardEnabled
                        )
                        snapshot = started
                        StudyLockForegroundService.start(context)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = BgDark
                    )
                ) {
                    Text("Lock Now", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel", color = TextMuted)
                }
            }
        )
    }
}

@Composable
private fun HeaderSection(isLocked: Boolean, accessibilityEnabled: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "Study Lock",
                color = TextPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Instagram & YouTube App Blocker",
                color = TextMuted,
                fontSize = 13.sp
            )
        }

        val statusColor = when {
            isLocked -> AccentAmber
            accessibilityEnabled -> AccentEmerald
            else -> AccentRed
        }
        val statusText = when {
            isLocked -> "LOCKED"
            accessibilityEnabled -> "READY"
            else -> "SETUP"
        }

        Surface(
            color = statusColor.copy(alpha = 0.14f),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f))
        ) {
            Text(
                text = statusText,
                color = statusColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun SetupChecklistCard(
    accessibilityEnabled: Boolean,
    notificationsGranted: Boolean,
    batteryIgnored: Boolean,
    onEnableAccessibility: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBattery: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Mobile Setup",
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            PermissionRow(
                title = "App Lock Service (Required)",
                subtitle = if (accessibilityEnabled) {
                    "Active — detects Instagram & YouTube instantly"
                } else {
                    "Enable Accessibility -> Study Lock to block apps reliably"
                },
                isDone = accessibilityEnabled,
                actionLabel = "Enable",
                onAction = onEnableAccessibility
            )

            if (!accessibilityEnabled) {
                Surface(
                    color = AccentAmber.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "If 'Study Lock' is grayed out (Restricted setting) on Android 13+: " +
                                "open App Info -> tap the 3-dot menu (top-right) -> Allow restricted settings.",
                            color = TextMuted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Open App Info ->",
                            color = AccentAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(onClick = onOpenAppInfo)
                        )
                    }
                }
            }

            if (!notificationsGranted) {
                HorizontalDivider(color = CardBorder)
                PermissionRow(
                    title = "Live Timer Notification",
                    subtitle = "Shows remaining lock timing in your notification shade",
                    isDone = false,
                    actionLabel = "Allow",
                    onAction = onRequestNotifications
                )
            }

            if (!batteryIgnored) {
                HorizontalDivider(color = CardBorder)
                PermissionRow(
                    title = "Unrestricted Battery",
                    subtitle = "Prevents phone battery saver from stopping the lock",
                    isDone = false,
                    actionLabel = "Allow",
                    onAction = onRequestBattery
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    isDone: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = TextMuted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        if (isDone) {
            Text(
                text = "ON",
                color = AccentEmerald,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        } else {
            OutlinedButton(
                onClick = onAction,
                border = BorderStroke(1.dp, AccentBlue),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(text = actionLabel, color = AccentBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ActiveLockCard(snapshot: StudyLockSnapshot) {
    val totalMinutes = (snapshot.totalDurationMs / 60_000L).toInt()
    val formattedRemaining = StudyLockEngine.formatRemainingTime(snapshot.remainingMs)
    val startText = formatClockTime(snapshot.lockStartWallMs)
    val endText = formatClockTime(snapshot.lockEndWallMs)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, AccentAmber.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "STUDY MODE LOCKED",
                color = AccentAmber,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(210.dp)
            ) {
                val progress = snapshot.progressFraction
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 14.dp.toPx()
                    drawArc(
                        color = CardBorder,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = AccentBlue,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "TIME LEFT",
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formattedRemaining,
                        color = TextPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Surface(
                color = BgDark,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimingDetailRow("Timer Set", StudyLockEngine.formatDurationLabel(totalMinutes))
                    TimingDetailRow("Started At", startText)
                    TimingDetailRow("Unlocks At", endText)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                color = AccentAmber.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Strict Lock Active: Cannot be unlocked or canceled until the timer finishes.",
                    color = AccentAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun TimingDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = TextMuted, fontSize = 13.sp)
        Text(text = value, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SetupStudyModeCard(
    selectedMinutes: Int,
    onSelectMinutes: (Int) -> Unit,
    tamperGuardEnabled: Boolean,
    onToggleTamperGuard: (Boolean) -> Unit,
    accessibilityEnabled: Boolean,
    onRequestAccessibility: () -> Unit,
    onStartClick: () -> Unit
) {
    val endTimePreview = formatClockTime(System.currentTimeMillis() + selectedMinutes * 60_000L)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Set Study Lock Timing",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Surface(
                color = BgDark,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = StudyLockEngine.formatDurationLabel(selectedMinutes),
                        color = AccentBlue,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Will stay locked until $endTimePreview",
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StepperButton("-5m") {
                            onSelectMinutes(
                                (selectedMinutes - 5).coerceAtLeast(StudyLockConfig.MIN_DURATION_MINUTES)
                            )
                        }
                        StepperButton("-1m") {
                            onSelectMinutes(
                                (selectedMinutes - 1).coerceAtLeast(StudyLockConfig.MIN_DURATION_MINUTES)
                            )
                        }
                        StepperButton("+1m") {
                            onSelectMinutes(
                                (selectedMinutes + 1).coerceAtMost(StudyLockConfig.MAX_DURATION_MINUTES)
                            )
                        }
                        StepperButton("+5m") {
                            onSelectMinutes(
                                (selectedMinutes + 5).coerceAtMost(StudyLockConfig.MAX_DURATION_MINUTES)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudyLockConfig.PRESET_DURATIONS_MINUTES.forEach { preset ->
                    val isSelected = selectedMinutes == preset
                    val chipBg = if (isSelected) AccentBlue.copy(alpha = 0.18f) else BgDark
                    val chipBorder = if (isSelected) AccentBlue else CardBorder
                    val chipText = if (isSelected) AccentBlue else TextMuted

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(chipBg)
                            .border(1.dp, chipBorder, RoundedCornerShape(12.dp))
                            .clickable { onSelectMinutes(preset) }
                            .padding(vertical = 10.dp)
                    ) {
                        Text(
                            text = if (preset == 60) "1 Hr" else if (preset == 120) "2 Hr" else "${preset}m",
                            color = chipText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Strict Anti-Unlock Guard",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Blocks Study Lock's own Settings page while timer is active",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = tamperGuardEnabled,
                    onCheckedChange = onToggleTamperGuard,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BgDark,
                        checkedTrackColor = AccentBlue
                    )
                )
            }

            if (accessibilityEnabled) {
                Button(
                    onClick = onStartClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = BgDark
                    )
                ) {
                    Text(
                        text = "Turn On Study Mode (${StudyLockEngine.formatDurationLabel(selectedMinutes)})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            } else {
                Button(
                    onClick = onRequestAccessibility,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentAmber,
                        contentColor = BgDark
                    )
                ) {
                    Text(
                        text = "Enable App Lock Service First",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun StepperButton(label: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CardDark)
            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(text = label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LockedTargetsCard(isLocked: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Locked Apps",
                color = TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )

            TargetAppRow(
                name = "Instagram",
                packageId = "com.instagram.android (+ Lite)",
                dotColor = Color(0xFFE1306C),
                isLocked = isLocked
            )
            HorizontalDivider(color = CardBorder)
            TargetAppRow(
                name = "YouTube",
                packageId = "com.google.android.youtube",
                dotColor = Color(0xFFFF0000),
                isLocked = isLocked
            )
        }
    }
}

@Composable
private fun TargetAppRow(
    name: String,
    packageId: String,
    dotColor: Color,
    isLocked: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(text = name, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(text = packageId, color = TextMuted, fontSize = 11.sp)
            }
        }
        Text(
            text = if (isLocked) "LOCKED" else "READY",
            color = if (isLocked) AccentAmber else TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun formatClockTime(epochMs: Long): String {
    val formatter = SimpleDateFormat("hh:mm a", Locale.getDefault())
    return formatter.format(Date(epochMs))
}
