# Tomatoes_novels_life · 番茄下载器 (TomatoLite)

一个给 Android 手机用的**番茄小说下载器**（DSH 辅助生成APK）：

## 下载

安装包不放在仓库里，请到本仓库右侧 **[Releases](../../releases)** 下载 `TomatoLite-<版本>.apk`。

 本应用仅供学习参考，不可商用
 全部使用win11的Fluent UI
 使用方法：
- 搜索 / 按书号打开 → 拉取目录 → 多线程下载章节 → 导出 **TXT / EPUB**
- 下载完成后自动导出 TXT，并在 `library/` 里留下明文下载记录**：
  `library/<书号>_<书名>.txt`（记：已下载章数、已下载到哪一卷哪一章、章节ID、最后下载时间，**不含正文**）
- 「更新」按这份记录只补作者新加的新章，并**追加**到已有 TXT 末尾（作者删减内容可能不同步）
- 支持并行线程（默认 8，最高 64）、首行缩进（1–8 个全角空格）、保存路径自定义、
  自定义第三方 API（同番茄接口路径 + 可选 Token）、下载完自动清理分章
- 加载 / 搜索 / 下载失败自动重试（最多 5 次），全部失败弹通知
- UI：Win11 Fluent 风格（Mica 底色、圆角卡片、Accent 蓝、Pivot 下划线）

## 1.2.2 新增

- **推荐第三方 API 扩展**（设置 → 官方api与第三方api启用，两个开关下方）：
  - **QQ阅读（book.qq.com）**：搜索 / 详情 / 目录 / 免费章节正文；VIP 章节需已购买并粘贴 Cookie（不绕过付费）
  - **书旗小说（shuqi.com）**：搜索 / 详情 / H5 目录 / 正文（CDN 直取 + chapterinfo 解密兜底）
  - 书号前缀 `qq_` / `sq_`，与番茄（纯数字）、菠萝包（`sf_`）书库隔离，书卡标来源
- **设置新增「关于」选项卡**：GitHub 仓库与 Releases 链接、检查更新（启动自动检查可关闭、24 小时节流、手动检查）
- 书旗接口的协议细节来自 GodBook/fanqie-pure-reader 与 ch6vip/novel-sound，QQ阅读来自 QQBookExporter 与 qqread-dl；
  仅借鉴协议思路与常量表，第三方项目代码不随本应用分发

## 1.2.1 新增

- **推荐第三方 API：菠萝包轻小说（SFACG）**（「官方api与第三方api启用」里，独立的「推荐第三方 API」区域）
  - 搜索 / 详情 / 目录 / 免费章节正文可直接用；VIP/需订阅章节需要登录已购买该章的账号，未购买的会自动跳过（不绕过付费）
  - 支持账号密码登录（自动登记设备）、粘贴 Cookie（需含 `session_APP`）与退出登录；Cookie 只保存在本机
  - SFSecurity v2 请求签名、正文单字密文字典、设备登记流程均为社区开源项目逆向整理并内置
  - 菠萝包书的书号统一用 `sf_数字`，与番茄书库分开存放；书卡上标「菠萝包」
  - 搜索页「第三方 API」下拉里会出现「推荐：菠萝包轻小说」；按书自动选择来源，番茄书不受影响
- 修复：下载记录「已下载到哪一章」改为按实际存在的分章文件定位，避免菠萝包 VIP 章节跳过时记到目录末尾

## 1.2.0 新增

- **设置左侧五大选项卡**：基础设置与格式 / 网络与资源调度 / 官方api与第三方api启用 / 补齐依赖文件 / 外观；
  长按任意选项卡会震动并放大该图标
- **基础设置与格式**：保存路径（恢复默认路径 + 系统文件夹选择器）、导出格式（单选）、首行缩进、
  默认书名（小说ID+小说名+作者 / 小说ID / 小说名+作者名 / 小说名）、自动清理缓存
- **网络与资源调度**：并行下载线程移到这一栏
- **官方 API 与第三方 API**：两个独立开关可同时开启；开启第三方 API 会先弹出提示；
  支持多条第三方 API（名称 / 地址 / Token）的添加、编辑、删除与选用；
  搜索页可切换「官方 / 第三方」并下拉选择具体第三方 API；下载与更新始终优先走番茄官方 API
- **补齐依赖文件**：真实试跑检测 Java / Python / Node.js / Git / BusyBox；BusyBox 随 APK 自带可一键补全，
  其余工具给出 Termux 安装引导（Android 隔离限制，应用无法直接读取 Termux 内部环境）
- **外观**：浅色 / 深色 / 跟随系统 + 6 种强调色

## 目录

```
src/com/tomato/lite/        界面（MainActivity / BookDetailActivity / Ui）
src/com/tomato/lite/core/   协议与核心（FqClient / SfClient / QqClient / SqClient / BookApi / SfDict /
                            UpdateChecker / FqSign / FqProto / FqCrypto / FqHttp / BookStore / DownloadEngine / Exporter / Models / Dbg）
res/                        Fluent 调色板 / drawable / 图标
tests/                      命令行自测（FqIntegrationTest / FqStressTest / FqEngineTest / FqSelfTest / SfSelfTest / SqSelfTest）
AndroidManifest.xml         清单（含权限声明）
build.sh                    构建脚本（aapt2 → javac → D8 → zipalign → apksigner）
assets/fontmap.json         字体映射
assets/sfacg_dict.json      菠萝包正文密文单字映射字典
assets/busybox              随 APK 打包的 BusyBox（64 位 ARM）
```

## 构建

环境需要：本机 Android SDK 桩（`/usr/lib/android-sdk/.../android.jar`）、D8 jar（`/tmp/r8.jar`）、
`aapt2 / javac / zipalign / apksigner`。

```bash
cd tomato-lite && ./build.sh     # → build/final/TomatoLite.apk
```

## 数据位置（手机）

- 下载记录：`/storage/emulated/0/Android/data/com.tomato.lite/files/library/<书号>_<书名>.txt`
- 导出 TXT/EPUB：默认 `.../files/exports/`（可在设置里改保存路径）

> 本工具仅用于下载与导出已可访问的公开章节，不提供在线阅读功能。
