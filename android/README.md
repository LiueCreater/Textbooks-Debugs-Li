# WoduChapterSpider（章节抓取学习工具）

一个原生 Android（Kotlin）章节抓取与 TXT 导出的学习验证工程。v0.3.0 在 v0.2 三模式 / 前台服务 / Room 续抓 / 多章合并 TXT / 离线教程基础上，新增**批量暂停 / 继续**、**断网自动暂停与恢复提示**、**选择器文本批量导入 / 导出**、**目录列表搜索与序号跳转**、**横屏 / 宽屏双栏布局**；v0.3.1 在其之上做**通用兼容性修复**：GBK/GB2312 编码探测、`<br>` 换行正文分段回退、目录链接过滤去硬编码，并附 xyyuedu《盛夏的方程式》选择器预设。既有单章链路（抓取本章 → 章内分页合并 → 清洗 → 只读预览 → SAF 导出 UTF-8 BOM TXT → 分享）与 v0.2/v0.3.0 全部功能完整保留。

## 合规边界（务必先读）

- 本应用**仅限个人学习与技术验证**，所抓内容仅在本机临时存档，不做云端存储。
- **禁止商用**，**禁止二次发布、转载或通过任何渠道传播全文**；著作权归原作者及平台所有。
- 请尊重作者劳动成果，如喜欢作品请通过正版渠道阅读与支持。
- robots.txt 检查结果仅作为君子协议提示，不构成对站点规则的技术判定；是否继续使用由使用者自行判断并承担相应责任。
- 批量模式为**严格串行**，默认间隔 1500ms、下限 800ms；失败章节最多重试 3 轮；不对站点做并发轰炸。
- 本工程**不做**：阅读器（字号/背景/夜间/翻页/阅读进度）、EPUB、云端存储、账号登录、验证码绕过、登录破解、并发抓取。

## 环境要求

| 项 | 版本 / 路径 |
| --- | --- |
| JDK | 17（本机：`/home/user/android/jdk-17.0.21.1+2`；AGP 8.5 不支持 JDK 11） |
| Android SDK | Platforms `android-34`、Build-Tools `34.0.0`（本机：`/home/user/android-sdk`） |
| Gradle | 8.7（工程已带 wrapper，无需本机全局安装） |
| Android Studio | Hedgehog 2023.1.1 及以上（建议 Giraffe 2023.3 / Iguana 2023.2） |
| compileSdk / targetSdk | 34；minSdk 24 |
| 构建工具链 | AGP 8.5.2、Kotlin 1.9.24、KSP 1.9.24-1.0.20、Room 2.6.1 |

## Android Studio 导入步骤

1. 打开 Android Studio → `File → Open`，选择本工程目录（含 `settings.gradle` 的 `WoduChapterSpider/`）。
2. 等待 Gradle 同步；若提示 SDK 路径，在 `local.properties` 中确认 `sdk.dir=/home/user/android-sdk`（该文件为本机配置，不随源码包分发，首次打开可由 Studio 自动生成）。
3. 同步完成后，选择 `app` 运行配置，点击 Run 安装到模拟器或真机。

命令行构建（Linux，先切 JDK17）：

```bash
export JAVA_HOME=/home/user/android/jdk-17.0.21.1+2
export PATH=$JAVA_HOME/bin:$PATH
./gradlew :app:testDebugUnitTest --max-workers=2 --no-daemon
./gradlew :app:assembleDebug --max-workers=2 --no-daemon
```

## 如何修改包名 / 应用名

- **applicationId / namespace**：`app/build.gradle` 中 `namespace` 与 `defaultConfig.applicationId`，默认均为 `textbooks.debugs.li`。
- **应用名**：`app/src/main/res/values/strings.xml` 的 `app_name`。
- **FileProvider authority**：Manifest 中为 `${applicationId}.fileprovider`；代码侧 `util/FileProviderAuthorities.kt` 通过 `BuildConfig.APPLICATION_ID + ".fileprovider"` 拼接，改包名后两者自动保持一致，无需手改。
- 注意：改包名后需清理构建产物（`Build → Clean Project`）再同步。

## 安装与测试

