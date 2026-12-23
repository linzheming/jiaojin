package com.example.myapplication.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myapplication.R
import com.example.myapplication.alert.ActiveAlert
import com.example.myapplication.alert.AlertModes
import com.example.myapplication.ui.theme.AlertRedDeep
import com.example.myapplication.ui.theme.AmberWarning
import com.example.myapplication.ui.theme.GlassBorder
import com.example.myapplication.ui.theme.GlassSurface
import com.example.myapplication.ui.theme.InkBackground
import com.example.myapplication.ui.theme.InkTextPrimary
import com.example.myapplication.ui.theme.InkTextSecondary
import com.example.myapplication.ui.theme.InkTextTertiary
import com.example.myapplication.ui.theme.Mint
import com.example.myapplication.ui.theme.MintDeep
import com.example.myapplication.ui.theme.MintDim
import com.example.myapplication.ui.theme.MintOn
import com.example.myapplication.ui.theme.MintSoft
import com.example.myapplication.ui.theme.MintStrong

private val AlertGradient = Brush.linearGradient(
    listOf(Color(0xFFE5484D), Color(0xFF8F160F)),
)

private val MintButtonGradient = Brush.linearGradient(
    listOf(Mint, MintStrong),
)

@Composable
fun HomeRoute(viewModel: HomeViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var pendingEnable by remember { mutableStateOf(false) }
    var keywordInput by rememberSaveable { mutableStateOf("") }
    var keywordError by remember { mutableStateOf<String?>(null) }
    var permissionNotice by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        viewModel.refreshPermissions()
        val smsGrantedNow =
            (result[Manifest.permission.RECEIVE_SMS] ?: uiState.smsPermissionGranted) &&
                (result[Manifest.permission.READ_SMS] ?: uiState.smsPermissionGranted)
        if (pendingEnable) {
            pendingEnable = false
            if (smsGrantedNow) {
                permissionNotice = null
                viewModel.enableGuard()
            } else {
                permissionNotice = "未授予短信权限，无法开启守护。"
            }
        } else if (result[Manifest.permission.RECEIVE_SMS] == false || result[Manifest.permission.READ_SMS] == false) {
            permissionNotice = "短信权限未授予。如系统不再弹出授权框，请点击“设置”手动开启。"
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                viewModel.recoverGuardIfNeeded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(
        uiState.loaded,
        uiState.guardEnabled,
        uiState.serviceRunning,
        uiState.smsPermissionGranted,
    ) {
        if (uiState.loaded) viewModel.recoverGuardIfNeeded()
    }

    val onGuardToggle: (Boolean) -> Unit = { enabled ->
        if (!enabled) {
            pendingEnable = false
            permissionNotice = null
            viewModel.disableGuard()
        } else if (uiState.keywords.isEmpty()) {
            permissionNotice = "请先添加至少一个关键字后再开启守护。"
        } else {
            val missingPermissions = buildList {
                if (!uiState.smsPermissionGranted) {
                    add(Manifest.permission.RECEIVE_SMS)
                    add(Manifest.permission.READ_SMS)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.notificationsGranted) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            permissionNotice = null
            if (missingPermissions.isEmpty()) {
                pendingEnable = false
                viewModel.enableGuard()
            } else {
                pendingEnable = true
                permissionLauncher.launch(missingPermissions.toTypedArray())
            }
        }
    }

    val onRequestSmsPermission: () -> Unit = {
        pendingEnable = false
        permissionLauncher.launch(
            arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS),
        )
    }

    val onRequestNotificationPermission: () -> Unit = {
        pendingEnable = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            openNotificationSettings(context)
        }
    }

    val onAddKeyword: () -> Unit = {
        val keyword = keywordInput.trim()
        when {
            keyword.isEmpty() -> keywordError = "请输入关键字"
            uiState.keywords.any { it.equals(keyword, ignoreCase = true) } -> keywordError = "该关键字已存在"
            else -> {
                viewModel.addKeyword(keyword)
                keywordInput = ""
                keywordError = null
            }
        }
    }

    when {
        !uiState.loaded -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(InkBackground),
            )
        }
        !uiState.onboardingCompleted -> {
            OnboardingScreen(
                uiState = uiState,
                onRefreshPermissions = viewModel::refreshPermissions,
                onComplete = { viewModel.completeOnboarding() },
                onSkip = { viewModel.completeOnboarding(enableGuard = false) },
            )
        }
        else -> {
            HomeScreen(
                uiState = uiState,
                keywordInput = keywordInput,
                keywordError = keywordError,
                permissionNotice = permissionNotice,
                onKeywordInputChange = {
                    keywordInput = it.replace('\n', ' ').take(30)
                    keywordError = null
                },
                onAddKeyword = onAddKeyword,
                onRemoveKeyword = viewModel::removeKeyword,
                onGuardToggle = onGuardToggle,
                onSoundToggle = viewModel::setSoundEnabled,
                onVibrationToggle = viewModel::setVibrationEnabled,
                onFlashToggle = viewModel::setFlashEnabled,
                onScreenFlashToggle = viewModel::setScreenFlashEnabled,
                onRequestSmsPermission = onRequestSmsPermission,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onOpenSmsSettings = { openAppDetails(context) },
                onOpenNotificationSettings = { openNotificationSettings(context) },
                onOpenNotificationListenerSettings = { openNotificationListenerSettings(context) },
                onOpenFullScreenSettings = { openFullScreenIntentSettings(context) },
                onOpenBackgroundSettings = { openBackgroundSettings(context) },
                onOpenOnboarding = viewModel::restartOnboarding,
                onStopAlert = viewModel::stopAlert,
                onTestAlert = viewModel::testAlert,
            )
        }
    }
}

