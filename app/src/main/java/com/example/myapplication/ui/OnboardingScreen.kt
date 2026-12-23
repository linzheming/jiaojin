package com.example.myapplication.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.R
import com.example.myapplication.ui.theme.AmberWarning
import com.example.myapplication.ui.theme.GlassBorder
import com.example.myapplication.ui.theme.GlassSurface
import com.example.myapplication.ui.theme.InkBackground
import com.example.myapplication.ui.theme.InkTextPrimary
import com.example.myapplication.ui.theme.InkTextSecondary
import com.example.myapplication.ui.theme.InkTextTertiary
import com.example.myapplication.ui.theme.Mint
import com.example.myapplication.ui.theme.MintOn
import com.example.myapplication.ui.theme.MintSoft
import com.example.myapplication.ui.theme.MintStrong

private val OnboardingMintButton = Brush.linearGradient(listOf(Mint, MintStrong))

private enum class OnboardingStep {
    Welcome,
    Sms,
    Notification,
    FullScreen,
    AppNotification,
    Background,
    XiaomiPermissions,
    Ready,
}

@Composable
internal fun OnboardingScreen(
    uiState: HomeUiState,
    onRefreshPermissions: () -> Unit,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
) {
    val context = LocalContext.current
    val steps = remember {
        buildList {
            add(OnboardingStep.Welcome)
            add(OnboardingStep.Sms)
            add(OnboardingStep.Notification)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                add(OnboardingStep.FullScreen)
            }
            add(OnboardingStep.AppNotification)
            add(OnboardingStep.Background)
            if (isXiaomiDevice()) {
                add(OnboardingStep.XiaomiPermissions)
            }
            add(OnboardingStep.Ready)
        }
    }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val currentStep = steps.getOrElse(stepIndex) { OnboardingStep.Ready }
    var notice by remember { mutableStateOf<String?>(null) }
    var finishAfterSmsGrant by remember { mutableStateOf(false) }
    var requestedStep by remember { mutableStateOf<OnboardingStep?>(null) }

    fun goToStep(step: OnboardingStep) {
        val index = steps.indexOf(step)
        if (index >= 0) {
            stepIndex = index
            notice = null
        }
    }

    fun advance() {
        if (stepIndex < steps.lastIndex) {
            stepIndex++
            notice = null
        }
    }

    fun goToFirstIncompleteStep(smsGranted: Boolean = uiState.smsPermissionGranted, notificationsGranted: Boolean = uiState.notificationsGranted) {
        when {
            !smsGranted -> goToStep(OnboardingStep.Sms)
            !notificationsGranted -> goToStep(OnboardingStep.Notification)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                !uiState.fullScreenIntentGranted -> goToStep(OnboardingStep.FullScreen)
            !uiState.notificationListenerGranted -> goToStep(OnboardingStep.AppNotification)
            else -> goToStep(OnboardingStep.Background)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val smsNow =
            (result[Manifest.permission.RECEIVE_SMS] ?: uiState.smsPermissionGranted) &&
                (result[Manifest.permission.READ_SMS] ?: uiState.smsPermissionGranted)
        val notificationsNow =
            result[Manifest.permission.POST_NOTIFICATIONS] ?: uiState.notificationsGranted
        onRefreshPermissions()
        val source = requestedStep
        requestedStep = null
        when (source) {
            OnboardingStep.Welcome -> {
                goToFirstIncompleteStep(smsGranted = smsNow, notificationsGranted = notificationsNow)
                notice = when {
                    !smsNow -> "未获得短信权限，请重新授权或打开系统设置开启。"
                    !notificationsNow -> "未获得通知权限，可重新允许、打开系统设置，或暂不开启继续。"
                    else -> null
                }
            }
            OnboardingStep.Sms -> {
                if (smsNow) {
                    advance()
                } else {
                    notice = "未获得短信权限。如系统不再弹出授权框，请打开系统设置手动开启。"
                }
            }
            OnboardingStep.Notification -> {
                if (notificationsNow) {
                    advance()
                } else {
                    notice = "未获得通知权限，可打开系统设置开启，或暂不开启继续。"
                }
            }
            OnboardingStep.Ready -> {
                if (smsNow) {
                    notice = null
                    if (finishAfterSmsGrant) {
                        finishAfterSmsGrant = false
                        onComplete()
                    }
                } else {
                    finishAfterSmsGrant = false
                    notice = "仍未获得短信权限，无法开启守护。请打开系统设置手动开启。"
                }
            }
            else -> Unit
        }
    }

    fun requestRuntimePermissions(
        includeSms: Boolean,
        includeNotifications: Boolean,
        sourceStep: OnboardingStep,
    ) {
        val permissions = buildList {
            if (includeSms && !uiState.smsPermissionGranted) {
                add(Manifest.permission.RECEIVE_SMS)
                add(Manifest.permission.READ_SMS)
            }
            if (includeNotifications &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !uiState.notificationsGranted
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        notice = null
        if (permissions.isEmpty()) {
            if (sourceStep == OnboardingStep.Welcome) {
                goToFirstIncompleteStep()
            }
            return
        }
        requestedStep = sourceStep
        permissionLauncher.launch(permissions.toTypedArray())
    }

    BackHandler(enabled = stepIndex > 0) {
        stepIndex--
        notice = null
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = InkBackground,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(InkBackground),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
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
            Column(
                modifier = Modifier.fillMaxSize(),
            ) {
                OnboardingTopBar(
                    stepIndex = stepIndex,
                    totalSteps = steps.size,
                    canGoBack = stepIndex > 0,
                    skipLabel = if (uiState.guardEnabled) "关闭" else "跳过",
                    onBack = {
                        stepIndex--
                        notice = null
                    },
                    onSkip = onSkip,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (currentStep) {
                        OnboardingStep.Welcome -> WelcomeStep(
                            onStart = {
                                finishAfterSmsGrant = false
                                requestRuntimePermissions(
                                    includeSms = true,
                                    includeNotifications = true,
                                    sourceStep = OnboardingStep.Welcome,
                                )
                            },
                            onSkip = onSkip,
                        )
                        OnboardingStep.Sms -> SmsStep(
                            granted = uiState.smsPermissionGranted,
                            notice = notice,
                            onRequest = {
                                finishAfterSmsGrant = false
                                requestRuntimePermissions(
                                    includeSms = true,
                                    includeNotifications = false,
                                    sourceStep = OnboardingStep.Sms,
                                )
                            },
                            onOpenSettings = { openAppDetails(context) },
                            onNext = ::advance,
                        )
                        OnboardingStep.Notification -> NotificationStep(
                            granted = uiState.notificationsGranted,
                            notice = notice,
                            onRequest = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    requestRuntimePermissions(
                                        includeSms = false,
                                        includeNotifications = true,
                                        sourceStep = OnboardingStep.Notification,
                                    )
                                } else {
                                    openNotificationSettings(context)
                                }
                            },
                            onOpenSettings = { openNotificationSettings(context) },
                            onSkipForNow = ::advance,
                            onNext = ::advance,
                        )
                        OnboardingStep.FullScreen -> FullScreenStep(
                            granted = uiState.fullScreenIntentGranted,
                            onOpenSettings = { openFullScreenIntentSettings(context) },
                            onSkipForNow = ::advance,
                            onNext = ::advance,
                        )
                        OnboardingStep.AppNotification -> AppNotificationStep(
                            granted = uiState.notificationListenerGranted,
                            onOpenSettings = { openNotificationListenerSettings(context) },
                            onSkipForNow = ::advance,
                            onNext = ::advance,
                        )
                        OnboardingStep.Background -> BackgroundStep(
                            xiaomi = isXiaomiDevice(),
                            onOpenSettings = { openAppDetails(context) },
                            onNext = ::advance,
                        )
                        OnboardingStep.XiaomiPermissions -> XiaomiPermissionsStep(
                            onOpenPermissions = { openMiuiPermissions(context) },
                            onNext = ::advance,
                        )
                        OnboardingStep.Ready -> ReadyStep(
                            uiState = uiState,
                            notice = notice,
                            onComplete = onComplete,
                            onRequestSms = {
                                finishAfterSmsGrant = true
                                requestRuntimePermissions(
                                    includeSms = true,
                                    includeNotifications = false,
                                    sourceStep = OnboardingStep.Ready,
                                )
                            },
                            onOpenSettings = { openAppDetails(context) },
                            onCompleteLater = onSkip,
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                }
            }
        }
    }
}

@Composable
private fun OnboardingTopBar(
    stepIndex: Int,
    totalSteps: Int,
    canGoBack: Boolean,
    skipLabel: String,
    onBack: () -> Unit,
    onSkip: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canGoBack) {
                TextButton(onClick = onBack) {
                    Text(
                        text = "上一步",
                        style = MaterialTheme.typography.labelLarge,
                        color = MintSoft,
                    )
                }
            } else {
                Spacer(Modifier.width(56.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "${stepIndex + 1} / $totalSteps",
                style = MaterialTheme.typography.labelMedium,
                color = InkTextTertiary,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onSkip) {
                Text(
                    text = skipLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = InkTextSecondary,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(totalSteps) { index ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(
                            if (index <= stepIndex) Mint else Color(0x1FFFFFFF),
                        ),
                )
            }
        }
    }
}

@Composable
private fun WelcomeStep(
    onStart: () -> Unit,
    onSkip: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(10.dp))
        Image(
            painter = painterResource(id = R.drawable.ic_brand_logo),
            contentDescription = null,
            modifier = Modifier.size(88.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "欢迎使用挪车提醒",
            style = MaterialTheme.typography.headlineSmall,
            color = InkTextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "收到挪车、违停等关键词短信或交管12123通知时，立即响铃、震动、闪光并亮屏提醒。",
            style = MaterialTheme.typography.bodyMedium,
            color = InkTextSecondary,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp,
        )
        Spacer(Modifier.height(20.dp))
        OnboardingCard {
            Text(
                text = "开始前会引导你完成以下设置",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = InkTextPrimary,
            )
            SetupBullet(index = "1", text = "短信与通知权限：点击后弹出系统授权框")
            SetupBullet(index = "2", text = "锁屏亮屏提醒：允许全屏通知")
            SetupBullet(index = "3", text = "交管12123 通知监听（可选）：补充通知提醒通道")
            SetupBullet(index = "4", text = "后台运行与小米特殊权限：按提示开启")
            SetupBullet(index = "5", text = "完成后自动开启守护")
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "短信与通知内容仅在本机匹配，不会保存或上传。",
            style = MaterialTheme.typography.bodySmall,
            color = InkTextTertiary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        OnboardingPrimaryButton(
            text = "开始一键配置",
            onClick = onStart,
        )
        Spacer(Modifier.height(6.dp))
        OnboardingTextButton(
            text = "跳过，稍后在首页设置",
            onClick = onSkip,
        )
    }
}

@Composable
private fun SmsStep(
    granted: Boolean,
    notice: String?,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onNext: () -> Unit,
) {
    OnboardingStepCard(
        iconRes = R.drawable.ic_sms,
        eyebrow = "权限设置 · 1",
        title = "允许读取短信",
        description = "应用需要接收并读取新短信，才能匹配“挪车”“立即驶离”等关键词。短信内容仅在本机处理，不会保存或上传。",
    ) {
        OnboardingStatusRow(
            title = "短信权限",
            granted = granted,
            grantedText = "已授权",
            pendingText = "未授权",
        )
        notice?.let { OnboardingNotice(it) }
        if (granted) {
            OnboardingPrimaryButton(text = "下一步", onClick = onNext)
        } else {
            OnboardingPrimaryButton(text = "允许短信权限", onClick = onRequest)
            OnboardingSecondaryButton(text = "打开系统设置", onClick = onOpenSettings)
            Text(
                text = "若系统不再弹出授权框，请在系统设置的“权限”中手动允许短信权限。",
                style = MaterialTheme.typography.bodySmall,
                color = InkTextTertiary,
            )
        }
    }
}

@Composable
private fun NotificationStep(
    granted: Boolean,
    notice: String?,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    onSkipForNow: () -> Unit,
    onNext: () -> Unit,
) {
    OnboardingStepCard(
        iconRes = R.drawable.ic_stat_alert,
        eyebrow = "权限设置 · 2",
        title = "允许发送通知",
        description = "用于显示守护中的常驻通知、收到短信或交管12123通知时的高优先级提醒通知，以及通知栏里的“停止提醒”按钮。",
    ) {
        OnboardingStatusRow(
            title = "通知权限",
            granted = granted,
            grantedText = "已开启",
            pendingText = "未开启",
        )
        notice?.let { OnboardingNotice(it) }
        if (granted) {
            OnboardingPrimaryButton(text = "下一步", onClick = onNext)
        } else {
            OnboardingPrimaryButton(text = "允许通知", onClick = onRequest)
            OnboardingSecondaryButton(text = "打开系统设置", onClick = onOpenSettings)
            OnboardingTextButton(text = "暂不开启，继续", onClick = onSkipForNow)
        }
    }
}

@Composable
private fun FullScreenStep(
    granted: Boolean,
    onOpenSettings: () -> Unit,
    onSkipForNow: () -> Unit,
    onNext: () -> Unit,
) {
    OnboardingStepCard(
        iconRes = R.drawable.ic_screen_flash,
        eyebrow = "锁屏提醒",
        title = "开启锁屏亮屏闪烁",
        description = "Android 14 及以上需要允许“全屏通知”，才能在锁屏或熄屏时点亮屏幕并显示红白闪烁提醒。未允许时会降级为普通高优先级通知，仍会响铃和震动。",
    ) {
        OnboardingStatusRow(
            title = "全屏通知",
            granted = granted,
            grantedText = "已允许",
            pendingText = "未允许",
        )
        if (granted) {
            OnboardingPrimaryButton(text = "下一步", onClick = onNext)
        } else {
            OnboardingPrimaryButton(text = "去开启", onClick = onOpenSettings)
            OnboardingTextButton(text = "暂不开启，继续", onClick = onSkipForNow)
            Text(
                text = "在系统页面中开启“允许全屏通知”后返回，本页会自动更新状态。",
                style = MaterialTheme.typography.bodySmall,
                color = InkTextTertiary,
            )
        }
    }
}

@Composable
private fun AppNotificationStep(
    granted: Boolean,
    onOpenSettings: () -> Unit,
    onSkipForNow: () -> Unit,
    onNext: () -> Unit,
) {
    OnboardingStepCard(
        iconRes = R.drawable.ic_stat_alert,
        eyebrow = "可选增强 · 通知监听",
        title = "读取交管12123通知",
        description = "交管12123 的挪车/违停通知有时比短信更快。开启系统“通知使用权”后，应用可读取交管12123通知并复用同一套关键字提醒；不开启仍可正常使用短信提醒。",
    ) {
        OnboardingStatusRow(
            title = "交管12123 通知读取（可选）",
            granted = granted,
            grantedText = "已开启",
            pendingText = "未开启",
            optional = true,
        )
        if (granted) {
            OnboardingPrimaryButton(text = "下一步", onClick = onNext)
        } else {
            OnboardingPrimaryButton(text = "去开启通知使用权", onClick = onOpenSettings)
            OnboardingTextButton(text = "暂不开通，继续", onClick = onSkipForNow)
            Text(
                text = "在系统“通知使用权”页面找到“挪车提醒”并允许，返回后本页会自动更新状态。",
                style = MaterialTheme.typography.bodySmall,
                color = InkTextTertiary,
            )
        }
    }
}

@Composable
private fun BackgroundStep(
    xiaomi: Boolean,
    onOpenSettings: () -> Unit,
    onNext: () -> Unit,
) {
    OnboardingStepCard(
        iconRes = R.drawable.ic_car,
        eyebrow = "后台设置",
        title = "允许后台运行",
        description = if (xiaomi) {
            "小米 / HyperOS 会冻结后台应用。请打开应用信息，开启“自启动”，并将“省电策略”设为“无限制”，否则可能收不到短信或通知、延迟提醒。"
        } else {
            "部分系统会限制后台运行。请打开应用信息，允许后台活动并关闭电池优化，避免提醒延迟。"
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x0DFFFFFF))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (xiaomi) {
                InstructionRow(label = "自启动", value = "开启")
                InstructionRow(label = "省电策略", value = "无限制")
            } else {
                InstructionRow(label = "后台活动", value = "允许")
                InstructionRow(label = "电池优化", value = "不限制")
            }
        }
        OnboardingPrimaryButton(text = "打开应用信息", onClick = onOpenSettings)
        OnboardingTextButton(text = "我已完成，继续", onClick = onNext)
    }
}

