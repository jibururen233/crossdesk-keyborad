# crossdesk-keyborad
crossdesk自加功能

CrossDesk Keyboard r5 基于 CrossDesk v1.7.7，改进了 Android 控制端的外接键鼠操作和全屏显示。

- 在远控会话中转发 Android 允许拦截的外接键盘快捷键，支持 Caps Lock。
- 将外接鼠标滚轮转发给远端，远控画面等比固定显示。
- 隐藏会话中的 Android 系统栏和默认操作条。黑边里的设置球由触屏打开。

## 构建 Android 客户端

克隆后初始化 MiniRTC 子模块，再从 Android 工程目录构建。请按构建文档安装 JDK、Android SDK、NDK 和 Xmake。

```sh
git submodule update --init --recursive
cd apps/android
./gradlew :app:assembleDebug
```

Debug APK 位于仓库根目录下的 `apps/android/app/build/outputs/apk/debug/`。需要拦截外接键盘快捷键时，在客户端设置里打开 **CrossDesk 外接键盘快捷键**，然后启用同名 Android 无障碍服务。

[Android 构建文档](apps/android/README.md#构建) · [CrossDesk 上游源码](https://github.com/kunkundi/crossdesk/tree/v1.7.7-20261124) · [GPL-3.0 许可证](LICENSE)