- **模拟器**：Android Studio 创建 API 24+ 模拟器，直接 Run。
- **真机**：开启开发者选项与 USB 调试，连接后 `adb install -r app/build/outputs/apk/debug/app-debug.apk`。
- 首屏为合规同意页：阅读声明后勾选复选框，「同意并进入」按钮方可点击；robots.txt 结果在下方卡片异步展示（允许 / 禁止 / 无法获取 + 规则摘要），仅提示不阻断。已同意后再次打开将直接进入主界面。

## 主界面三种模式

主界面顶部 RadioGroup 切换三种模式；单章模式保留 v0.1 全部控件与逻辑。

### 1. 单章抓取（默认）

1. 输入章节页 URL（默认示例 `https://www.wodushu.com/read/159403/48009699.html`）。
2. **抓取本章**：单章串行请求，自动识别并合并章内分页（同章 `_2/_3…` 继续，异章链接即本章结束）；进度条与状态文本展示「第 x 页 / 已累计 n 段」；页间按设定间隔等待，可随时「取消」（协程 Job 取消）。
3. **结果卡片**：章节标题、字数（非空白字符）、段落数、分页数；失败时按错误类型映射为可读提示（网络异常 / HTTP 码 / 选择器未命中 / 正文为空 / 分页超限 / 已取消 / 解析失败 / 未知错误）。
4. **只读预览**：ScrollView + TextView，段落空行分隔；不含字号、背景、翻页等阅读器功能。
5. **导出 TXT**：`ActivityResultContracts.CreateDocument("text/plain")` 选择保存位置，建议文件名 `章节标题_yyyyMMdd_HHmm.txt`；写入 UTF-8（EF BB BF BOM）字节，文件头含书名、来源 URL、导出时间与合规声明。
6. **分享**：先将 TXT 写入 `cacheDir/exports/` 临时文件，经 FileProvider 授予读取权限后拉起系统分享（`ACTION_SEND`，`text/plain`）。

### 2. 指定范围

1. 粘贴目录页 URL，点「解析目录」拉取并入库章节列表（目录分页最多翻 14 页、去重保序）。
2. 在「起点 / 终点」输入框填写**序号或章节 URL**（支持「第1章」「1」「10」或链接）；也可在列表条目上点「设为起点 / 设为终点」回填。
3. 列表展示序号、标题、状态（待抓 / 抓取中 / 成功 / 失败 / 跳过）与字数；条目可「导出本章」。
4. 点「开始批量」先弹出**合规二次确认**；API 33+ 申请 `POST_NOTIFICATIONS` 运行时权限（拒绝可继续，仅 Snackbar 提示，进度改在本页查看）。
5. 进度卡展示 `x/total`、当前标题、成功 / 失败 / 跳过计数与进度条；「停止」可在当前章节完成后退出。

### 3. 全量目录

与指定范围共用批量面板，仅不显示起点 / 终点输入；「开始批量」按目录全部章节串行抓取。

## 前台服务、通知与断点续抓

- **服务类型**：`BatchCrawlService` 为前台服务，Manifest 声明 `foregroundServiceType="dataSync"`，`exported=false`。
- **通知渠道**：`batch_progress`（IMPORTANCE_LOW，渠道名「章节抓取进度」）；进度通知含 `x/total`、当前标题、成功 / 失败 / 跳过计数与「停止」Action（PendingIntent 回传 `ACTION_STOP`）；结束后发送完成通知并 `stopSelf`。
- **串行循环**：服务内 `CoroutineScope(SupervisorJob + Dispatchers.IO)` 逐章处理；章间延迟取请求间隔（下限 800ms）；失败按 `Retry-After` 退避，无退避头则用间隔。
- **断点续抓（Room 三表）**：
  - `book`：书籍（目录）记录、来源 URL、标题、成功 / 失败计数；
  - `chapter`：章节条目、状态（0 待抓 / 1 抓取中 / 2 成功 / 3 失败 / 4 跳过）、重试次数、错误信息、字数、分页数；
  - `chapter_content`：成功章节正文（段落空行拼接存储，导出时拆分还原）、字数、分页数、来源 URL。
  - 再次启动服务时从 Room 载入并 seed 进状态机：**SUCCESS / SKIPPED 跳过**，**PENDING / FAILED 处理**；FAILED 章节累计重试次数达到 3 后本轮跳过、保持失败状态。
