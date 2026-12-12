# TypeRemote

用 Android 手机作为蓝牙键盘、触控板和鼠标，支持 PICO、Windows、macOS 等可接收蓝牙 HID 输入的设备。手机端提供横屏字母键盘、带数字区的功能键盘、触控板，以及剪贴板和键盘宏功能。

## 致谢

- jqssun（[android-bt-remote](https://github.com/jqssun/android-bt-remote)）提供了本项目直接使用的跨平台适配版本，包含键鼠适配和直接输入功能。
- Atharok（[BT Remote](https://gitlab.com/Atharok/BtRemote)）是 `android-bt-remote` 的上游项目作者，提供了 Android 蓝牙 HID、键盘和鼠标的基础实现。

## 使用范围

- 手机控制端需要 Android 9 或更高版本，以及设备对蓝牙 HID Device 模式的支持。
- 键盘和鼠标按键通过蓝牙 HID 发送。使用本项目的文字接收功能传送中文、表情或多行段落时，接收设备也需要安装本应用并启用接收。
- PICO、Windows 和 macOS 的实际快捷键表现取决于目标设备与输入转发方式。

## 构建

需要 JDK 21 和 Android SDK 36。Gradle Wrapper 位于仓库根目录。Windows 上建议把工作副本放在纯英文路径下。

Windows PowerShell

```powershell
.\gradlew.bat :app:testDefaultDebugUnitTest :app:assembleDefaultDebug
```

macOS 或 Linux

```sh
./gradlew :app:testDefaultDebugUnitTest :app:assembleDefaultDebug
```

调试 APK 位于 `app/build/outputs/apk/default/debug/`。

## 发布前核对

默认发布版的 Android 应用 ID 为 `io.github.fengxiaochuang.typeremote`。调试包使用 `.debug` 后缀。公开分发前需要配置发布签名。横屏陀螺仪、马达反馈和蓝牙 HID 行为仍需在目标设备实测。

## 许可证

本项目沿用上游的 [GNU GPL v3](LICENSE)。提交历史保留了原项目和上游适配的作者信息。
