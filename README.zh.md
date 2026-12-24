<p align="center">
  <img src="docs/icon.png" width="112" alt="Better GovJobs: Search &amp; Changes (Unofficial) 应用图标">
</p>

<h1 align="center">Better GovJobs: Search &amp; Changes (Unofficial)</h1>

<p align="center">
  <b>一眼看出卢森堡哪些公共职位是新增的、已更改的或已消失的。</b><br>
  变化检测 · 收藏 · 本地搜索与筛选 · TXT/PDF 导出 · 11 种语言
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 6.0" src="https://img.shields.io/badge/Version-6.0-success"></a>
  <img alt="Internet: govjobs.public.lu only" src="https://img.shields.io/badge/Internet-govjobs.public.lu%20only-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <b>中文</b> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

一款面向 **govjobs.public.lu**（卢森堡公共部门职位门户）的独立 Android 应用。它读取所有职位，保存在手机上，并将每次扫描与上一次完整扫描进行比较——你只需查看新增、已更改、重新出现或已消失的职位。应用内名称为 **GovJobs (Unofficial)**。

**下载：** APK 位于[发布页面](../../releases/latest)。需要 Android 8.0 或更高版本。

## 截图

<p align="center">
  <img src="docs/screenshots/zh/1-home.png" width="200" alt="首页">
  <img src="docs/screenshots/zh/2-jobs.png" width="200" alt="新职位列表">
  <img src="docs/screenshots/zh/3-favorites.png" width="200" alt="收藏">
  <img src="docs/screenshots/zh/4-detail.png" width="200" alt="职位详情">
</p>

<p align="center"><sub>截图使用的是虚构的示例数据。</sub></p>

## 功能

- **可靠的比较**——通过 GovJobs 参考编号和内容哈希识别职位。失败或不完整的扫描绝不会更改你的数据；网站结构变化会被报告出来，而不会把所有职位显示为已消失。
- **标签页**：新增 · 已更改 · 重新出现 · 已消失 · 全部当前职位，另有忽略重音的本地搜索。
- **收藏**：点按职位上的星标，即可将其收集到单独的列表中，该列表有自己的搜索、筛选、排序和导出。即使职位已从 GovJobs 上消失，收藏仍会保留。
- **筛选条件**会一直保留，直到你更改：职级/薪资组、全职或兼职、学历层次、**文凭专业方向**（根据详情页推断）、部门、机构或市镇、类别、身份、合同类型、国籍、地区。
- **职位详情**包含详情页的所有字段和章节、“已查看”标记，以及在 GovJobs 上打开的按钮。
- **导出**当前列表为 TXT 或 PDF，简要或包含完整详情。
- **进度条**显示百分比、已用时间和剩余时间；扫描可随时取消。
- **后台运行**：离开应用后扫描仍会继续；可选的每日扫描会通知新职位（在 Android 的 6 小时限制内）。
- **11 种语言**：英语、德语、普通话、印地语、西班牙语、法语、阿拉伯语、孟加拉语、葡萄牙语、俄语、乌尔都语——首次启动时选择。
- **调试日志**为 .txt 文件（菜单 ⋮），顶部栏有**重置输入**和**退出**按钮。

## 工作原理

应用通过 HTTPS 直接逐页加载 govjobs.public.lu 的结果页，每页之间礼貌地暂停，并检查职位数量是否与 GovJobs 显示的一致。只有新增、重新出现和已更改的职位才会加载详情页。“发现时间”是本应用第一次看到某个职位的时间，不是官方发布日期。GovJobs 的字段名（如 *Ministère* 或 *Niveau d'études*）与网站一样保留法语。

## 隐私

无需账户，无跟踪，无广告，无云端。应用只与 govjobs.public.lu 通信；所有职位、记录、日志和设置都保存在你的设备上。

## 权限

互联网和网络状态（加载 GovJobs）、通知（进度和新职位）、前台服务和唤醒锁（后台扫描）。

## 从源码构建

需要 JDK 17+ 和 Android SDK（平台 36、build tools 36.0.0）。签名为可选：将密钥库和 `github-signing.properties`（键为 `storeFile`、`storePassword`、`keyAlias`、`keyPassword`）放入 `signing/` 文件夹；否则发布版 APK 不签名。

```
./gradlew assembleGithubRelease      # app/build/outputs/apk/github/release/
./gradlew testGithubDebugUnitTest
```

## 许可证

[Apache License 2.0](LICENSE)。

## 免责声明

这是一个非官方项目，与 GovJobs、Centre de gestion du personnel et de l'organisation de l'État 及卢森堡国家无关，未使用任何 GovJobs 标志或官方设计元素。申请前请务必在 govjobs.public.lu 上查看官方职位信息。