- **单章模式不走服务**：仍走 MainViewModel 轻量协程路径，与批量服务互不干扰。

## 批量暂停 / 继续与停止（v0.3）

- **三种控制的区别**：
  - **暂停（用户手动）**：进度卡「暂停」按钮或通知 Action 触发 `ACTION_PAUSE`；章节循环在暂停态下 200ms 轮询等待，**暂停期间不发请求、不消耗限速间隔**，当前章已发出的请求按既有结果收尾。
  - **继续**：「继续」按钮或通知 Action 触发 `ACTION_RESUME`，解除暂停后先按请求间隔重新限速，再抓下一章；停止请求未解除前不恢复。
  - **停止**：`ACTION_STOP` 置停止标志并取消协程 Job，退出批量循环；停止优先级高于暂停，历史状态保留在 Room，下次启动按断点续抓。
- **通知 Action 随状态切换**：通知栏同时给出「暂停 / 继续」与「停止」两个 Action；暂停时按钮文案变为「继续」，通知正文反映暂停原因（手动暂停 / 网络断开）。
- **暂停原因**：`USER`（手动）与 `NETWORK_DOWN`（断网自动暂停）两种，随进度快照与通知展示。
- **断网自动暂停**：
  - 服务注册 `ConnectivityManager` 默认网络回调（`onAvailable / onLost`，`onDestroy` 反注册）；`onLost` 且任务运行中即暂停为 `NETWORK_DOWN`。
  - 章节请求异常先经 `NetworkClassifier` 判定：**网络类异常**（DNS 解析失败、连接 / 超时 / SSL / Socket 等 IO 异常，或 `CrawlError.kind=NETWORK`）将该章**回退待抓（requeue）**——状态回 PENDING、清空错误信息、**重试次数不增加、不标 FAILED、不跳章**，随后暂停等待网络恢复；**非网络错误**（选择器未命中、正文为空、分页超限、解析失败等）走原有失败 / 退避路径；HTTP 429 / 503 仍按 `Retry-After` 退避。
  - 断网自动暂停（`onLost`）时主界面横幅即提示「网络已断开，已自动暂停；恢复网络后点击继续」；`onAvailable` 后横幅切换为「网络已恢复，点击继续」。**默认不自动继续**，需用户点「继续」。偏好「网络恢复后自动继续」（`auto_resume_network`，默认关闭）开启后，且暂停原因为 `NETWORK_DOWN` 时才自动恢复。
  - **单章模式不接暂停**，行为与 v0.2 一致。
- **网络类与站点解析类错误的区分**：网络类是传输层 / 连接层问题，换网络后可安全重试；站点解析类是页面结构 / 选择器问题，重试不能解决，故不回退、计入失败退避。

## 选择器批量导入 / 导出（v0.3）

入口：选择器配置页顶部「导入」「导出」。教程页新增「批量导入 / 导出格式」小节，与下方规则一致。

- **文本格式**：
  - 多个站点规则用一行 `---`（至少三个连字符）或 `[域名]` 方括号头分块；字段行写「键=值」或「键: 值」（兼容全角 `：`）；空行与 `#` 开头的注释忽略。
  - 键名中英文兼容：域名 `domain/域名`；目录列表容器 `catalogContainer/目录列表容器选择器`；目录条目 `catalogItem/目录条目选择器`；章节标题 `titleSelector/章节标题`；正文容器 `contentContainer/正文容器选择器`；段落 `paragraphSelector/段落选择器`；下一页 `nextPageSelector/下一页链接选择器`；目录分页 `catalogPager/目录分页选择器`（可选）。
  - **域名规范化**：去掉协议、路径与末尾斜杠并转小写（保留 `www.` 前缀）；**缺字段用内置 wodushu 默认规则补齐**并记入已填字段；单个坏块不影响其他块，错误明细带行号与字段名。
