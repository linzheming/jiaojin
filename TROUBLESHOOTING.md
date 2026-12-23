# 问题排查记录

本文档记录“挪车提醒”在开发与小米 HyperOS 真机测试中遇到的主要问题、根因、处理方式和验证结果。

## 环境信息

- 应用包名：`com.example.myapplication`
- 技术栈：Kotlin + Jetpack Compose + Material3 + DataStore
- 测试设备：小米 HyperOS 真机（设备号 `25060RK16C`）
- 关键权限：`RECEIVE_SMS`、`READ_SMS`、`POST_NOTIFICATIONS`
- 核心服务：`GuardService`（`foregroundServiceType="specialUse"`）

## 问题总览

| 问题 | 根因 | 处理结果 |
| --- | --- | --- |
| 修改 UI 后短信监控“失效” | 小米 HyperOS Greezer 拦截后台 `SMS_RECEIVED` 广播 | 增加后台运行设置入口，并补充 `READ_SMS` + `ContentObserver` 兜底 |
| 真机安装失败 | 新旧 APK 调试签名不一致 | 卸载旧版后重新安装，旧测试数据清空 |
| 模拟发送短信无反应 | shell 的 `WRITE_SMS` AppOps 为 `ignore` | 临时改为 `allow`，测试后恢复 `ignore` |
| `ContentObserver` 收不到通知 | 只监听 `content://sms/inbox`，系统通知发在 `content://sms` | 改为监听 `Telephony.Sms.CONTENT_URI` 并开启子 URI 通知 |
| 重装后兜底监听不工作 | 重装清除了 `READ_SMS` 运行时权限 | 重新授权并重启守护服务 |
| 删除测试短信后后续短信漏检 | 新短信复用了被删除记录的 `_id`，仅比较 `_id` 会漏掉 | 同时记录并比较 `_id` 和 `date` |
| 收到短信要手动打开 App 才报警 | MIUI Greezer 冻结后台进程，导致广播被拦截、`ContentObserver` 回调挂起 | 将“省电策略”设为“无限制”，并验证后台可立即报警 |
| 双卡是否都能监控 | 广播接收器未按 SIM 卡过滤 | 任一张启用的 SIM 卡收到短信都可触发，但受系统后台策略影响 |
| 调试日志在真机看不到 | MIUI 抑制三方应用 `Log.d` | 排查时临时使用 `Log.e`，最终代码已移除临时日志 |
| 锁屏闪烁只亮屏不显示界面 | MIUI 拦截全屏通知启动 Activity 及锁屏显示 | 允许全屏通知、`MIUIOP 10021`（后台弹出界面）和 `MIUIOP 10020`（锁屏显示）后正常 |
| 交警通知类短信不提醒 | `MIUIOP 10018`（通知类短信）默认 `ignore`，MIUI 拦截该短号的 `SMS_RECEIVED` 广播；真实短信写入时系统未派发 `ContentObserver` 通知；服务重启又会重置收件箱基线 | 增加持久化基线 + 2 秒收件箱轮询兜底，并引导允许“其他权限 → 通知类短信” |

## 详细记录

### 1. 修改 UI 后短信监控“失效”

**现象**

修改并提交深色仪表盘 UI 后，用户发送含“立即驶离”等关键词的短信没有触发提醒，怀疑是 UI 改动破坏了监控逻辑。

**排查**

- 最近提交 `c87dc93` 只修改了 `MainActivity.kt`、`HomeScreen.kt`、主题文件和图标，没有改动 `SmsReceiver`、`GuardService`、`SettingsStore`、`AndroidManifest.xml`。
- 短信权限已授予，`GuardService` 正在运行，应用在前台时监控链路正常。
- 系统日志显示短信已到达设备，但本应用接收器被跳过：

```text
SKIPPED #1: com.example.myapplication.sms.SmsReceiver
  reason: Greezer Denial

W/BroadcastQueue: Greezer Denial: sending Intent {
  act=android.provider.Telephony.SMS_RECEIVED ...
  cmp=com.example.myapplication/.sms.SmsReceiver
} ... need cached broadcast
```

- 应用退到后台约 3 秒后被标记为可冻结状态，并出现：

```text
GreezeStatsDataCollector: recordFrozen: uid=10411
```

**根因**

不是 UI 代码回归，而是小米 HyperOS 的后台冻结机制（Greezer）拦截了发给后台应用的 `SMS_RECEIVED` 广播。重装或更新 APK 后，小米的自启动/省电策略通常会恢复默认限制。