@Composable
private fun XiaomiPermissionsStep(
    onOpenPermissions: () -> Unit,
    onNext: () -> Unit,
) {
    OnboardingStepCard(
        iconRes = R.drawable.ic_key,
        eyebrow = "小米特殊权限",
        title = "允许其他权限",
        description = "在小米权限管理中进入“其他权限”，打开以下开关，确保通知类短信和锁屏闪烁提醒正常。",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x0DFFFFFF))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SpecialPermissionRow(
                title = "通知类短信",
                description = "接收交警、银行等通知类短号的短信",
            )
            HorizontalDivider(color = Color(0x12FFFFFF))
            SpecialPermissionRow(
                title = "后台弹出界面",
                description = "锁屏时弹出闪烁提醒界面",
            )
            HorizontalDivider(color = Color(0x12FFFFFF))
            SpecialPermissionRow(
                title = "锁屏显示",
                description = "在锁屏上方显示提醒",
            )
        }
        OnboardingPrimaryButton(text = "打开小米权限管理", onClick = onOpenPermissions)
        OnboardingTextButton(text = "我已完成，继续", onClick = onNext)
        Text(
            text = "如未自动定位到本应用，请在列表中找到“挪车提醒”。",
            style = MaterialTheme.typography.bodySmall,
            color = InkTextTertiary,
        )
    }
}