- **导入冲突处理**：解析后对已存在域名弹冲突选择——**覆盖**（默认动作）、**跳过**、**另存为新规则**；另存时域名可编辑，默认 `{domain}-copy`，需改成真实 host 后经 `upsertRule` 保存。
- **导入结果对话框**：导入完成后弹出结果窗口，列出摘要（成功 / 跳过 / 错误数量）、**逐块解析错误明细**（含行号与字段名，无错误显示「无」）与**默认补齐字段**清单（按域名列出被补齐的选择器字段，无则显示「无」）。
- **导出**：只读文本框展示 `SelectorTextCodec.export(rules)` 输出的当前全部规则，一键复制到剪贴板。

## 目录搜索 / 跳转（v0.3）

- 批量面板目录列表顶部提供搜索框，实时按**标题包含**（忽略大小写与空白）或**序号 / 「第N章」**匹配；旁注匹配条数，可一键清除。
- 「跳到」按序号定位（支持 `123`、`第123章`，序号 1-based）；处于过滤态时先清除过滤再滚动到目标章节；搜索与跳转均为**纯内存**操作，不写库、不影响已入库状态。
- 过滤态下设为起点 / 终点、导出本章仍然可用。

## 横屏 / 宽屏双栏（v0.3）

- 新增 `res/layout-land/activity_main.xml`（横屏，左栏 340dp）与 `res/layout-sw600dp/activity_main.xml`（宽屏，左栏 380dp，落在契约 360–420dp 区间）；与竖屏默认布局共用同一套 ViewBinding ID。
- 左栏可滚动放置全部操作、进度、导出、搜索与开关；右栏放置目录列表与单章正文预览；宽屏正文预览限宽（720dp）居中。
- 竖屏布局保持不变；旋转后由 ViewModel 恢复搜索 / 进度状态。

## v0.3.1 通用兼容性修复

以下为不针对单一站点的通用修复；除测试与预设示例外，代码中不出现具体站点域名硬编码。

### GBK / GB2312 站点编码兼容

- 解码顺序：**Content-Type 响应头 `charset=` 参数优先**；头缺失或不支持时，取响应前 **4096 字节**按 ASCII 安全解码后嗅探 `<meta charset>`；两者都无法判定时回退 **UTF-8**。
- 编码映射：`gb2312 / gbk / gb18030 / gb-k / gb_2312-80` 统一映射 `GB18030`（超集，可解 GB2312/GBK）；`utf-8 / utf8` → UTF-8；其他合法编码尝试 `Charset.forName`，不支持则继续嗅探。
- 解码过程中任何字符编码异常（`CharacterCodingException` 等）回退 UTF-8；非 2xx 响应不解码正文。

### `<br>` 换行正文分段回退

- 现有选择器段落路径不变：`正文容器` 内按 `段落选择器`（默认 `p`）取段落并清洗；**选择器匹配到非空段落时一律优先**，wodushu 的 `<p>` 路径行为不变。
- 当选择器段落结果为空且正文容器存在时，回退按 `<br>`（忽略大小写、兼容 `<br>` / `<br/>`）切分容器 HTML，逐段解析取文本并清洗、过滤空白段，作为段落列表。
- 适用于正文用 `<br>` 换行、没有 `<p>` 标签的站点。

### 目录链接通用化（去 `/read/` 硬编码）

- 目录条目不再限定必须包含 `/read/`；接受 `http://` / `https://` 绝对地址与根相对 / 相对路径（经 `UrlUtils.resolve` 兜底解析）。
- 通用 scheme 过滤：空链接、以 `javascript:` / `#` / `mailto:` 开头（大小写不敏感）的跳过；`abs:href` 优先、标题非空、`seen` 去重规则保留。

### xyyuedu《盛夏的方程式》选择器预设与导入步骤

- 预设文件：`presets/xyyuedu-选择器配置.txt`（域名 `www.xyyuedu.com`），要点：
  - 目录 1 页共 **63 节**（测试样本中缺第 15 节，属站点本身缺失，非解析错误）；
  - 章节**无章内分页**；正文用 `<br>` 换行、无 `<p>`，依赖 v0.3.1 的 `<br>` 分段回退；
  - 下一页选择器 `.mzpage a:contains(下一页)` 故意匹配不到（本站只有指向下一章的「下一篇」），抓取一页即停；目录分页 `.list-pages a:contains(下一页)` 同样匹配不到。