**处理**

- 在应用权限卡片新增“后台运行”入口，提示开启自启动、将省电策略设为“无限制”，并跳转系统应用信息页（可直接操作自启动与省电策略）。
- 为防止广播路径不可靠，增加 `READ_SMS` 权限与 `GuardService` 内的 `ContentObserver` 短信监听兜底。
- 在真机上确认自启动开启。

**后续发现**

仅靠自启动和前台服务仍可能被系统判定为后台空闲，因此后续进一步引入了 `ContentObserver` 兜底，并最终要求“省电策略 = 无限制”。

---

### 2. 真机安装失败：APK 签名不一致

**现象**

构建新 APK 后覆盖安装到真机失败。

**根因**

设备上已安装版本使用另一份调试签名，与当前本机构建的调试签名不一致。

**处理**

- 卸载旧版应用后重新安装新 APK。
- 旧版本地数据（关键字、设置等）被清空，需要重新授权短信/通知权限并重新开启守护。

**注意**

重装会撤销动态申请的 `READ_SMS` 权限，也会重置部分小米后台策略。

---

### 3. 模拟发送短信没有触发提醒

**现象**

通过 `adb shell content insert` 向收件箱插入测试短信，应用没有收到/处理该短信。

**根因**

MIUI 默认将 shell 的 `WRITE_SMS` AppOps 设置为 `ignore`，插入操作静默失败，收件箱没有产生新记录。

**处理**

测试前临时放行 shell 写短信权限，测试后恢复：

```bash
adb shell appops set com.android.shell WRITE_SMS allow
adb shell content insert --uri content://sms/inbox --user 0 \
  --bind address:s:+8613800138009 \
  --bind body:s:立即驶离 \
  --bind date:l:$(date +%s%3N) \
  --bind read:i:0 \
  --bind type:i:1
# 测试完成后
adb shell appops set com.android.shell WRITE_SMS ignore
```

**注意**

测试后应删除插入的测试短信，避免污染用户真实收件箱。

---

### 4. `ContentObserver` 收不到新短信回调

**现象**

短信已插入收件箱，但 `GuardService` 中注册的 `ContentObserver` 没有触发 `onChange`。

**根因**

最初只在 `content://sms/inbox` 上注册观察者，而短信提供者在 `content://sms` 上发送变更通知。

**处理**

改为监听 `Telephony.Sms.CONTENT_URI`，并开启子 URI 通知：

```kotlin
contentResolver.registerContentObserver(
    Telephony.Sms.CONTENT_URI,
    true,
    observer,
)
```

**结果**

模拟插入短信后 `onChange` 正常触发，1 秒内匹配关键词并展示提醒通知（`id=1002`）。

---

### 5. 重装后兜底监听失效

**现象**

重新安装 APK 后，模拟短信不再触发兜底监听。

**根因**

重装清除了运行时权限 `READ_SMS`，`GuardService.startSmsObserver()` 因权限不足直接返回。

**处理**

- 重新授予 `READ_SMS`。
- 重启守护服务，使 `ContentObserver` 重新注册并初始化收件箱基线。

**常用命令**

```bash
adb shell pm grant com.example.myapplication android.permission.READ_SMS
```

---

### 6. 删除测试短信后后续短信漏检（`_id` 复用）

**现象**

删除测试短信后，新插入的短信未被识别为新短信。

**根因**

SQLite 删除了最新记录后，新插入的短信复用了相同的 `_id`（例如 `2471`），而兜底逻辑仅通过 `_id > lastSeenSmsId` 判断新短信。

**处理**

- 同时记录最新的 `_id` 和 `date` 作为基线。
- 查询条件改为：

```sql
_id > ? OR date > ?
```

- 基线更新时同时取 `max(_id)` 和 `max(date)`。
- 保留与广播路径的 3 秒签名去重，避免双路径重复触发提醒。

**验证**

删除测试短信后再次模拟“立即驶离”，成功触发通知 `id=1002`，守护通知 `id=1001` 保持不变。

---

### 7. 收到短信后需手动打开 App 才报警

**现象**

短信已到达设备且已写入收件箱，但后台状态下没有立即报警；手动打开 App 后才开始响铃/闪光。

**排查证据**

- 收件箱存在真实短信记录，说明短信已到达。
- 系统日志显示广播在后台仍被拦截：