@Composable
private fun HomeScreen(
    uiState: HomeUiState,
    keywordInput: String,
    keywordError: String?,
    permissionNotice: String?,
    onKeywordInputChange: (String) -> Unit,
    onAddKeyword: () -> Unit,
    onRemoveKeyword: (String) -> Unit,
    onGuardToggle: (Boolean) -> Unit,
    onSoundToggle: (Boolean) -> Unit,
    onVibrationToggle: (Boolean) -> Unit,
    onFlashToggle: (Boolean) -> Unit,
    onScreenFlashToggle: (Boolean) -> Unit,
    onRequestSmsPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenSmsSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onOpenFullScreenSettings: () -> Unit,
    onOpenBackgroundSettings: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onStopAlert: () -> Unit,
    onTestAlert: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = InkBackground,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(InkBackground),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val w = size.width
                        val h = size.height
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x2E6FE3CF), Color.Transparent),
                                center = Offset(w * 0.5f, -h * 0.03f),
                                radius = w * 1.15f,
                            ),
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x1F188C80), Color.Transparent),
                                center = Offset(w * 1.08f, h * 0.38f),
                                radius = w * 0.85f,
                            ),
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x14FF5A4F), Color.Transparent),
                                center = Offset(-w * 0.1f, h * 0.84f),
                                radius = w * 0.8f,
                            ),
                        )
                    },
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding(),
                contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                uiState.activeAlert?.let { alert ->
                    item { ActiveAlertCard(alert = alert, onStop = onStopAlert) }
                }

                item { AppHeader(uiState) }

                item {
                    GuardHero(
                        uiState = uiState,
                        onGuardToggle = onGuardToggle,
                        onTestAlert = onTestAlert,
                    )
                }

                item {
                    AlertMethodsSection(
                        modes = uiState.alertModes,
                        onSoundChange = onSoundToggle,
                        onVibrationChange = onVibrationToggle,
                        onFlashChange = onFlashToggle,
                        onScreenFlashChange = onScreenFlashToggle,
                    )
                }

                item {
                    KeywordCard(
                        keywords = uiState.keywords,
                        keywordInput = keywordInput,
                        keywordError = keywordError,
                        onKeywordInputChange = onKeywordInputChange,
                        onAddKeyword = onAddKeyword,
                        onRemoveKeyword = onRemoveKeyword,
                    )
                }

                item {
                    PermissionCard(
                        uiState = uiState,
                        permissionNotice = permissionNotice,
                        onRequestSmsPermission = onRequestSmsPermission,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onOpenSmsSettings = onOpenSmsSettings,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        onOpenNotificationListenerSettings = onOpenNotificationListenerSettings,
                        onOpenFullScreenSettings = onOpenFullScreenSettings,
                        onOpenBackgroundSettings = onOpenBackgroundSettings,
                        onOpenOnboarding = onOpenOnboarding,
                    )
                }

                item { FooterNotes() }
            }
        }
    }
}

