# Tomatoes_novels_life · 番茄下载器 (TomatoLite)

一个给 Android 手机用的**番茄小说下载器**（DSH 辅助生成APK）：
 本应用仅供学习参考，不可商用
 全部使用win11的Fluent UI
 使用方法：
- 搜索 / 按书号打开 → 拉取目录 → 多线程下载章节 → 导出 **TXT / EPUB**
- 下载完成后自动导出 TXT，并在 `library/` 里留下明文下载记录**：
  `library/<书号>_<书名>.txt`（记：已下载章数、已下载到哪一卷哪一章、章节ID、最后下载时间，**不含正文**）
- 「更新」按这份记录只补作者新加的新章，并**追加**到已有 TXT 末尾（作者删减内容可能不同步）
- 支持并行线程（默认 8，最高 64）、J 首行缩进（1–8 个全角空格）、保存路径自定义、
  自定义第三方 API（同番茄接口路径 + 可选 Token）、下载完自动清理分章
- 加载 / 搜索 / 下载失败自动重试（最多 5 次），全部失败弹通知
- UI：Win11 Fluent 风格（Mica 底色、圆角卡片、Accent 蓝、Pivot 下划线）

## 目录

```
src/com/tomato/lite/        界面（MainActivity / BookDetailActivity / Ui）
src/com/tomato/lite/core/   协议与核心（FqClient / FqSign / FqProto / FqCrypto /
                            FqHttp / BookStore / DownloadEngine / Exporter / Models / Dbg）
res/                        Fluent 调色板 / drawable / 图标
tests/                      命令行自测（FqIntegrationTest / FqStressTest / FqEngineTest / FqSelfTest）
AndroidManifest.xml         清单（含权限声明）
build.sh                    构建脚本（aapt2 → javac → D8 → zipalign → apksigner）
assets/fontmap.json         字体映射
TomatoLite-1.0.10.apk       已构建的成品（Android arm64）
```

## 构建

环境需要：本机 Android SDK 桩（`/usr/lib/android-sdk/.../android.jar`）、D8 jar（`/tmp/r8.jar`）、
`aapt2 / javac / zipalign / apksigner`。签名密钥通过环境变量 `KS / KS_ALIAS / KS_PASS` 指定
（默认读 `/root/workspace/dypxc.jks`）。

```bash
cd tomato-lite && ./build.sh     # → build/final/TomatoLite.apk
```

## 数据位置（手机）

- 下载记录：`/storage/emulated/0/Android/data/com.tomato.lite/files/library/<书号>_<书名>.txt`
- 导出 TXT/EPUB：默认 `.../files/exports/`（可在设置里改保存路径）
- 调试日志：`/sdcard/Download/DSH-Go/tomato-debug.txt`（诊断用，可删）

> 本工具仅用于下载与导出已可访问的公开章节，不提供在线阅读功能。
