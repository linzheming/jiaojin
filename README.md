# 挪车提醒（jiaojin）

一款 Android 应用：监听收到的短信以及可选的交管 12123 通知，匹配挪车 / 违停相关关键词后，通过高音量闹钟音、震动、闪光灯、锁屏亮屏闪烁和通知提醒用户及时挪车。

## 功能特性

- **短信关键词匹配**：收到短信后按关键字（忽略大小写）匹配，默认关键词：
  - 未按规定停放
  - 立即驶离
  - 违停
  - 挪车
  - 违法停车
  - 违反规定停放
- **多重提醒方式**：可单独开关闹钟音、震动、闪光灯、锁屏亮屏闪烁，并弹出高优先级提醒通知。
  - 闹钟音：将闹钟音量调到最大并循环播放系统闹钟铃声（停止后恢复原音量）
  - 震动：循环震动
  - 闪光灯：摄像头闪光灯交替闪烁
  - 锁屏亮屏闪烁：锁屏或熄屏时通过全屏通知点亮屏幕并显示红白交替闪烁提醒界面
  - 通知：支持在通知栏直接点击“停止提醒”
- **自动停止**：点击通知或锁屏界面中的“停止提醒”，或屏幕熄灭时自动停止提醒。
- **前台守护服务**：开启守护后通过前台服务保活，开机后自动恢复守护。
- **多重短信监听**：
  1. `SMS_RECEIVED` 高优先级清单广播（`SmsReceiver`）；
  2. 具备 `READ_SMS` 权限时，在 `GuardService` 中注册 `ContentObserver` 监听收件箱作为兜底；
  3. 守护服务每 2 秒轮询一次收件箱并持久化已读基线，覆盖系统不发送 `ContentObserver` 通知或服务重启的场景。
- **可选交管12123 通知通道**：授予系统“通知使用权”后，通过 `CarNotificationListenerService` 读取交管12123（`com.tmri.app.main`）通知，复用同一套关键词匹配与守护服务；通知与短信共用 10 秒签名时间去重，重复通知不会反复提醒。后续可在服务内的 `TARGET_APPS` 中扩展其他应用。
- **自定义设置**：可增删关键词、开关提醒方式，设置通过 DataStore 持久化。

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `RECEIVE_SMS` | 接收短信广播 |
| `READ_SMS` | 读取收件箱作为短信监听兜底 |
| `POST_NOTIFICATIONS` | 显示守护通知与提醒通知（Android 13+） |
| `USE_FULL_SCREEN_INTENT` | 锁屏 / 熄屏时通过全屏通知亮屏并显示闪烁提醒界面（Android 14+ 需用户允许） |
| `VIBRATE` | 震动提醒 |
| `WAKE_LOCK` | 提醒时保持播放 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | 前台守护服务 |
| `RECEIVE_BOOT_COMPLETED` | 开机后恢复守护服务 |
| 通知使用权（系统特殊访问，可选） | 读取交管12123 通知作为补充提醒通道；不开启时仅使用短信通道 |

## 使用步骤

1. 首次打开应用会进入启动引导页，按步骤完成短信 / 通知授权、锁屏亮屏、（可选）交管12123 通知监听、后台运行与小米特殊权限设置；完成后会自动开启守护。
2. 按需增删关键词，选择提醒方式。
3. 如跳过引导，可点击开启守护，系统通知栏会出现常驻的“挪车提醒守护中”通知；也可在首页权限卡片中“重新运行启动引导”。
4. 收到包含关键词的短信，或（已开启通知监听时）交管12123 通知后会触发提醒。
5. 小米 / HyperOS 设备请点击应用内“后台运行”入口，在“应用信息”中开启自启动，并将省电策略设为“无限制”，否则后台进程可能被系统冻结导致广播被拦截或回调延迟；还需在小米权限管理的“其他权限”中允许“通知类短信”，否则交警、银行等通知类短信的到达广播会被系统拦截。锁屏闪烁提醒还需允许“后台弹出界面”和“锁屏显示”（Android 14+ 同时允许“全屏通知”）。

## 一键安装与自动授权（ADB）