@Composable
private fun AppHeader(uiState: HomeUiState) {
    val running = uiState.guardEnabled && uiState.serviceRunning
    val pillText: String
    val pillContent: Color
    val pillContainer: Color
    val pillBorder: Color
    when {
        running -> {
            pillText = "守护中"
            pillContent = Mint.copy(alpha = 0.92f)
            pillContainer = Mint.copy(alpha = 0.08f)
            pillBorder = Mint.copy(alpha = 0.30f)
        }
        uiState.guardEnabled -> {
            pillText = "未运行"
            pillContent = AmberWarning
            pillContainer = AmberWarning.copy(alpha = 0.10f)
            pillBorder = AmberWarning.copy(alpha = 0.35f)
        }
        else -> {
            pillText = "未开启"
            pillContent = InkTextSecondary
            pillContainer = Color(0x0DFFFFFF)
            pillBorder = Color(0x26FFFFFF)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_brand_logo),
            contentDescription = null,
            modifier = Modifier.size(46.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = InkTextPrimary,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = "短信 / 通知 · 即时提醒",
                fontSize = 11.5.sp,
                letterSpacing = 0.5.sp,
                color = InkTextSecondary,
            )
        }
        StatusPill(
            text = pillText,
            contentColor = pillContent,
            containerColor = pillContainer,
            borderColor = pillBorder,
        )
    }
}