@Composable
private fun ReadyStep(
    uiState: HomeUiState,
    notice: String?,
    onComplete: () -> Unit,
    onRequestSms: () -> Unit,
    onOpenSettings: () -> Unit,
    onCompleteLater: () -> Unit,
) {
    OnboardingStepCard(
        iconRes = R.drawable.ic_brand_logo,
        eyebrow = "最后一步",
        title = "设置完成",
        description = "点击完成后将自动开启后台守护。之后收到包含关键字的短信或交管12123通知，会立即通过已选方式提醒你。",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0x0DFFFFFF))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OnboardingSummaryRow(
                title = "短信权限",
                granted = uiState.smsPermissionGranted,
            )
            HorizontalDivider(color = Color(0x12FFFFFF))
            OnboardingSummaryRow(
                title = "通知权限",
                granted = uiState.notificationsGranted,
            )
            HorizontalDivider(color = Color(0x12FFFFFF))
            OnboardingSummaryRow(
                title = "锁屏亮屏",
                granted = uiState.fullScreenIntentGranted,
            )
            HorizontalDivider(color = Color(0x12FFFFFF))
            OnboardingSummaryRow(
                title = "交管12123 通知（可选）",
                granted = uiState.notificationListenerGranted,
                optional = true,
            )
        }
        if (!uiState.smsPermissionGranted) {
            OnboardingNotice("尚未授予短信权限，需要先授权才能开启守护。")
            notice?.let { OnboardingNotice(it) }
            OnboardingPrimaryButton(text = "授权短信权限", onClick = onRequestSms)
            OnboardingSecondaryButton(text = "打开系统设置", onClick = onOpenSettings)
        } else {
            if (!uiState.notificationsGranted) {
                Text(
                    text = "通知权限未开启：仍会响铃和震动，但看不到提醒通知，也无法从通知停止。",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberWarning,
                )
            }
            if (!uiState.fullScreenIntentGranted) {
                Text(
                    text = "全屏通知未允许：锁屏提醒将降级为普通高优先级通知。",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberWarning,
                )
            }
            if (!uiState.notificationListenerGranted) {
                Text(
                    text = "交管12123 通知监听未开启：短信提醒不受影响，可稍后在首页开启。",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkTextTertiary,
                )
            }
            notice?.let { OnboardingNotice(it) }
            OnboardingPrimaryButton(text = "完成并开启守护", onClick = onComplete)
            OnboardingTextButton(
                text = if (uiState.guardEnabled) "返回首页" else "暂不开启守护，进入首页",
                onClick = onCompleteLater,
            )
        }
    }
}

