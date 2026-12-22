package com.example.myapplication.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myapplication.R
import com.example.myapplication.alert.ActiveAlert
import com.example.myapplication.alert.AlertModes
import com.example.myapplication.ui.theme.AlertRedDeep
import com.example.myapplication.ui.theme.BrandTealDark

private val AlertGradient = Brush.linearGradient(
    listOf(Color(0xFFE5484D), Color(0xFFB42318)),
)

private val BrandGradient = Brush.linearGradient(
    listOf(Color(0xFF11786E), Color(0xFF083F3A)),
)

private val GuardOffGradient = Brush.linearGradient(
    listOf(Color(0xFF3F5F5B), Color(0xFF223A37)),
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
        val smsGrantedNow = result[Manifest.permission.RECEIVE_SMS] ?: uiState.smsPermissionGranted
        if (pendingEnable) {
            pendingEnable = false
            if (smsGrantedNow) {
                permissionNotice = null
                viewModel.enableGuard()
            } else {
                permissionNotice = "未授予短信权限，无法开启守护。"
            }
        } else if (result[Manifest.permission.RECEIVE_SMS] == false) {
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
                if (!uiState.smsPermissionGranted) add(Manifest.permission.RECEIVE_SMS)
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
        permissionLauncher.launch(arrayOf(Manifest.permission.RECEIVE_SMS))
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
        onRequestSmsPermission = onRequestSmsPermission,
        onRequestNotificationPermission = onRequestNotificationPermission,
        onOpenSmsSettings = { openAppDetails(context) },
        onOpenNotificationSettings = { openNotificationSettings(context) },
        onStopAlert = viewModel::stopAlert,
        onTestAlert = viewModel::testAlert,
    )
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
    onRequestSmsPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenSmsSettings: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onStopAlert: () -> Unit,
    onTestAlert: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            uiState.activeAlert?.let { alert ->
                item { ActiveAlertCard(alert = alert, onStop = onStopAlert) }
            }

            item { AppHeader(uiState) }

            item {
                GuardCard(
                    uiState = uiState,
                    onGuardToggle = onGuardToggle,
                    onTestAlert = onTestAlert,
                )
            }

            item {
                AlertMethodsCard(
                    modes = uiState.alertModes,
                    onSoundChange = onSoundToggle,
                    onVibrationChange = onVibrationToggle,
                    onFlashChange = onFlashToggle,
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

            item { FooterNotes() }
        }
    }
}

@Composable
private fun AppHeader(uiState: HomeUiState) {
    val running = uiState.guardEnabled && uiState.serviceRunning
    val pillText: String
    val pillContainer: Color
    val pillContent: Color
    when {
        running -> {
            pillText = "守护中"
            pillContainer = MaterialTheme.colorScheme.primaryContainer
            pillContent = MaterialTheme.colorScheme.onPrimaryContainer
        }
        uiState.guardEnabled -> {
            pillText = "未运行"
            pillContainer = MaterialTheme.colorScheme.errorContainer
            pillContent = MaterialTheme.colorScheme.onErrorContainer
        }
        else -> {
            pillText = "未开启"
            pillContainer = MaterialTheme.colorScheme.surfaceVariant
            pillContent = MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_brand_logo),
                contentDescription = null,
                modifier = Modifier.size(54.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(10.dp))
                    StatusPill(text = pillText, containerColor = pillContainer, contentColor = pillContent)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "关键字短信 · 即时提醒",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = "收到含关键字的短信时，立即按设定方式响铃、震动或闪烁闪光灯，直到你手动停止。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatusPill(text: String, containerColor: Color, contentColor: Color) {
    Surface(shape = CircleShape, color = containerColor) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(contentColor, CircleShape),
            )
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
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(AlertGradient),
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
                        label = "发送号码",
                        value = alert.sender.ifBlank { "未知号码" },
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
private fun GuardCard(
    uiState: HomeUiState,
    onGuardToggle: (Boolean) -> Unit,
    onTestAlert: () -> Unit,
) {
    val statusText = when {
        !uiState.guardEnabled -> "守护未开启"
        uiState.serviceRunning -> "守护运行中"
        else -> "守护未运行"
    }
    val dotColor = when {
        !uiState.guardEnabled -> Color(0xFFCBD5E1)
        uiState.serviceRunning -> Color(0xFF4ADE80)
        else -> Color(0xFFFBBF24)
    }
    val gradient = if (uiState.guardEnabled) BrandGradient else GuardOffGradient

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(gradient),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .background(dotColor, CircleShape),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.92f),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "后台短信守护",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
                Switch(
                    checked = uiState.guardEnabled,
                    onCheckedChange = onGuardToggle,
                    enabled = uiState.keywords.isNotEmpty(),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BrandTealDark,
                        checkedTrackColor = Color(0xFFA7F3D0),
                        uncheckedThumbColor = Color(0xFFE2ECEA),
                        uncheckedTrackColor = Color.White.copy(alpha = 0.18f),
                        uncheckedBorderColor = Color.White.copy(alpha = 0.45f),
                        disabledCheckedThumbColor = Color(0xFF6B8F88),
                        disabledCheckedTrackColor = Color.White.copy(alpha = 0.16f),
                        disabledUncheckedThumbColor = Color.White.copy(alpha = 0.45f),
                        disabledUncheckedTrackColor = Color.White.copy(alpha = 0.1f),
                        disabledUncheckedBorderColor = Color.White.copy(alpha = 0.2f),
                    ),
                )
            }
            Text(
                text = "开启后保持一条低优先级常驻通知，在锁屏和后台也能可靠提醒。",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.78f),
            )
            if (uiState.keywords.isEmpty()) {
                Text(
                    text = "请至少添加一个关键字后再开启守护。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFFD6A5),
                )
            }
            if (uiState.guardEnabled && !uiState.serviceRunning) {
                Text(
                    text = "守护服务未运行，正在尝试恢复；如未恢复可关闭后重新开启。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFFD6A5),
                )
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.15f))
            OutlinedButton(
                onClick = onTestAlert,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_flash),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "测试提醒",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                text = "无需等待短信即可验证所选提醒方式，以及三种停止方式。",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.65f),
            )
        }
    }
}