@Composable
private fun StatusPill(
    text: String,
    contentColor: Color,
    containerColor: Color,
    borderColor: Color,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(11.dp)
                        .background(contentColor.copy(alpha = 0.22f), CircleShape),
                )
                Box(
                    Modifier
                        .size(6.dp)
                        .background(contentColor, CircleShape),
                )
            }
            Spacer(Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ActiveAlertCard(alert: ActiveAlert, onStop: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AlertGradient)
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_stat_alert),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column {
                    Text(
                        text = "正在提醒",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = "请立即查看并处理",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                    )
                }
            }
            Text(
                text = alert.body,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.14f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AlertMetaRow(
                        label = "提醒来源",
                        value = alert.sender.ifBlank { "未知来源" },
                    )
                    if (alert.matchedKeywords.isNotEmpty()) {
                        AlertMetaRow(
                            label = "命中关键字",
                            value = alert.matchedKeywords.joinToString("、"),
                        )
                    }
                }
            }
            Button(
                onClick = onStop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = AlertRedDeep,
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            ) {
                Text(
                    text = "停止提醒",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = "也可以按电源键，或点击通知中的“停止提醒”。",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun AlertMetaRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.75f),
            modifier = Modifier.width(72.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun GuardHero(
    uiState: HomeUiState,
    onGuardToggle: (Boolean) -> Unit,
    onTestAlert: () -> Unit,
) {
    val running = uiState.guardEnabled && uiState.serviceRunning
    val ringLabel = when {
        running -> "守护中"
        uiState.guardEnabled -> "未运行"
        else -> "未开启"
    }
    val ringCaption = when {
        running -> "短信与通知守护中"
        uiState.guardEnabled -> "正在尝试恢复守护"
        else -> "点击圆环开启守护"
    }
    val ringMain = when {
        running -> Mint
        uiState.guardEnabled -> AmberWarning
        else -> Color(0xFF7F9C97)
    }
    val ringStrong = when {
        running -> MintStrong
        uiState.guardEnabled -> Color(0xFFD97706)
        else -> Color(0xFF4A6663)
    }
    val ringDeep = when {
        running -> MintDeep
        uiState.guardEnabled -> Color(0xFF5A3A08)
        else -> Color(0xFF243735)
    }
    val ringFade = ringMain.copy(alpha = 0.16f)
    val ringBrush = Brush.sweepGradient(
        0f to ringMain,
        0.42f to ringStrong,
        0.70f to ringDeep,
        0.86f to ringFade,
        1f to ringFade,
    )
    val glowColor = if (uiState.guardEnabled) ringMain else Color(0xFF7F9C97)
    val metaText = when {
        running -> "前台服务 · 持续到手动停止"
        uiState.guardEnabled -> "守护服务未在运行"
        else -> "开启后保持低优先级常驻通知"
    }
    val ringEnabled = uiState.keywords.isNotEmpty()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "后台守护",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 3.sp,
            color = MintDim,
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .size(196.dp)
                .clip(CircleShape)
                .clickable(
                    enabled = ringEnabled,
                    role = Role.Switch,
                    onClick = { onGuardToggle(!uiState.guardEnabled) },
                )
                .semantics {
                    stateDescription = if (uiState.guardEnabled) "已开启" else "已关闭"
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 5.5.dp.toPx()
                val inset = 11.dp.toPx() + stroke / 2f
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val arcTopLeft = Offset(inset, inset)
                // 外圈柔光
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.58f to Color.Transparent,
                            0.72f to glowColor.copy(alpha = 0.20f),
                            0.86f to glowColor.copy(alpha = 0.07f),
                            1f to Color.Transparent,
                        ),
                        center = center,
                        radius = size.minDimension / 2f,
                    ),
                    radius = size.minDimension / 2f,
                    center = center,
                )
                drawArc(
                    color = Color(0x14FFFFFF),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(stroke),
                )
                rotate(130f) {
                    drawArc(
                        brush = ringBrush,
                        startAngle = 0f,
                        sweepAngle = 312f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_car),
                    contentDescription = null,
                    tint = ringMain,
                    modifier = Modifier.size(38.dp),
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = ringLabel,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp,
                    color = InkTextPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = ringCaption,
                    fontSize = 10.5.sp,
                    letterSpacing = 0.6.sp,
                    color = MintDim,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onTestAlert,
                modifier = Modifier.height(34.dp),
                shape = CircleShape,
                border = BorderStroke(1.dp, Mint.copy(alpha = 0.28f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Mint.copy(alpha = 0.07f),
                    contentColor = MintSoft,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_volume_up),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "测试提醒",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = metaText,
                fontSize = 11.sp,
                color = InkTextTertiary,
            )
        }
        if (uiState.keywords.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "请至少添加一个关键字后再开启守护。",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFFD6A5),
                textAlign = TextAlign.Center,
            )
        }
        if (uiState.guardEnabled && !uiState.serviceRunning) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "守护服务未运行，正在尝试恢复；如未恢复可关闭后重新开启。",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFFD6A5),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "无需等待短信即可验证所选提醒方式，以及三种停止方式。",
            fontSize = 11.sp,
            color = InkTextTertiary.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SectionHeading(
    title: String,
    hint: String? = null,
    subtitle: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = InkTextPrimary,
            )
            if (hint != null) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = hint,
                    fontSize = 11.sp,
                    color = InkTextTertiary,
                )
            }
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                lineHeight = 17.sp,
                color = InkTextSecondary,
            )
        }
    }
}

