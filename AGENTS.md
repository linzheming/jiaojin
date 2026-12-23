# AGENTS.md

## 项目概览

- Android 应用：挪车提醒（包名 `com.example.myapplication`）。
- 技术栈：Kotlin、Jetpack Compose、Material3、DataStore Preferences、Coroutines。
- 功能：监听收到的短信及可选的交管 12123 通知，匹配挪车/违停相关关键词后，通过闹钟音、震动、闪光灯和通知提醒用户。
- 已遇到的问题与排查记录见 `TROUBLESHOOTING.md`。

## 构建与测试

```bash
# 编译 Debug APK
./gradlew :app:assembleDebug

# 运行单元测试
./gradlew :app:testDebugUnitTest

# 常用构建检查
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

- 环境：AGP `9.5.0`，Kotlin `2.2.10`，`minSdk 24`，`compileSdk/targetSdk 37`。
- Windows 下如 Git Bash 的 `./gradlew` 不可用，可用 `./gradlew.bat`。
- 真机安装：`adb install -r app/build/outputs/apk/debug/app-debug.apk`；首次安装可用 `bash scripts/setup-device.sh` 自动安装并配置运行时权限、交管12123 通知监听（系统支持时）、全屏通知与小米专用 AppOps（省电策略仍需手动设为“无限制”）。
- 重装会清除动态授予的 `READ_SMS` 权限，需要重新在应用内授权或 `adb shell pm grant com.example.myapplication android.permission.READ_SMS`。

## 代码结构

- `service/GuardService.kt`：前台保活服务、提醒状态协调、屏幕亮灭时停止提醒、`ContentObserver` 短信兜底监听。
- `sms/SmsReceiver.kt`：`SMS_RECEIVED` 广播接收器，解析短信并唤起 `GuardService`。
- `sms/KeywordMatcher.kt`：关键词匹配逻辑。
- `notification/CarNotificationListenerService.kt`：可选的 `NotificationListenerService` 通道，目前仅监听交管12123（`com.tmri.app.main`），后续扩展多应用时在 `TARGET_APPS` 中补充包名与显示名称。
- `alert/`：`AlarmPlayer`、`FlashPlayer`、`AlertStatus`、`AlertModes`、`AlertDeduplicator`。
- `notification/AlertNotifier.kt`：通知渠道与通知构建。
- `data/SettingsStore.kt`：DataStore 设置持久化。
- `ui/`：Compose 首页、启动引导页（`OnboardingScreen.kt`）、ViewModel 与深色主题。
- `service/BootReceiver.kt`：开机后恢复守护服务。

## 重要实现约束

- 短信监听采用多路径：
  1. `SMS_RECEIVED` 高优先级清单广播（`SmsReceiver`）。
  2. `GuardService` 在具备 `READ_SMS` 时注册 `ContentObserver` 监听 `Telephony.Sms.CONTENT_URI` 兜底。
  3. `GuardService` 每 2 秒轮询收件箱并持久化 `_id`/`date` 基线（`guard_state` SharedPreferences），覆盖系统不派发 `ContentObserver` 通知与服务重启后补检；显式停止守护时清空基线。
- 短信权限同时依赖 `RECEIVE_SMS` 和 `READ_SMS`，修改权限逻辑时需同步更新 `HomeViewModel`、`HomeScreen`、`OnboardingScreen` 与 `AndroidManifest.xml`。
- 通知监听通道为可选权限，状态通过 `NotificationManagerCompat.getEnabledListenerPackages` 判断，需同步 `HomeViewModel`、`HomeScreen`（“交管12123 通知（可选）”行）与 `OnboardingScreen`（可选引导步骤）；监听服务需跳过 `FLAG_GROUP_SUMMARY`，合并 `EXTRA_TITLE`/`EXTRA_TEXT`/`EXTRA_BIG_TEXT`/`EXTRA_SUB_TEXT` 后复用 `matchKeywords` 与 `GuardService.ACTION_TRIGGER_ALERT`，启动守护失败时走 `AlertNotifier.notifyFallback`。
- 通知与短信提醒均使用 `AlertDeduplicator`（各自实例）做 10 秒“消息签名 + 时间窗口”去重（通知签名为 `包名|标题|正文`，短信签名为 `发件人|正文`）；修改去重逻辑时保持单元测试 `AlertDeduplicatorTest` 通过。
- 首次启动引导完成状态持久化为 `onboarding_completed`（旧版本已有 `guard_enabled=true` 时视为已完成）；引导步骤与首页权限入口需保持同步，首页可重新运行引导。
- 小米/HyperOS 上需要自启动并设置“省电策略 = 无限制”，否则后台进程可能被 Greezer 冻结，导致短信广播被拦截、`ContentObserver` 回调延迟到打开 App 后才执行。
- 小米/HyperOS 上通知类号码（如交警、银行短号）的 `SMS_RECEIVED` 广播会被 `MIUIOP(10018)`（“其他权限 → 通知类短信”）拦截，AppOps 为 `ignore` 时系统日志会出现 `MIUILOG- Sms Filter packageName : ...`；需引导用户允许“通知类短信”，并保留收件箱轮询兜底。
- 锁屏亮屏闪烁依赖 `USE_FULL_SCREEN_INTENT` 全屏通知；小米/HyperOS 还需允许“后台弹出界面”（`MIUIOP 10021`）和“锁屏显示”（`MIUIOP 10020`），否则会点亮屏幕但被锁屏覆盖或 Activity 启动被拒绝。
- 兜底监听通过收件箱 `_id` 和 `date` 记录基线，新增检测条件为 `_id > ? OR date > ?`，避免删除短信后 `_id` 复用造成漏检；修改查询逻辑时注意保留该行为。
- `GuardService` 使用 `foregroundServiceType="specialUse"`，通知 ID 约定：`1001` 守护常驻通知、`1002` 提醒通知、`1003` 降级通知。
- 不要在正式代码中保留临时 `Log.e` 等调试日志；MIUI 对三方应用 `Log.d` 有抑制。
- 设置项默认值、关键词匹配与提醒开关集中在 `SettingsStore` / `HomeViewModel`，UI 改动后需验证守护服务恢复逻辑。

## 真机测试注意

- 模拟短信需临时授予 shell 写短信 AppOps：
  ```bash
  adb shell appops set com.android.shell WRITE_SMS allow
  adb shell content insert --uri content://sms/inbox --user 0 \
    --bind address:s:+8613800138009 --bind body:s:立即驶离 \
    --bind date:l:$(date +%s%3N) --bind read:i:0 --bind type:i:1
  adb shell appops set com.android.shell WRITE_SMS ignore
  ```
- 测试后删除插入的收件箱记录，避免污染用户真实短信。验证后台提醒时保持 App 在后台，勿手动打开 App。

## Git 约定

- 主分支为 `master`。
- 不主动提交或推送代码，除非用户明确要求。
- 修改前先查看 `git status`，避免覆盖已有未提交改动。