@Composable
private fun SectionHeader(
    iconRes: Int,
    title: String,
    subtitle: String,
    containerColor: Color,
    iconTint: Color,
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AppCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun AlertMethodsCard(
    modes: AlertModes,
    onSoundChange: (Boolean) -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onFlashChange: (Boolean) -> Unit,
) {
    val enabledCount = listOf(modes.sound, modes.vibration, modes.flash).count { it }
    AppCard {
        SectionHeader(
            iconRes = R.drawable.ic_volume_up,
            title = "提醒方式",
            subtitle = "默认全部开启，至少保留一种；修改后将在下一次提醒生效。",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.primary,
        )
        AlertModeRow(
            iconRes = R.drawable.ic_volume_up,
            title = "声音",
            description = "以最大闹钟音量循环播放提示音",
            checked = modes.sound,
            enabled = !modes.sound || enabledCount > 1,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.primary,
            onCheckedChange = onSoundChange,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AlertModeRow(
            iconRes = R.drawable.ic_vibration,
            title = "振动",
            description = "循环震动直到手动停止",
            checked = modes.vibration,
            enabled = !modes.vibration || enabledCount > 1,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            iconTint = MaterialTheme.colorScheme.secondary,
            onCheckedChange = onVibrationChange,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        AlertModeRow(
            iconRes = R.drawable.ic_flash,
            title = "闪光灯闪烁",
            description = "提醒期间循环闪烁后置闪光灯（需设备支持）",
            checked = modes.flash,
            enabled = !modes.flash || enabledCount > 1,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            iconTint = MaterialTheme.colorScheme.tertiary,
            onCheckedChange = onFlashChange,
        )
    }
}

@Composable
private fun AlertModeRow(
    iconRes: Int,
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    containerColor: Color,
    iconTint: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (enabled) containerColor else containerColor.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = if (enabled) iconTint else iconTint.copy(alpha = 0.5f),
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline,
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
) {
    AppCard {
        SectionHeader(
            iconRes = R.drawable.ic_key,
            title = "权限",
            subtitle = "用于后台监听短信与展示提醒通知",
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            iconTint = MaterialTheme.colorScheme.secondary,
        )
        PermissionRow(
            title = "接收短信",
            description = "用于监听新短信并匹配关键字",
            granted = uiState.smsPermissionGranted,
            onRequest = onRequestSmsPermission,
            onOpenSettings = onOpenSmsSettings,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        PermissionRow(
            title = "通知",
            description = "用于显示常驻通知、提醒通知与停止按钮",
            granted = uiState.notificationsGranted,
            onRequest = onRequestNotificationPermission,
            onOpenSettings = onOpenNotificationSettings,
        )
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            StatusPill(
                text = if (granted) "已授权" else "未授权",
                containerColor = if (granted) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.errorContainer,
                contentColor = if (granted) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onErrorContainer,
            )
        }
        if (!granted) {
            Button(
                onClick = onRequest,
                modifier = Modifier.height(38.dp),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
            ) {
                Text("授权", style = MaterialTheme.typography.labelLarge)
            }
        }
        TextButton(
            onClick = onOpenSettings,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Text("设置", style = MaterialTheme.typography.labelLarge)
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
    AppCard {
        SectionHeader(
            iconRes = R.drawable.ic_sms,
            title = "提醒关键字",
            subtitle = "短信内容包含任意一个关键字就会触发提醒，不区分英文大小写。",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.primary,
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
            )
            Button(
                onClick = onAddKeyword,
                modifier = Modifier.height(52.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
            ) {
                Text("添加", style = MaterialTheme.typography.titleSmall)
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
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = keyword,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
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
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "使用说明",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "开启守护后会保留一条低优先级常驻通知，这是系统要求在后台持续监听的方式。\n" +
                "部分手机系统会限制后台服务，若提醒失效，请在系统设置中允许自启动并关闭省电限制。\n" +
                "短信内容只用于本次提醒，不会保存或上传。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "挪车提醒 · 本地运行",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun openAppDetails(context: Context) {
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

private fun openNotificationSettings(context: Context) {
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