@Composable
private fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GlassSurface,
        border = BorderStroke(1.dp, GlassBorder),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun AlertMethodsSection(
    modes: AlertModes,
    onSoundChange: (Boolean) -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onFlashChange: (Boolean) -> Unit,
    onScreenFlashChange: (Boolean) -> Unit,
) {
    val enabledCount = listOf(modes.sound, modes.vibration, modes.flash, modes.screenFlash).count { it }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeading(
            title = "提醒方式",
            hint = "可同时开启",
            subtitle = "默认全部开启，至少保留一种；修改后将在下一次提醒生效。",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ModeTile(
                iconRes = R.drawable.ic_volume_up,
                title = "声音提醒",
                description = "高音量响铃",
                checked = modes.sound,
                enabled = !modes.sound || enabledCount > 1,
                onCheckedChange = onSoundChange,
            )
            ModeTile(
                iconRes = R.drawable.ic_vibration,
                title = "振动提醒",
                description = "持续振动",
                checked = modes.vibration,
                enabled = !modes.vibration || enabledCount > 1,
                onCheckedChange = onVibrationChange,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ModeTile(
                iconRes = R.drawable.ic_flash,
                title = "闪光灯闪烁",
                description = "后置闪光灯",
                checked = modes.flash,
                enabled = !modes.flash || enabledCount > 1,
                onCheckedChange = onFlashChange,
            )
            ModeTile(
                iconRes = R.drawable.ic_screen_flash,
                title = "亮屏闪烁",
                description = "锁屏亮屏提示",
                checked = modes.screenFlash,
                enabled = !modes.screenFlash || enabledCount > 1,
                onCheckedChange = onScreenFlashChange,
            )
        }
    }
}

@Composable
private fun RowScope.ModeTile(
    iconRes: Int,
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(shape)
            .background(GlassSurface)
            .border(1.dp, GlassBorder, shape)
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(13.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Mint.copy(alpha = if (enabled) 0.10f else 0.05f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = Color(0xFF9CE5D9).copy(alpha = if (enabled) 1f else 0.4f),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = InkTextPrimary.copy(alpha = if (enabled) 1f else 0.45f),
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = description,
            fontSize = 11.sp,
            color = InkTextSecondary.copy(alpha = if (enabled) 1f else 0.45f),
            maxLines = 1,
        )
        Spacer(Modifier.height(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = MintStrong,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = Color(0xFF8CA29F),
                uncheckedTrackColor = Color(0x14FFFFFF),
                uncheckedBorderColor = Color(0x33FFFFFF),
                disabledCheckedThumbColor = Color(0xFF6E8481),
                disabledCheckedTrackColor = Color(0xFF1E3B38),
                disabledCheckedBorderColor = Color.Transparent,
                disabledUncheckedThumbColor = Color(0xFF4A5D5B),
                disabledUncheckedTrackColor = Color(0x0AFFFFFF),
                disabledUncheckedBorderColor = Color(0x14FFFFFF),
            ),
        )
    }
}

