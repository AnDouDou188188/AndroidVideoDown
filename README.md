# AppVideoDown（视频备份助手）Android 版

由 HarmonyOS（ArkTS / ArkUI）版本完整迁移而来的 Android 原生应用：手动粘贴公开视频分享链接，解析并保存到相册；保存完成后给出明确提示。

> 仅用于个人学习与已获授权内容的备份，请勿传播或用于商业用途。应用不提供自有视频内容，不提供搜索、推荐或在线播放平台。

## 功能

- **链接解析**：手动粘贴公开视频分享链接，识别链接类型并解析标题、作者、封面、分辨率、时长
- **视频号短链专用下载**：首页「视频号短链专用下载」进入元宝 WebView，登录元宝后点「一键自动」完成短链填入、发送、自动播放、抓取直链并保存到相册
- **视频预览**：解析后内嵌播放器预览（支持 Referer 请求头与封面图）
- **保存到相册**：实时显示下载进度，写入系统相册 `Movies/视频备份助手`，完成后显示「视频保存完毕」全屏提示与 Toast
- **复制直链**：复制解析出的视频直链
- **隐私政策与用户协议**：应用内可查看（首页底部入口）
- **问题反馈**：首页底部「问题反馈」→ 填写描述 → 复制反馈内容或跳转 GitHub Issues 提交
- **隐私合规**：仅申请网络权限；仅在点击「粘贴」按钮后读取剪贴板；不集成第三方 SDK，不收集个人信息
- **深浅色主题**：跟随系统深色模式自动切换配色

## 官网与隐私政策

- 官网（GitHub Pages）：https://andoudou188188.github.io/AppVideoDown/
- 隐私政策：https://andoudou188188.github.io/AppVideoDown/privacy.html
- 用户协议：https://andoudou188188.github.io/AppVideoDown/terms.html
- 项目仓库：https://github.com/AnDouDou188188/AppVideoDown
- 网页源码位于 `docs/`（`index.html`、`privacy.html`、`terms.html`、`style.css`），在 GitHub 仓库 Settings > Pages 中启用 `main` 分支 `/docs` 目录即可发布。

## 项目结构

```
app/src/main/
├── AndroidManifest.xml
├── assets/
│   ├── enc.js                 # 原 rawfile 资源（保留）
│   ├── signer.html            # 原 rawfile 资源（保留）
│   ├── vd_docstart.js         # 元宝页面注入脚本（文档开始）
│   ├── vd_helpers.js          # 编辑器定位/填表/发送辅助脚本
│   ├── vd_fill.js             # 自动填入短链脚本模板
│   ├── vd_send.js             # 自动发送脚本
│   └── vd_poll.js             # 视频/直链嗅探与自动播放脚本
├── java/com/ayf/videodown/
│   ├── MainActivity.java      # 首页：链接解析、预览、保存、启动动画
│   ├── ChannelsActivity.java  # 视频号短链专用抓取页（元宝登录态/自动抓取/解密保存）
│   ├── PrivacyActivity.java   # 隐私政策与用户协议
│   ├── FeedbackActivity.java  # 问题反馈
│   ├── model/VideoInfo.java   # 视频信息模型
│   ├── service/
│   │   ├── HttpUtil.java          # HTTP 请求封装
│   │   ├── VideoParser.java       # 链接解析（抖音/快手/微信视频/今日头条/通用）
│   │   ├── WechatChannels.java    # 视频号公开链接解析辅助
│   │   └── VideoSaver.java        # 视频下载、XOR 解密与写入相册
│   └── ui/
│       ├── Ui.java                # 通用 UI 工具
│       ├── ProcessingRingView.java # 解析/启动过渡圆环（倒计时/读秒）
│       └── SaveDoneView.java      # 保存完毕提示卡片
└── res/                       # 颜色、主题、文案、图标（values / values-night）
```

## 环境要求

- JDK 11+（本工程 `gradle.properties` 默认指向 `C:/Users/18882/.jdks/corretto-15.0.2`，如路径不同请修改 `org.gradle.java.home`）
- Android SDK：compileSdk / targetSdk 34，minSdk 24
- Gradle 7.5 + Android Gradle Plugin 7.4.2
- 权限：`INTERNET`；`WRITE_EXTERNAL_STORAGE`（仅 Android 9 及以下，用于写入相册）

## 构建与运行

```powershell
# 确保 JAVA_HOME 指向 JDK 11+（或修改 gradle.properties 中 org.gradle.java.home）
$env:JAVA_HOME = "C:\Users\18882\.jdks\corretto-15.0.2"

# 调试构建
.\gradlew.bat assembleDebug

# 发布构建（未签名）
.\gradlew.bat assembleRelease

# 安装到已连接设备
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

产物路径：

- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release-unsigned.apk`

## 说明

- 应用名称：视频备份助手；包名：`com.ayf.androidvideodown`；当前版本：1.0.3（versionCode 1000003）
- Android 10+ 直接通过 MediaStore 写入系统相册，无需存储权限；Android 9 及以下首次保存时申请存储权限
- 各平台接口可能随官方更新而变化，解析失败时会给出提示
- HarmonyOS 版本与 Android 版本为同一功能集的独立实现，核心解析/嗅探逻辑逐行对照迁移
