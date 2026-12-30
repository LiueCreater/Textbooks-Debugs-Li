# Textbooks Debugs Li

**WoduChapterSpider（章节抓取学习工具）** 的公开归档仓库：Android 应用源码、章节选择器配置 Skill 与发布产物。

- 应用包名：`textbooks.debugs.li`（由 `com.anttools.woduspider` 重命名）
- 应用版本：v0.3.1（versionCode 4，minSdk 24 / targetSdk 34）
- 发布页：[Releases](https://github.com/LiueCreater/Textbooks-Debugs-Li/releases)

## 合规边界（务必先读）

- 本应用**仅限个人学习与技术验证**，所抓内容仅在本机临时存档，不做云端存储。
- **禁止商用**，**禁止二次发布、转载或通过任何渠道传播全文**；著作权归原作者及平台所有。
- 请尊重作者劳动成果，如喜欢作品请通过正版渠道阅读与支持。
- robots.txt 检查结果仅作为君子协议提示，不构成对站点规则的技术判定；是否继续使用由使用者自行判断并承担相应责任。
- 批量模式为**严格串行**，默认间隔 1500ms、下限 800ms；失败章节最多重试 3 轮；不对站点做并发轰炸。
- 本工程**不做**：阅读器（字号/背景/夜间/翻页/阅读进度）、EPUB、云端存储、账号登录、验证码绕过、登录破解、并发抓取。

## 仓库结构

```
.
├── README.md
├── android/                         # 应用源码（Gradle 工程，可独立构建）
├── skill/novel-selector-config/     # 给 AI 用的「小说站选择器配置」Skill
├── presets/                         # 现成站点选择器配置（xyyuedu / changjin）
├── release-notes-v0.3.1.md          # v0.3.1 发布说明
└── .github/workflows/import-and-release.yml
```

## 下载与安装（v0.3.1）

Releases 附件包含：

| 附件 | 说明 |
| --- | --- |
| `WoduChapterSpider-v0.3.1-textbooks.debugs.li.apk` | Debug 签名 APK，可直接安装（包名 `textbooks.debugs.li`） |
| `WoduChapterSpider-v0.3.1-textbooks.debugs.li-src.zip` | 对应版本的完整源码 ZIP |
| `novel-selector-config-skill.zip` | 选择器配置 Skill 包 |

1. 从 Releases 下载 APK，允许安装未知来源应用后安装。
2. 首屏为合规同意页：阅读声明并勾选后进入主界面。
3. 在主界面顶部切换 **单章抓取 / 指定范围 / 全量抓取** 三种模式。

## 功能概览

- 单章、指定范围、全量三种抓取模式；目录解析、章内分页合并、正文清洗。
- 编码探测（UTF-8 / GBK / GB2312）与 `<br>` 换行正文分段回退。
- 批量严格串行抓取（默认间隔 1500ms、下限 800ms）；支持暂停 / 继续、断网自动暂停、失败最多重试 3 轮。
- 选择器配置页：8 字段规则编辑、规则测试、文本批量导入 / 导出。
- 目录列表搜索与序号跳转；横屏 / 宽屏双栏布局。
- Room 续抓记录、多章合并 TXT 导出（UTF-8 BOM）与分享。
- 首屏合规声明与 robots.txt 提示（仅提示不阻断）。

## 从源码构建

依赖 JDK 17 与 Android SDK Platform 34（Build-Tools 34.0.0）；工程自带 Gradle 8.7 wrapper：

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon
```

产物位于 `android/app/build/outputs/apk/debug/app-debug.apk`。v0.3.1 校验：17 个测试类、81 个用例全部通过，`assembleDebug` 成功。

## 选择器配置

应用「选择器配置」页共 8 个字段：域名、目录列表容器、目录条目、章节标题、正文容器、段落、下一页链接、目录分页。

导入文本格式：

- 以 `[域名]` 分块开头，`键=值` 逐行书写（中文键优先）；`#` 开头为注释，空行忽略。
- 8 个字段均需非空；同一站点多套规则可用 `[域名]` 或 `---` 分块。
- 导入后可在配置页测试并保存，也可导出当前规则文本。

现成配置见 `presets/xyyuedu-选择器配置.txt` 与 `presets/changjin-选择器配置.txt`。

## 选择器配置 Skill

`skill/novel-selector-config/` 是一个可复用的 Skill（`SKILL.md`、`references/schema.md`、`references/examples.md`、`scripts/selector_probe.py`、`agents/*.yaml`）。安装到 Agent 的 skills 目录后，发送小说目录页 / 书籍链接即可按流程探测页面并生成可直接粘贴导入的选择器配置文本；附带 `selector_probe.py` 用于离线校验选择器。