@Composable
private fun OnboardingStepCard(
    iconRes: Int,
    eyebrow: String,
    title: String,
    description: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = GlassSurface,
        border = BorderStroke(1.dp, GlassBorder),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Mint.copy(alpha = 0.10f))
                        .border(1.dp, Mint.copy(alpha = 0.18f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (iconRes == R.drawable.ic_brand_logo) {
                        Image(
                            painter = painterResource(id = iconRes),
                            contentDescription = null,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp)),
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = null,
                            tint = MintSoft,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = eyebrow,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                        color = MintSoft.copy(alpha = 0.85f),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = InkTextPrimary,
                    )
                }
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 22.sp,
                color = InkTextSecondary,
            )
            HorizontalDivider(color = Color(0x12FFFFFF))
            content()
        }
    }
}

@Composable
private fun OnboardingCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = GlassSurface,
        border = BorderStroke(1.dp, GlassBorder),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SetupBullet(index: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Mint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = index,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MintSoft,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = InkTextSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun InstructionRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = InkTextSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MintSoft,
        )
    }
}

@Composable
private fun SpecialPermissionRow(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = InkTextPrimary,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = InkTextSecondary,
        )
    }
}

@Composable
private fun OnboardingStatusRow(
    title: String,
    granted: Boolean,
    grantedText: String,
    pendingText: String,
    optional: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = InkTextPrimary,
            modifier = Modifier.weight(1f),
        )
        OnboardingPill(
            text = if (granted) grantedText else pendingText,
            contentColor = when {
                granted -> Mint
                optional -> InkTextSecondary
                else -> Color(0xFFFF9E95)
            },
            containerColor = when {
                granted -> Mint.copy(alpha = 0.10f)
                optional -> Color(0x0DFFFFFF)
                else -> Color(0xFFFF5A4F).copy(alpha = 0.12f)
            },
            borderColor = when {
                granted -> Mint.copy(alpha = 0.24f)
                optional -> Color(0x26FFFFFF)
                else -> Color(0xFFFF5A4F).copy(alpha = 0.28f)
            },
        )
    }
}

@Composable
private fun OnboardingSummaryRow(
    title: String,
    granted: Boolean,
    optional: Boolean = false,
) {
    OnboardingStatusRow(
        title = title,
        granted = granted,
        grantedText = "已开启",
        pendingText = "未开启",
        optional = optional,
    )
}

@Composable
private fun OnboardingPill(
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
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
    }
}

@Composable
private fun OnboardingPrimaryButton(
    text: String,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(OnboardingMintButton, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = MintOn,
        ),
        elevation = null,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun OnboardingSecondaryButton(
    text: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Mint.copy(alpha = 0.28f)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Mint.copy(alpha = 0.06f),
            contentColor = MintSoft,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun OnboardingTextButton(
    text: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MintSoft,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun OnboardingNotice(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = Color(0xFFFF9E95),
    )
}
