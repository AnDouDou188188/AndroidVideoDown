# 华为应用市场（AppGallery）上架资料包（Android 版）

应用：视频备份助手（Video Backup Assistant）
包名：com.ayf.androidvideodown
版本：1.0.3（versionCode 1000003）
目标平台：Android 7.0+（minSdk 24 / targetSdk 34）
构建产物：`docs/appgallery/release/AppVideoDown-1.0.3-android-release-signed.apk`

> 官网与隐私政策已同步到 GitHub Pages 路径：官网 `https://andoudou188188.github.io/AndroidVideoDown/`，隐私政策 `https://andoudou188188.github.io/AndroidVideoDown/privacy.html`，用户协议 `https://andoudou188188.github.io/AndroidVideoDown/terms.html`（需在仓库 Settings > Pages 启用 `main` 分支 `/docs`）。提交应用市场前仍需按 AGC 要求补齐：APP备案号、软件著作权登记号（如有）、开发者实名认证信息及平台强制的联系邮箱；占位符统一写作 `<请填写：...>`。

## 资料索引

| 文件 | 用途 |
| --- | --- |
| `01-应用基础信息.md` | 应用名称、简介、描述、关键词、分类、年龄分级等商店字段 |
| `02-隐私政策.md` / `02-隐私政策.html` | 隐私政策正文与可直接部署的网页版本（Android 权限口径） |
| `03-用户协议.md` | 用户协议 / 版权与免责声明 |
| `04-权限与合规说明.md` | Android 权限、剪贴板、相册写入说明，审核问询用 |
| `05-审核说明与测试指引.md` | 审核备注、测试路径、测试链接、测试账号说明 |
| `06-版本发布与签名信息.md` | 1.0.3 变更、签名材料、构建命令、上传包信息 |
| `07-截图与素材清单.md` | 截图清单、尺寸规范与应用图标说明（含 Android 补拍提示） |
| `08-过审风险与应对.md` | 高风险点、已做的整改、被拒后的应对话术与降级方案 |

## 一页式提交流程

1. 在 AppGallery Connect 创建/进入 Android 应用，确认包名 `com.ayf.androidvideodown`、应用名称「视频备份助手」、平台为 Android。
2. 填写应用分类：应用 > 工具 > 实用工具（不要选影音娱乐、视频类）。
3. 粘贴 `01-应用基础信息.md` 中对应字段。
4. 在 GitHub 仓库 Settings > Pages 启用 `main` 分支 `/docs`，将 `https://andoudou188188.github.io/AndroidVideoDown/privacy.html` 填入 AGC「隐私政策」，官网填写 `https://andoudou188188.github.io/AndroidVideoDown/`。
5. 在 AGC「应用签名」中上传 `docs/appgallery/android/upload-certificate.pem` 作为上传证书；`agc-app-signing-certificate.pem` 为 AGC 侧应用市场签名证书（对应你提供的 `certificate.pem`，无本地私钥，仅用于核对/备案）。
6. 填写 APP 备案号、软件著作权登记号（如有）、开发者实名认证信息。
7. 上传 `docs/appgallery/release/AppVideoDown-1.0.3-android-release-signed.apk`。
8. 审核备注直接复制 `05-审核说明与测试指引.md` 的「审核备注」段落。
9. 提交审核前逐条核对 `08-过审风险与应对.md` 的提交前检查清单。

## 本次 Android 迁移已完成的代码/配置整改

- 由 HarmonyOS（ArkTS/ArkUI）版本完整迁移为 Android 原生（Java + Android SDK，无第三方依赖）。
- 版本 1.0.3（versionCode 1000003），包名 `com.ayf.androidvideodown`，应用名称「视频备份助手」。
- 首页、视频号抓取页、隐私政策与用户协议页、问题反馈页、启动倒计时圆环、解析圆环、保存完毕成功卡片全部迁移。
- 解析器（抖音/快手/微信视频/今日头条/通用）、视频号接口解析、视频下载/进度/XOR 解密/写入相册逐条移植。
- 新增 release 签名配置（读取本地 `keystore.properties`，密钥库与密码不入库），已产出签名 APK。
- 官网、隐私政策、用户协议同步到新仓库 `docs/`（Android 权限口径）。