```text
Greezer Denial: sending Intent { act=android.provider.Telephony.SMS_RECEIVED ... }
... need cached broadcast
```

- 尽管 `GuardService` 是前台服务（进程 `isForeground=true`、`curProcState=4`），MIUI SmartPower 仍将应用判定为后台空闲并冻结：

```text
SmartPower: ... background->idle(3012ms) ... adj=50
GreezeStatsDataCollector: recordFrozen: uid=10412 force false
```

- 进程被冻结后，`ContentObserver` 的 Binder 回调也无法执行；直到用户打开 App，MIUI 解冻进程，回调才补跑，查询到新短信并触发提醒。
- 设备虽已在 `deviceidle whitelist` 中，但仍会被冻结；需要在小米省电策略中显式加入无限制列表。

**处理**

在系统“应用信息 → 省电策略”中设置为 **无限制**（自启动保持开启）。设置后系统日志出现：

```text
SmartPower.PowerPolicy: Powerkeeper configure ChangedNoRestrictAppsList add: com.example.myapplication
```

**验证**

保持 App 在后台、不打开 App，模拟插入含“立即驶离”的短信，3 秒内触发提醒通知 `id=1002` 与闪光灯；日志中不再出现该 uid 的 `recordFrozen`。

---

### 8. 双卡短信监控

**结论**

短信接收器使用系统级 `SMS_RECEIVED` 广播并通过 `Telephony.Sms.Intents.getMessagesFromIntent()` 解析，没有按 SIM 卡过滤。因此双卡中任意一张已启用且收到短信的卡，只要短信内容命中关键词，都可以触发提醒。

**注意**

- 关闭或无信号的 SIM 卡自然收不到短信。
- 双卡场景同样受小米后台冻结策略影响，需要保证自启动开启、省电策略为无限制。

---

### 9. 调试日志在真机不可见

**现象**

排查时添加的 `Log.d` 在 MIUI 真机 logcat 中没有输出。

**根因**

MIUI 对第三方应用的 `Log.d` 有抑制。

**处理**

- 排查阶段临时使用 `Log.e` 输出关键状态。
- 问题定位后已移除所有临时日志，正式代码不保留调试输出。

---

### 10. 锁屏亮屏闪烁只亮屏、不显示闪烁界面

**现象**

熄屏状态下收到关键词短信后，提醒通知 `id=1002` 能触发，设备也会被点亮，但锁屏界面保持不变，没有显示 `ScreenFlashActivity` 红白闪烁界面。

**排查证据**

- 通知记录最初出现 `FSI_REQUESTED_BUT_DENIED`，`USE_FULL_SCREEN_INTENT` 的 UID AppOps 为 `ignore`。
- 放行全屏通知后，日志出现 MIUI 权限拦截：

```text
MIUILOG- Permission Denied Activity : PendingIntent{... startActivity} pkg : com.example.myapplication
```

- 应用 AppOps 中 `MIUIOP(10021)`（后台弹出界面）的 `rejectTime` 与全屏通知触发时间一致。
- 放行 `10021` 后屏幕可以点亮、`ScreenFlashActivity` 也被拉起，但锁屏仍覆盖在上方：

```text
mCurrentFocus=Window{... NotificationShade}
MIUILOG- Show when locked PermissionDenied pkg : com.example.myapplication
```

- 再放行 `MIUIOP(10020)`（锁屏显示）后，锁屏上正常显示闪烁界面：

```text
mCurrentFocus=Window{... com.example.myapplication/com.example.myapplication.alert.ScreenFlashActivity}
mWakefulness=Awake
```

**处理**

- Android 14+ 需允许应用使用全屏通知（应用内“锁屏亮屏”权限项可跳转系统设置）。
- 小米 / HyperOS 还需在小米权限管理中允许“后台弹出界面”和“锁屏显示”，应用权限卡片已提供“打开小米权限管理”入口。

命令行排查时可临时授予：

```bash
adb shell appops set --uid com.example.myapplication USE_FULL_SCREEN_INTENT allow
adb shell appops set com.example.myapplication 10021 allow
adb shell appops set com.example.myapplication 10020 allow
```

**验证**

真机熄屏并显示锁屏时插入含“立即驶离”的短信，设备自动亮屏并显示红白交替闪烁提醒界面，点击“停止提醒”后通知 `id=1002` 被清除。

---