- App 内导入：主界面「选择器配置」→ 顶部「导入」→ 粘贴预设文件全部内容 → 解析并导入；冲突时按提示选择覆盖 / 跳过 / 另存为新规则；导入后可在「测试选择器」输入章节或目录 URL 回显核对。
- 预设内另附旧版 v0.3.0 变通方案注释（仅作留档，建议直接使用 v0.3.1）。

## 多章合并 TXT 导出

- 区间内（全量为全部）**成功章取正文**，其余（失败 / 跳过 / 待抓）写 **Missing 占位**（标题 +「【本章未成功抓取，已跳过】来源：URL」）。
- 复用单章声明头（书名 / 来源 / 导出时间 / 合规声明）；成功章 `标题 + 段落`，章间空行分隔；UTF-8 BOM 由 `toUtf8BomBytes` 统一添加。
- 「合并导出」经 SAF 写入选定位置；「分享」经 `cacheDir/exports/` 临时文件 + FileProvider 拉起系统分享。
- 列表条目「导出本章」仅导出该章已入库正文，沿用单章 TXT 格式。

## 选择器配置页与离线教程

入口：主界面「选择器配置」；页面顶部「选择器教程」进入 **TutorialActivity**（纯原生 ScrollView + TextView，无 WebView、不发起网络请求）。

教程覆盖选择器配置的 8 个字段（含默认值与 wodushu 实测值说明）、浏览器检查元素定位方法、测试选择器验证方式、按域名生效规则与常见报错排查：

| 字段 | 默认 / 内置值 | 说明要点 |
| --- | --- | --- |
| ① 域名 | `www.wodushu.com` | 只填 host，不带 `https://`、路径或尾斜杠；按 host 匹配，未命中回退内置规则 |
| ② 目录列表容器 | `#chapter_list` | 目录页包裹章节链接列表的容器 |
| ③ 目录条目 | `li a` | 列表容器内章节条目（通常为链接） |
| ④ 章节标题 | `h1.title` | 正文页章节标题元素 |
| ⑤ 正文容器 | `#content` | 最关键；不命中则正文为空 |
| ⑥ 段落 | `p` | 正文容器内段落元素 |
| ⑦ 下一页链接 | `.section-opt a:contains(下一页), .section-opt a:contains(下一章)` | 同章 `_2/_3` 续页自动合并；异章链接停止 |
| ⑧ 目录分页（可选） | `a:contains(下一页)`；通用示例 `select option, a.index-container-btn` | 目录多页下一页链接；留空不翻目录页 |

- **已保存规则列表**：点击回填表单；可删除单条域名规则；「恢复默认（wodushu）」清空自定义规则。
- **保存规则**：按当前域名 upsert 到 SharedPreferences（`selector_rules_json`，org.json 序列化 RuleSet）。
- **测试选择器**：输入目录页或正文页 URL，用表单临时规则解析回显——目录页显示条目数与首条标题 / URL；正文页显示标题、段落数、下一页 URL；**不写入持久化**。
- **请求间隔**：800–5000ms，默认 1500ms，保存在 `interval_ms`。
- 抓取 / 解析时按 URL host 经 `SelectorDefaults.findRule` 匹配；未命中自定义规则时使用内置默认，并在主界面提示。

## 权限清单（v0.3.0 变化）

| 权限 | 用途 |
| --- | --- |
| `INTERNET` | 目录 / 章节页面请求（v0.1 保留） |
| `ACCESS_NETWORK_STATE` | 监听默认网络可用性（onLost / onAvailable），支撑断网自动暂停与恢复提示（v0.3 新增） |
| `FOREGROUND_SERVICE` | 启动批量前台服务 |
| `FOREGROUND_SERVICE_DATA_SYNC` | dataSync 类型前台服务 |
| `POST_NOTIFICATIONS` | 批量进度 / 完成通知（API 33+ 运行时申请，拒绝不阻断） |

