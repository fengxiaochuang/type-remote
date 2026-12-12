# TypeRemote

把 Android 手机变成蓝牙键盘、触控板和鼠标。配对后即可控制支持标准蓝牙 HID 输入的设备，例如 Windows 电脑、macOS 和 PICO 头显。基础键鼠操作由目标设备原生接收，配对和输入都通过蓝牙完成。

**[下载 TypeRemote 正式版 APK](https://github.com/fengxiaochuang/type-remote/releases/latest)**

## 主要功能

- **横屏键盘和触控板**。双拇指字母布局，带数字区的功能键盘，以及指针、左右中键和滚轮操作。
- **一台手机切换多台设备**。将手机与常用设备配对后，可以在应用里选择本次要连接的设备。
- **文字发送与剪贴板历史**。能映射成按键的文字直接通过键盘输入。中文、表情和多行文本通过蓝牙发到目标端的剪贴板，再触发粘贴。
- **键盘宏**。录制 TypeRemote 键盘上的按键序列，适合重复填写固定表单。宏加密保存在手机本地。
- **蓝牙直连**。键鼠与文字传输无需 Wi-Fi，正式安装包未申请 `INTERNET` 权限。

## 开始使用

1. 在支持蓝牙 HID Device 模式的 Android 9 或更新版本手机上安装 APK。
2. 将手机与目标设备配对，在 TypeRemote 中选择目标设备并连接。
3. 在目标设备打开任意文本框，试打几个字符，再测试指针移动和滚轮。

目标设备使用系统自带的蓝牙键鼠支持即可接收基础输入。发送中文、表情或多行文字时，Android 和 PICO 目标端需要安装 TypeRemote 并开启「设置 → 接收文字」。Windows 使用独立接收器，详见 [Windows 兼容与连接说明](docs/windows.md)。快捷键效果取决于目标系统、前台应用及输入转发方式。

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

## 致谢

- jqssun（[android-bt-remote](https://github.com/jqssun/android-bt-remote)）提供了本项目直接使用的跨平台适配版本，包含键鼠适配和直接输入功能。
- Atharok（[BT Remote](https://gitlab.com/Atharok/BtRemote)）是 `android-bt-remote` 的上游项目作者，提供了 Android 蓝牙 HID、键盘和鼠标的基础实现。
