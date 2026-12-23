#!/usr/bin/env bash
set -euo pipefail

PACKAGE="com.example.myapplication"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
APK="${1:-$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk}"

if ! command -v adb >/dev/null 2>&1; then
  echo "未找到 adb，请先安装 Android SDK Platform-Tools 并加入 PATH。" >&2
  exit 1
fi

if [ ! -f "$APK" ]; then
  echo "APK 不存在：$APK" >&2
  echo "请先构建：./gradlew :app:assembleDebug" >&2
  exit 1
fi

if [ "$(adb get-state 2>/dev/null || true)" != "device" ]; then
  echo "未检测到已连接且已授权的 Android 设备，请先运行 adb devices 检查。" >&2
  exit 1
fi

echo "==> 安装 APK：$APK"
adb install -r -g "$APK"

echo "==> 授予运行时权限"
adb shell pm grant "$PACKAGE" android.permission.RECEIVE_SMS
adb shell pm grant "$PACKAGE" android.permission.READ_SMS
adb shell pm grant "$PACKAGE" android.permission.POST_NOTIFICATIONS 2>/dev/null || true

echo "==> 配置交管12123 通知监听（可选通道）"
adb shell cmd notification allow_listener \
  "$PACKAGE/$PACKAGE.notification.CarNotificationListenerService" 2>/dev/null || true

echo "==> 配置全屏通知与小米权限"
adb shell appops set --uid "$PACKAGE" USE_FULL_SCREEN_INTENT allow 2>/dev/null || true
# 小米 / HyperOS AppOps：10008 自启动，10018 通知类短信，10020 锁屏显示，10021 后台弹出界面
for op in 10008 10018 10020 10021; do
  adb shell appops set "$PACKAGE" "$op" allow 2>/dev/null || true
done
adb shell dumpsys deviceidle whitelist +"$PACKAGE" >/dev/null 2>&1 || true

echo
echo "==> 当前授权状态"
for op in USE_FULL_SCREEN_INTENT 10008 10018 10020 10021; do
  adb shell "cmd appops get $PACKAGE $op 2>/dev/null" | head -n 1 || true
done
adb shell "dumpsys package $PACKAGE | grep -E '(RECEIVE_SMS|READ_SMS|POST_NOTIFICATIONS): granted=true'" || true
echo
echo "已自动完成：安装、运行时权限、交管12123 通知监听（如系统支持）、全屏通知、自启动、通知类短信、锁屏显示、后台弹出界面。"
echo "小米 / HyperOS 还差最后一步（系统未开放命令行写入）："
echo "  请在手机“应用信息 → 省电策略”中选择“无限制”。"
echo "可执行以下命令直接打开应用信息页："
echo "  adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:$PACKAGE"
echo "覆盖安装 / 升级会保留以上权限；卸载重装后需重新运行本脚本。"