另有系统自动生成的 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`，无需手配。

## 已知限制与环境说明

- 站点页面结构改版后选择器可能失配，需在选择器配置页调整；本工程不对任何站点的可用性作保证。
- 样本中 TXT 下载接口已关闭（`TXT下载已关闭`），应用不调用该接口。
- 未做阅读器、EPUB、云端、账号、验证码绕过与并发；大章节分页受 `maxChapterPages=50` 保护上限约束。
- 批量断点续抓基于本机 Room 数据库；卸载应用或清除数据后历史状态丢失。
- 本机构建下载依赖走代理，代理账号密码**未写入**任何工程文件或源码包。
- 测试样本位于 `app/src/test/resources/samples/`（v0.3.1 共 8 个 fixture：5 个 wodushu 旧样本 + 3 个 xyyuedu 样本），单测全程无网络。
- 本次未在真机上做端到端批量抓取实测；批量服务、通知与 Room 链路以编译通过 + JVM 单测覆盖为准，真机表现需另行验证。

## 本机构建与测试真实结果

- 执行命令：
  - `./gradlew :app:testDebugUnitTest --max-workers=2 --no-daemon`
  - `./gradlew :app:assembleDebug --max-workers=2 --no-daemon`
- 单元测试：**72 个用例，0 失败，0 错误，0 跳过**（14 个测试类）：

  | 测试类 | 用例数 |
  | --- | --- |
  | BatchPauseResumeTest | 6 |
  | BatchStateMachineTest | 8 |
  | CatalogFilterTest | 6 |
  | CatalogParserTest | 3 |
  | ChapterCrawlerPaginationTest | 3 |
  | ChapterParserTest | 2 |
  | MultiTxtExportTest | 4 |
  | NetworkClassifierTest | 5 |
  | RangeLocatorTest | 9 |
  | SelectorDefaultsTest | 4 |
  | SelectorTextCodecTest | 6 |
  | TextCleanerTest | 7 |
  | TxtExporterTest | 4 |
  | UrlUtilsTest | 5 |

- 构建结果：`assembleDebug` **BUILD SUCCESSFUL**；APK 路径 `app/build/outputs/apk/debug/app-debug.apk`，大小 **7,226,807 字节（约 6.89 MiB）**。
- badging / 清单核对：`package=textbooks.debugs.li`、`versionName=0.3.0`、`versionCode=3`、`minSdk=24`、`targetSdk=34`、`compileSdk=34`；权限 `INTERNET / ACCESS_NETWORK_STATE / FOREGROUND_SERVICE / FOREGROUND_SERVICE_DATA_SYNC / POST_NOTIFICATIONS`（+ 系统动态接收器权限）；启动页 `ui.compliance.ComplianceActivity`；`MainActivity`、`SelectorConfigActivity`、`TutorialActivity` 已注册；`BatchCrawlService`（`foregroundServiceType=dataSync`）已注册；FileProvider authority `textbooks.debugs.li.fileprovider` 保持不变。
- v0.3.0 集成阶段修复的主要问题：
  1. `BatchCrawlService` 中网络回调基类误导入为不存在的 `android.net.NetworkCallback`，改为 `android.net.ConnectivityManager.NetworkCallback`（修复 `NetworkCallback` 未解析、`onAvailable/onLost` 不构成 override、`register/unregisterNetworkCallback` 类型不匹配）；
  2. `onStartCommand` 为 block body 的 `Int` 返回函数，`when` 语句后补 `return START_NOT_STICKY`；
  3. 其余编译、KSP / Room 注解处理、Manifest 合并、ViewBinding 与资源合并一次通过；本轮未改动 `core/**` 与 `app/src/test/**`。
- v0.3.0 集成核验修复：
  1. 章节循环改为手动下标 `while` 循环：网络失败 requeue 后同轮等待恢复，恢复后 `continue` 同一章重试、不推进下标；手动暂停仍在循环顶部等待，恢复后推进下一章；
  2. 断网自动暂停时主界面横幅同步提示断开与恢复后继续；网络恢复后横幅提示点击继续；自动恢复 / 手动恢复后重发快照并刷新通知 Action 与文案；
  3. 导入结果改为结果对话框：逐块列出解析错误（行号 / 字段）与默认补齐字段清单，成功 / 跳过 / 错误数量一并展示；
  4. 跳转序号无效或目标不存在时给出一次性提示「请输入有效序号，如 123 或 第123章」；
  5. 编译适配：`getOrNull` 的 `run { continue }` 改为 `if` 分支（避免 inline lambda 内 break/continue 实验特性）；`ImportResult`/`ParsedRuleBlock` 为包级顶层类型，修正导入限定名。
- v0.2.0 阶段已固化的修复：`BatchUiState` 默认值改字面量；私有方法 suspend / 协程上下文梳理；`getString` 可变参数重载；分享 lambda 改 if/else 结构；清理未使用变量与告警。
- v0.1 阶段已固化的修复：KDoc 方括号链接语法解析错误、`lifecycleScope` 导入缺失、AGP 8 开启 `buildConfig true`、`CrawlError.message` 多余 Elvis 告警清理。

### v0.3.1 本机构建与测试结果

- 单元测试：`:app:testDebugUnitTest` **BUILD SUCCESSFUL**；**17 个测试类、81 用例，0 失败 / 0 错误 / 0 跳过**。既有 72 用例保持全绿，新增 `CharsetSnifferTest`（6）、`ChapterParserXyyTest`（2）、`CatalogParserXyyTest`（1）。
  | 测试类 | 用例数 |
  | --- | --- |
  | BatchPauseResumeTest | 6 |
  | BatchStateMachineTest | 8 |
  | CatalogFilterTest | 6 |
  | CatalogParserTest | 3 |
  | CatalogParserXyyTest | 1 |
  | ChapterCrawlerPaginationTest | 3 |
  | ChapterParserTest | 2 |
  | ChapterParserXyyTest | 2 |
  | CharsetSnifferTest | 6 |
  | MultiTxtExportTest | 4 |
  | NetworkClassifierTest | 5 |
  | RangeLocatorTest | 9 |
  | SelectorDefaultsTest | 4 |
  | SelectorTextCodecTest | 6 |
  | TextCleanerTest | 7 |
  | TxtExporterTest | 4 |
  | UrlUtilsTest | 5 |
- 构建结果：`assembleDebug` **BUILD SUCCESSFUL**；APK 路径 `app/build/outputs/apk/debug/app-debug.apk`，大小 **7,097,899 字节（约 6.77 MiB）**。
- badging / 清单核对：`package=textbooks.debugs.li`、`versionName=0.3.1`、`versionCode=4`、`minSdk=24`、`targetSdk=34`、`compileSdk=34`；权限 `INTERNET / ACCESS_NETWORK_STATE / FOREGROUND_SERVICE / FOREGROUND_SERVICE_DATA_SYNC / POST_NOTIFICATIONS`（+ 系统动态接收器权限 `textbooks.debugs.li.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`），与 v0.3.0 一致；启动页 `ui.compliance.ComplianceActivity`；`MainActivity`、`SelectorConfigActivity`、`TutorialActivity` 已注册；`BatchCrawlService`（`foregroundServiceType=dataSync`）已注册；FileProvider authority `textbooks.debugs.li.fileprovider` 保持不变。

## 工程结构

```
WoduChapterSpider/
├── app/
│   ├── build.gradle
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/textbooks/debugs/li/
│       │   ├── App.kt
│       │   ├── core/          # 纯 Kotlin/JVM 引擎（模型/选择器/网络分类/编码探测/解析/抓取/区间/批量状态机/目录过滤/选择器编解码/导出）
│       │   ├── data/
│       │   │   ├── prefs/       # SharedPreferences、SelectorStore Android 实现
│       │   │   ├── db/         # Room 实体 / DAO / AppDatabase（v0.2）
│       │   │   ├── batch/      # BatchRepository / BatchController / BatchCrawlService / 状态映射（v0.2，v0.3 暂停/续抓/网络回调）
│       │   │   └── export/      # SAF 写入与分享
│       │   ├── ui/            # compliance / main（含批量）/ selector / tutorial
│       │   └── util/           # 文件名、FileProvider authority、错误映射
│       └── res/              # layout / layout-land / layout-sw600dp / values / drawable / xml
│   └── src/test/             # JVM 单测与 samples fixture
├── presets/                  # 选择器规则预设（v0.3.1：xyyuedu《盛夏的方程式》）
├── gradle/wrapper/
├── settings.gradle / build.gradle / gradle.properties
└── README.md
```