@Composable
private fun PermissionCard(
    uiState: HomeUiState,
    permissionNotice: String?,
    onRequestSmsPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenSmsSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onOpenFullScreenSettings: () -> Unit,
    onOpenBackgroundSettings: () -> Unit,
    onOpenOnboarding: () -> Unit,
) {
    GlassCard {
        SectionHeading(
            title = "权限",
            subtitle = "用于后台监听短信/通知与展示提醒通知",
        )
        PermissionRow(
            title = "短信权限",
            description = "用于接收并读取新短信，匹配关键字",
            granted = uiState.smsPermissionGranted,
            onRequest = onRequestSmsPermission,
            onOpenSettings = onOpenSmsSettings,
        )
        HorizontalDivider(color = Color(0x12FFFFFF))
        PermissionRow(
            title = "通知",
            description = "用于显示常驻通知、提醒通知与停止按钮",
            granted = uiState.notificationsGranted,
            onRequest = onRequestNotificationPermission,
            onOpenSettings = onOpenNotificationSettings,
        )
        HorizontalDivider(color = Color(0x12FFFFFF))
        PermissionRow(
            title = "交管12123 通知（可选）",
            description = "开启通知使用权后，可读取交管12123通知作为补充提醒通道",
            granted = uiState.notificationListenerGranted,
            optional = true,
            onRequest = onOpenNotificationListenerSettings,
            onOpenSettings = onOpenNotificationListenerSettings,
        )
        HorizontalDivider(color = Color(0x12FFFFFF))
        PermissionRow(
            title = "锁屏亮屏",
            description = "锁屏收到短信或通知时点亮屏幕并闪烁提醒（全屏通知）",
            granted = uiState.fullScreenIntentGranted,
            onRequest = onOpenFullScreenSettings,
            onOpenSettings = onOpenFullScreenSettings,
        )
        HorizontalDivider(color = Color(0x12FFFFFF))
        BackgroundSettingsRow(onOpenSettings = onOpenBackgroundSettings)
        if (uiState.alertModes.screenFlash && !uiState.fullScreenIntentGranted) {
            Text(
                text = "未允许全屏通知时，锁屏提醒会降级为普通高优先级通知，不会自动亮屏闪烁。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (isXiaomiDevice()) {
            val context = LocalContext.current
            Column {
                Text(
                    text = "小米 / HyperOS 请在小米权限管理的“其他权限”中允许“通知类短信”，否则交警、银行等通知类短信的到达广播会被系统拦截。",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkTextSecondary,
                )
                if (uiState.alertModes.screenFlash) {
                    Text(
                        text = "锁屏闪烁还需允许“后台弹出界面”和“锁屏显示”，否则锁屏时可能只亮屏、不显示闪烁界面。",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkTextSecondary,
                    )
                }
                TextButton(
                    onClick = { openMiuiPermissions(context) },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = "打开小米权限管理",
                        style = MaterialTheme.typography.labelLarge,
                        color = MintSoft,
                    )
                }
            }
        }
        if (uiState.guardEnabled && !uiState.notificationsGranted) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = "通知权限未开启：仍会响铃和震动，但看不到提醒通知，也无法从通知停止。",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        permissionNotice?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (!uiState.smsPermissionGranted) {
            Text(
                text = "提示：若系统不再弹出授权框，请点击“设置”手动开启短信权限。",
                style = MaterialTheme.typography.bodySmall,
                color = InkTextSecondary,
            )
        }
        TextButton(
            onClick = onOpenOnboarding,
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
        ) {
            Text(
                text = "重新运行启动引导",
                style = MaterialTheme.typography.labelLarge,
                color = MintSoft,
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    optional: Boolean = false,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = InkTextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                fontSize = 11.5.sp,
                color = InkTextSecondary,
            )
            Spacer(Modifier.height(7.dp))
            if (granted) {
                StatusPill(
                    text = "已授权",
                    contentColor = Mint,
                    containerColor = Mint.copy(alpha = 0.10f),
                    borderColor = Mint.copy(alpha = 0.24f),
                )
            } else if (optional) {
                StatusPill(
                    text = "未开启",
                    contentColor = InkTextSecondary,
                    containerColor = Color(0x0DFFFFFF),
                    borderColor = Color(0x26FFFFFF),
                )
            } else {
                StatusPill(
                    text = "未授权",
                    contentColor = Color(0xFFFF9E95),
                    containerColor = Color(0xFFFF5A4F).copy(alpha = 0.12f),
                    borderColor = Color(0xFFFF5A4F).copy(alpha = 0.28f),
                )
            }
        }
        if (!granted) {
            Button(
                onClick = onRequest,
                modifier = Modifier
                    .height(36.dp)
                    .background(MintButtonGradient, RoundedCornerShape(10.dp)),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = MintOn,
                ),
                elevation = null,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            ) {
                Text(
                    text = if (optional) "去开启" else "授权",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        TextButton(
            onClick = onOpenSettings,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Text(
                text = "设置",
                style = MaterialTheme.typography.labelLarge,
                color = MintSoft,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordCard(
    keywords: List<String>,
    keywordInput: String,
    keywordError: String?,
    onKeywordInputChange: (String) -> Unit,
    onAddKeyword: () -> Unit,
    onRemoveKeyword: (String) -> Unit,
) {
    GlassCard {
        SectionHeading(
            title = "提醒关键字",
            hint = "命中任意一个即提醒",
            subtitle = "短信或交管12123通知内容包含任意一个关键字就会触发提醒，不区分英文大小写。",
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = keywordInput,
                onValueChange = onKeywordInputChange,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                label = { Text("添加关键字") },
                singleLine = true,
                isError = keywordError != null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onAddKeyword() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = InkTextPrimary,
                    unfocusedTextColor = InkTextPrimary,
                    focusedContainerColor = Color(0x0AFFFFFF),
                    unfocusedContainerColor = Color(0x0AFFFFFF),
                    errorContainerColor = Color(0x0AFFFFFF),
                    cursorColor = Mint,
                    errorCursorColor = MaterialTheme.colorScheme.error,
                    focusedBorderColor = MintStrong,
                    unfocusedBorderColor = Color(0x26FFFFFF),
                    errorBorderColor = MaterialTheme.colorScheme.error,
                    focusedLabelColor = Mint,
                    unfocusedLabelColor = MintDim,
                    errorLabelColor = MaterialTheme.colorScheme.error,
                ),
            )
            Button(
                onClick = onAddKeyword,
                modifier = Modifier
                    .height(52.dp)
                    .background(MintButtonGradient, RoundedCornerShape(14.dp)),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = MintOn,
                ),
                elevation = null,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
            ) {
                Text(
                    text = "添加",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        keywordError?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (keywords.isEmpty()) {
            Text(
                text = "还没有关键字，添加后才能开启守护。",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                keywords.forEach { keyword ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0x0EFFFFFF),
                        border = BorderStroke(1.dp, Color(0x17FFFFFF)),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = keyword,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFD6E7E4),
                            )
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) { onRemoveKeyword(keyword) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_close),
                                    contentDescription = "删除 $keyword",
                                    tint = Color(0xFF6F8784),
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FooterNotes() {
    Column(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(id = R.drawable.ic_info),
                contentDescription = null,
                tint = InkTextSecondary,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "使用说明",
                style = MaterialTheme.typography.titleSmall,
                color = InkTextSecondary,
            )
        }
        Text(
            text = "开启守护后会保留一条低优先级常驻通知，这是系统要求在后台持续监听的方式。\n" +
                "部分手机系统会限制后台服务，若提醒失效，请在系统设置中允许自启动并关闭省电限制。\n" +
                "短信与交管12123通知内容只用于本次提醒，不会保存或上传。",
            fontSize = 11.5.sp,
            lineHeight = 18.sp,
            color = InkTextTertiary.copy(alpha = 0.9f),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "本地运行 · 数据不上传",
            fontSize = 10.5.sp,
            letterSpacing = 0.6.sp,
            color = Color(0xFF566C69),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BackgroundSettingsRow(onOpenSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(text = "后台运行", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = InkTextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(text = "小米 / HyperOS 请在应用信息中开启自启动并将省电策略设为无限制，否则短信或通知可能被系统拦截", fontSize = 11.5.sp, color = InkTextSecondary)
        }
        TextButton(onClick = onOpenSettings, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
            Text(text = "去设置", style = MaterialTheme.typography.labelLarge, color = MintSoft)
        }
    }
}

internal fun openAppDetails(context: Context) {
    try {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: ActivityNotFoundException) {
    }
}

internal fun isXiaomiDevice(): Boolean =
    Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) ||
        Build.BRAND.equals("Xiaomi", ignoreCase = true)

internal fun openMiuiPermissions(context: Context) {
    val intent = Intent()
        .setComponent(
            ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.permissions.PermissionsEditorActivity",
            ),
        )
        .putExtra("extra_pkgname", context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        openAppDetails(context)
    } catch (_: SecurityException) {
        openAppDetails(context)
    }
}

private fun openBackgroundSettings(context: Context) {
    openAppDetails(context)
}

internal fun openFullScreenIntentSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:${context.packageName}"),
                ),
            )
            return
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    openNotificationSettings(context)
}

internal fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
    }
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        openAppDetails(context)
    }
}

internal fun openNotificationListenerSettings(context: Context) {
    try {
        context.startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: ActivityNotFoundException) {
        openAppDetails(context)
    } catch (_: SecurityException) {
        openAppDetails(context)
    }
}