普通 APK 安装时，系统不允许应用自动授予运行时权限或小米特殊权限（`RECEIVE_SMS` / `READ_SMS` / `POST_NOTIFICATIONS`、自启动、通知类短信、锁屏显示、后台弹出界面、全屏通知等），需要设备所有者、ADB 或系统权限。使用 ADB 首次安装时可以一次性自动配置：

```bash
# 先构建 Debug APK（或传入现成 APK 路径）
./gradlew :app:assembleDebug
bash scripts/setup-device.sh
# 指定 APK 路径
bash scripts/setup-device.sh /path/to/app-release.apk
```

脚本会执行 `adb install -r -g`，并自动授予运行时权限、尝试开启交管12123 通知监听（`cmd notification allow_listener`，系统不支持时可在应用引导页手动开启）、放行全屏通知与小米专用 AppOps（`10008` 自启动、`10018` 通知类短信、`10020` 锁屏显示、`10021` 后台弹出界面）。小米 / HyperOS 的“省电策略 = 无限制”没有开放命令行接口，脚本结束后按提示在“应用信息 → 省电策略”中手动选择一次即可。

以上权限在覆盖安装 / 升级时会保留，无需重复设置；卸载重装后需要重新运行脚本或手动授权。

## 构建与运行

项目要求：JDK 11+，Android SDK 37（`compileSdk/targetSdk 37`，`minSdk 24`）。

```bash
# 编译 Debug APK
./gradlew :app:assembleDebug

# 运行单元测试
./gradlew :app:testDebugUnitTest

# Windows 下可使用
./gradlew.bat :app:assembleDebug
```

真机安装：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

卸载后重新安装会清除动态授予的短信权限和小米特殊权限，建议使用上面的 `scripts/setup-device.sh` 重新配置；仅覆盖安装 APK 时权限会保留。也可手动执行：

```bash
adb shell pm grant com.example.myapplication android.permission.READ_SMS
```

## 项目结构

```
app/src/main/java/com/example/myapplication/
├── MainActivity.kt              # 入口 Activity
├── service/
│   ├── GuardService.kt          # 前台守护服务、提醒协调、ContentObserver 兜底监听
│   └── BootReceiver.kt          # 开机恢复守护服务
├── sms/
│   ├── SmsReceiver.kt           # SMS_RECEIVED 广播接收器
│   └── KeywordMatcher.kt        # 关键词匹配逻辑
├── alert/
│   ├── AlarmPlayer.kt           # 闹钟音与震动
│   ├── FlashPlayer.kt           # 闪光灯闪烁
│   ├── ScreenFlashActivity.kt   # 锁屏亮屏闪烁界面
│   ├── AlertModes.kt            # 提醒方式开关
│   ├── AlertDeduplicator.kt     # 消息签名 + 时间窗口去重
│   └── AlertStatus.kt           # 提醒状态
├── notification/
│   ├── AlertNotifier.kt               # 通知渠道与通知构建
│   └── CarNotificationListenerService.kt  # 可选交管12123 通知监听通道
├── data/
│   └── SettingsStore.kt         # DataStore 设置持久化
└── ui/                          # Compose 首页、启动引导页、ViewModel 与深色主题
```

## 真机测试

在设备上模拟一条挪车短信：

```bash
adb shell appops set com.android.shell WRITE_SMS allow
adb shell content insert --uri content://sms/inbox --user 0 \
  --bind address:s:+8613800138009 --bind body:s:立即驶离 \
  --bind date:l:$(date +%s%3N) --bind read:i:0 --bind type:i:1
adb shell appops set com.android.shell WRITE_SMS ignore
```

测试完成后请删除插入的模拟短信，避免污染真实收件箱。

开启交管12123 通知监听（可选）也可使用命令行：

```bash
adb shell cmd notification allow_listener \
  com.example.myapplication/com.example.myapplication.notification.CarNotificationListenerService
```

## 相关文档

- [TROUBLESHOOTING.md](TROUBLESHOOTING.md)：小米 HyperOS 真机调试中的问题排查记录
- [AGENTS.md](AGENTS.md)：项目约定与实现约束
