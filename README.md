# 屏滤 · ScreenFilter

**无需shizuku、root，靠手机原生应用运行，摆脱封号焦虑**

**把屏幕调成你喜欢的样子。**

夜里读字，想让白底柔和一点。看电影，想让暗部多留一点细节。屏滤把这些调整放在同一个地方。选一个预设，长按预览看原图，松手看效果。调到满意，保存下来，下次一键开启。

**Android 8.0+**　·　**免费开源**　·　**无广告**　·　**无需联网**

[下载 Android 安装包](https://github.com/acjb67/ScreenFilter/releases/latest)　·　[使用说明](#第一次使用)　·　[反馈问题](https://github.com/acjb67/ScreenFilter/issues)

<p align="center">
  <img src="docs/images/home-light35.png" width="30%" alt="首页，查看当前预设并开启滤镜">
  <img src="docs/images/editor-light35.png" width="30%" alt="编辑页，预览和调整色彩">
  <img src="docs/images/settings-dark35.png" width="30%" alt="深色模式下的运行设置">
</p>

## 从一个预设开始

- **想让画面更鲜活**　试试「鲜明」，再微调饱和度与对比度。
- **喜欢复古色彩**　从「胶片」开始，调一点色温和颗粒。
- **想保留自己的风格**　导入一到三张常看的图片作预览，在 33 项参数中按需调整，保存为个人预设。

内置原色、鲜明、夜战、电影、冷调、胶片、超清、黑白和反转共 9 个预设。所有功能都可以免费使用。

## 第一次使用

1. 从 [Releases](https://github.com/acjb67/ScreenFilter/releases/latest) 下载 APK 并安装。打开「编辑」，选择一个预设。默认「原色」不会改变画面。
2. 在首页右上角打开「更多 → 运行设置」，按需选择模式。竖屏使用时可关闭「启动滤镜时自动横屏」。
3. 点「开启滤镜」，按系统提示授予悬浮窗和通知权限。实时模式还需确认屏幕共享，系统支持时优先选择单个应用。
4. 在首页或常驻通知中停止滤镜。使用支付、授权等敏感页面前，建议先停止滤镜。

| 模式 | 适合的场景 | 工作方式 |
| --- | --- | --- |
| 实时滤镜 | 调整暗部、饱和度、锐度等 | 使用 Android 屏幕共享和 OpenGL ES 在本机处理画面，功耗与延迟受设备影响 |
| 色彩叠加 | 压低亮度、调整冷暖色调 | 使用半透明悬浮层，无需屏幕共享，只能近似实现部分效果 |

## 隐私与兼容性

应用不申请网络权限。实时画面在本机处理，不保存录屏。自选预览图会复制到应用私有目录。前台服务运行时会显示状态通知，方便随时停止。

受系统保护的内容可能显示黑屏，部分应用会隐藏悬浮窗。遇到重影或画面重复时，请停止共享，改用单应用共享或色彩叠加。自动帧率受设备刷新率、系统采集能力和省电策略限制。应用内的 HDR 调整是 SDR 画面效果。

## 本地构建

使用 JDK 17、Android SDK 35 和 Android SDK Build Tools 35.0.0。配置好 ANDROID_HOME，或用 Android Studio 打开仓库根目录。

```sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

调试包位于 `app/build/outputs/apk/debug/`。另可在 Linux 下运行 `bash build.sh`，使用 AAPT2 和 R8 生成本地测试签名包。仓库不包含发布签名密钥。自行构建的版本与发布包签名不同，无法直接覆盖彼此。

项目使用 Java 17、Android View 和 OpenGL ES 2.0。界面入口为 `MainActivity.java`，后台运行逻辑在 `FilterService.java`，图形管线见 `GlRenderer.java` 和 `Shaders.java`。

## 参与改进

欢迎提交 Issue 或 Pull Request。反馈兼容性问题时，请附手机型号、Android 版本、滤镜模式和复现步骤。截图请先遮住私人信息。

## 支持屏滤

如果屏滤帮你调出了喜欢的色彩，欢迎点一颗 Star，或在首页右上角点「打赏」，请我喝杯咖啡。打赏完全自愿，所有功能免费。

## 许可

本项目的原创代码与文档采用 [MIT 许可证](LICENSE)。微信收款码 `app/src/main/assets/support.png` 不在授权范围内。分发自己的版本时，请移除打赏入口或替换为自己的收款码。Gradle Wrapper 保留其原有许可，预览素材不在代码许可范围内。