### 11. 交警通知类短信不提醒

**现象**

2026-12-23 09:00 收到交警短信（发件人 `121233501`，内容含“未按规定停放”“立即驶离”），收件箱已有记录且守卫服务在后台运行，但没有提醒，也无提醒通知。

**排查证据**

- 收件箱记录存在（`_id=2480`、`date=1797987603907`），关键词可匹配，说明短信已到达设备。
- `GuardService` 在 08:51 启动并保持存活，进程未被 Greezer 冻结，09:00 时屏幕为点亮状态。
- 09:00:04 系统日志出现 MIUI 的短信过滤记录：

```text
BroadcastQueueInjector: MIUILOG- Sms Filter packageName : com.example.myapplication uid 10412
```

- 设备 AppOps 中 `MIUIOP(10018)`（`OP_READ_NOTIFICATION_SMS`，对应小米权限管理“其他权限 → 通知类短信”）为 `ignore`；`121233501`、`10086` 被判为通知类号码，广播被系统跳过，`SmsReceiver` 没有执行。
- 09:37 用 `content insert` 模拟普通号码短信验证时，`ContentObserver` 兜底 0.7 秒内触发；但两台真实通知类短信均未产生对应的 `content://sms` 观察者通知日志，且 09:01 服务重启时又把基线重置到最新记录，漏掉的短信被永久掩盖。

**根因**

1. 小米/HyperOS 对通知类号码的 `SMS_RECEIVED` 广播增加了 `MIUIOP(10018)` 过滤，默认 `ignore` 时三方应用收不到广播。
2. 该 ROM 上真实短信写入收件箱时未稳定派发 `ContentObserver` 通知，仅靠观察者兜底不足。
3. 服务重建时直接将基线重置为收件箱最新记录，重启期间的短信会被跳过。

**处理**

- 应用内小米权限提示增加“其他权限 → 通知类短信”，点击“打开小米权限管理”进入后手动允许；命令行可临时验证：

```bash
adb shell appops set com.example.myapplication 10018 allow
```

- `GuardService` 将 `_id`/`date` 基线持久化到 `guard_state` SharedPreferences：显式停止守护时清空基线，服务重启/进程重建后继续从旧基线补检。
- `GuardService` 增加每 2 秒一次的收件箱轮询兜底，与 `ContentObserver`、广播路径共用 10 秒签名去重。

**验证**

真机后台状态下模拟普通短信，轮询与观察者路径均可触发提醒；重启服务后仍能从持久化基线恢复。通知类短号的广播放行需用户允许“通知类短信”或在小米权限管理中确认该项为允许。

---

## 真机验证清单

1. 安装 APK 后确认已授予 `RECEIVE_SMS`、`READ_SMS`、`POST_NOTIFICATIONS`。
2. 在系统设置中开启自启动，将省电策略设为“无限制”。
3. 锁屏闪烁提醒需允许全屏通知；小米 / HyperOS 还要允许“其他权限 → 通知类短信”“后台弹出界面”和“锁屏显示”。
4. 打开应用并启动守护，确认常驻通知 `id=1001` 存在。
5. 将应用切到后台，模拟或真实发送含关键词短信。
6. 确认提醒通知 `id=1002` 出现、响铃/震动/闪光正常，且无需打开 App；熄屏锁屏时能自动亮屏并显示闪烁界面。
7. 测试后停止提醒，删除测试短信，恢复 shell 的 `WRITE_SMS` AppOps 为 `ignore`。

## 关键日志关键字

```text
Greezer Denial
need cached broadcast
recordFrozen
background->idle
ChangedNoRestrictAppsList
CameraService: Torch for camera id 0
FSI_REQUESTED_BUT_DENIED
Permission Denied Activity
Show when locked PermissionDenied
MIUIOP(10020)
MIUIOP(10021)
```

## 经验总结

- 小米 HyperOS 上“前台服务运行中”不等于不会被冻结；依赖后台广播或 `ContentObserver` 的功能必须同时处理省电策略。
- `ContentObserver` 应监听 `Telephony.Sms.CONTENT_URI`，不要只监听 `/inbox`。
- 检测新短信不能只依赖 `_id`，还要结合 `date`，避免删除记录后 `_id` 复用。
- 重装 APK 后要重新检查动态权限和小米后台策略。
- 真机模拟短信需要临时放行 shell `WRITE_SMS`，测试后必须还原并清理数据。
