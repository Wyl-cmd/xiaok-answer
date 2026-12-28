# 小K答题（XiaoK Answer）

> 空想网络安全（kxns）· Wyl-k

一个**免 root、纯本地题库**的安卓自动答题小工具：无障碍读屏取题 → 本地题库匹配 → 悬浮球/悬浮窗显示答案 → 自动点选选项。
不联网、不接大模型、不需要账号。

## 功能

- **无障碍读屏自动答题**：`AccessibilityService` 读屏幕文本 → 拆题干/选项 → 本地题库匹配 → 悬浮窗显示 + 自动点选
- **题型**：单选、判断（正确/错误）、多选（`A|B` 答案逐一点击）
- **悬浮球 / 悬浮窗**：点球展开面板（球隐藏），面板可拖动，「—」收起回球；面板里「■ 停止 / ▶ 开始」一键开关；开=蓝渐变、关=灰
- **答完 2 秒自动翻页**：没翻页时找「下一题/下一页」按钮 → 滚动容器 → 手势上滑；已自动翻页则不动
- **本地题库匹配**：精确 → TF-IDF 余弦 + LCS（0.65/0.35，阈值 0.55）；「双条件」兜底（题干分低但答案文字是屏幕上某选项）
- **题库导入**：xlsx / xls / docx / doc / txt / json / csv
  - xlsx/xls：表头词表打分 → 列映射；无表头 → 列特征推断 + 试算；合并单元格；多 Sheet 合并去重；题号前缀去除
  - 导入弹「确认列映射」对话框，改完按此导入并给结果预览
- **题库管理**：按来源列出，可启用/停用/删除；题库名搜索（中文 / 拼音首字母）
- **自学习**：未命中的题干+选项写进 `unknown.jsonl`（外部存储 app 目录）
- **悬着窗诊断日志**：`/sdcard/Android/media/com.kxns.xiaok/kxns.log`，首页可看/一键复制
- **演示答题**：内置 15 题自测（单选5/判断5/多选5）

## 安装 / 使用

1. 安装 APK
2. 打开 App → 顶部「自动答题：开/关」确认是「开」
3. 「① 开启权限 → 打开无障碍设置」→ 已下载的应用 → 小K答题 → 打开
   - Android 13+ 侧载找不到时：设置 → 应用 → 小K答题 → ⋮ → 允许受限设置
4. 打开答题 App，悬浮球 `K` 出现（开=蓝渐变）；点球展开面板看答案

> 更新安装后系统会关掉无障碍服务，需要重新开一次（首页状态行会显示「未开启」）。

## 构建

无 Gradle：`aapt2 + javac + d8 + zipalign + apksigner`，见 `build.sh`（路径按自己环境改）。

## 目录

```
AndroidManifest.xml
build.sh
res/                     资源（图标、无障碍配置）
assets/questions.json    内置 15 题示例
java/com/kxns/xiaok/
  HomeActivity.java   首页（折叠分组）
  AutoService.java    无障碍服务（读屏/匹配/悬浮球/点击/翻页）
  Bank.java           题库 + TF-IDF/LCS
  BankIO.java         导入分派
  BankActivity.java   题库页（搜索/导入/启停/删除）
  ExcelImport.java    xlsx 网格 → 列映射
  OfficeIO.java       docx / doc 解析
  XlsIO.java          旧 xls（POI）
  TextBankIO.java     纯文本题库解析
  ImportStats.java / Tuning.java / DiagLog.java
  DemoActivity.java   演示答题
  MainActivity.java   旧版入口（保留）
docs/BANK_FORMAT.md   题库格式规范
```

> 本公开仓库**未包含** OCR 与录屏模块（`OcrGlue` / `YoloGlue` / `ScreenService`）——它们依赖外部 OCR 引擎与模型文件。只保留纯题库+无障碍读屏部分，可直接编译（把 AutoService 里对 OCR 的调用注释掉即可）。

## 许可

MIT
