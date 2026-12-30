# WoduChapterSpider v0.3.0 迭代契约（冻结，A/B 并行遵守）

> 在已交付 v0.2.0 工程上增量修改，**不得新建工程、不得丢失 v0.2.0 功能**（单章/指定范围/全量、前台服务 BatchCrawlService、Room 三表续抓、选择器配置与内置教程、SAF 单章/合并导出、合规同意页与 robots 检查、49 个既有单测）。
> 项目根：`/home/user/Doubao/chats/38459605963783426/AnTools-WoduSpider/WoduChapterSpider`
> 环境：JDK17 `/home/user/android/jdk-17.0.21.1+2`；SDK `/home/user/android-sdk`；Gradle 8.7 wrapper 已缓存；内存 3.9GiB，构建 `--max-workers=2 --no-daemon`；代理仅命令行 GRADLE_OPTS，禁止写入工程文件。
> 五项需求：①批量暂停/继续；②断网自动暂停+恢复提示（不自动续抓）；③选择器文本批量导入/导出；④目录列表搜索/跳转；⑤横屏双栏布局。

## 0. 分工与边界（并行阶段）

- **A（core + 单测）** 拥有 `core/**` 与 `app/src/test/**`；纯 Kotlin/JVM，禁止 `import android.*`；既有 49 测试必须全绿，既有公开签名只允许向后兼容扩展。
- **B（Android）** 拥有根 `build.gradle`、`app/build.gradle`、`AndroidManifest.xml`、`app/src/main/java/textbooks/debugs/li/{App.kt,ui,data,util}/**`、`app/src/main/res/**`；按本契约 §2 新签名编码，不得改 `core/**` 与 `app/src/test/**`。
- **集成阶段（A、B 完成后 B 续做）**：跑测试与 assembleDebug、修复、更新 README、打 v0.3.0 zip/APK、自检回报；不调用 present_files。

## 1. 版本与 Manifest（B）

- `app/build.gradle`：`versionCode 3`、`versionName "0.3.0"`；其余依赖/插件不变（KSP 1.9.24-1.0.20、Room 2.6.1、OkHttp 4.12.0、Jsoup 1.17.2 等）。
- `AndroidManifest.xml`：新增 `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />`（网络状态监听；INTERNET 已有）；不新增 Service/Activity（教程页、选择器页、批量服务均已存在，仅改代码与布局）。

## 2. core 新增/扩展 API（A 实现，B 调用）

### 2.1 批量状态机扩展（`core/batch/BatchStateMachine.kt`）
```kotlin
enum class PauseReason { USER, NETWORK_DOWN }
// BatchProgress 追加带默认值字段（不破坏既有构造调用）：
//   val paused: Boolean = false, val pauseReason: PauseReason? = null
class BatchStateMachine {
    fun pause(reason: PauseReason)          // 仅 RUNNING/未停止时有效；stopRequested 优先
    fun resume()                             // 清除 paused/pauseReason；stopRequested 仍为 true 时不恢复
    fun isPaused(): Boolean
    fun pauseReason(): PauseReason?
    // 网络异常回退：RUNNING/FAILED -> PENDING，清空 error，不改变 retryCount（由仓储层处理计数）
    fun requeue(index: Int)
    // 既有 requestStop/isStopRequested/nextPendingIndex/seed/mark*/snapshot 保留
}
```
语义：暂停是协作式的——当前章节允许跑完，之后 `nextPendingIndex` 在 paused 时返回 null（服务循环等待）；停止优先级高于暂停；`resume()` 后队列从断点继续；`requeue` 用于断网当前章回到待抓。

### 2.2 网络错误分类（`core/net/NetworkClassifier.kt`）
```kotlin
object NetworkClassifier {
    fun isNetworkError(t: Throwable?): Boolean
    fun isNetworkError(message: String?): Boolean
}
```
规则：沿 cause 链判断；`CrawlException`（含 HTTP 错误包装）仅当 `error.kind == CrawlError.Kind.NETWORK` 时为 true（HTTP 4xx 除 429、SELECTOR_MISS、EMPTY_CONTENT、PAGE_LIMIT、PARSE 均为 false）；其余 `java.io.IOException` 子类（UnknownHostException、SocketTimeoutException、ConnectException、SSLException、SocketException 等）为 true；非 IO 异常（IllegalStateException、解析异常等）为 false。

### 2.3 选择器文本编解码（`core/selector/SelectorTextCodec.kt`）
```kotlin
data class ParsedRuleBlock(
    val lineRange: IntRange,
    val rawDomain: String?,
    val rule: SelectorRule?,
    val errors: List<String>,
    val filledFields: List<String>   // 用默认值补齐的字段中文名
)
data class ImportResult(
    val blocks: List<ParsedRuleBlock>,
    val rules: List<SelectorRule>,
    val errors: List<String>        // 全局/逐块错误明细（含行号/字段）
)
object SelectorTextCodec {
    fun parse(text: String, defaultRule: SelectorRule = SelectorDefaults.WODUSHU_RULE): ImportResult
    fun export(rule: SelectorRule): String
    fun export(rules: List<SelectorRule>): String
    fun normalizeDomain(input: String): String
}
```
文本格式（教程与导入框占位提示一致）：
- 块分隔：单独一行 `---`（≥3 个连字符）或 `[域名]` 方括号头；`[域名]` 同时设定该块域名。
- 字段行：`键=值` 或 `键: 值`（兼容全角 `：`）；键与值 trim；空行与 `#` 开头注释行忽略。
- 键兼容：
  - 域名：`domain` / `域名`
  - 目录列表容器：`catalogContainer` / `目录列表容器选择器` / `目录列表容器`
  - 目录条目：`catalogItem` / `目录条目选择器` / `目录条目`
  - 章节标题：`titleSelector` / `章节标题选择器` / `章节标题`
  - 正文容器：`contentContainer` / `正文容器选择器` / `正文容器`
  - 段落：`paragraphSelector` / `段落选择器` / `段落`
  - 下一页链接：`nextPageSelector` / `下一页链接选择器` / `下一页链接`
  - 目录分页：`catalogPager` / `目录分页选择器` / `目录分页`
- `normalizeDomain`：trim、去 `http://`/`https://` 前缀、去首个 `/` 之后路径、去尾斜杠、小写；不剥离 `www.`。
- 域名缺失/为空 → 该块错误（第 N 行：缺少域名）；字段缺失用 `defaultRule` 对应值补齐并记入 `filledFields`；无法识别的键 → 块错误（第 N 行：未知字段 xxx）；值为空且无默认 → 错误。
- 解析容错：坏块不影响其他块；`ImportResult.rules` 仅含成功块；错误明细带行号与字段名。
- `export`：每块输出 `[domain]` 头 + 8 个中文字段 `键=值` 行（catalogPager 为空时也输出空值行或省略，解析侧均可），文件头加 `#` 注释说明；导出文本必须可被 `parse` 往返还原（同域名、同选择器）。

### 2.4 目录搜索过滤（`core/catalog/CatalogFilter.kt`）
```kotlin
object CatalogFilter {
    fun filter(chapters: List<ChapterLink>, query: String): List<ChapterLink>
    fun matches(link: ChapterLink, query: String): Boolean
    fun parseIndex(query: String): Int?   // "123"->123；"第123章"->123；其余 null
}
```
规则：query trim、去全部空白、小写；空 query 返回原列表；`parseIndex` 命中时按 1-based 序号匹配（index+1 == n），否则按标题包含匹配（小写、去空白）；可同时匹配 URL 中的 chapterId 作为兜底（可选）。纯内存、无网络。

### 2.5 A 的新增单测（无网络，复用 samples fixture 与伪造对象）
- `BatchPauseResumeTest`：pause 后 isPaused、snapshot.paused/pauseReason；resume 恢复；pause 不把章节标 FAILED、不跳章；requeue 后状态回 PENDING 且 error 清空；stop 优先于 pause；停止后已成功结果保留（状态机计数不变）。
- `NetworkClassifierTest`：UnknownHostException/SocketTimeoutException/ConnectException/SSLException/IOException → true；`CrawlException(NETWORK)` → true；`CrawlException(HTTP,404)`、`CrawlException(SELECTOR_MISS)`、`CrawlException(EMPTY_CONTENT)`、普通 IllegalStateException → false。
- `SelectorTextCodecTest`：中文键/英文键各一块；`---` 与 `[domain]` 两种分块；注释/空行；域名规范化（`https://WWW.WoduShu.com/book/159403/` → `www.wodushu.com`）；缺字段补默认且 filledFields 记录；坏块（未知键/缺域名/空值）逐块报错带行号；export→parse 往返一致；多块顺序与域名。
- `CatalogFilterTest`：序号 `123`、`第123章`、标题关键词大小写/空格、空查询全量、无匹配空列表。
- 既有 10 个测试类 49 用例保持全绿（如需微调断言须回报原因）。

## 3. Android 实现规格（B）

### 3.1 批量暂停/继续（需求 1）
- `BatchController`：StateFlow<BatchProgress?> 增加 paused/pauseReason 透传；新增 `pause(reason)`、`resume()`、`stop()`；维护 `networkRestored: StateFlow<Boolean>`（断网恢复后置 true，用户继续或重新开始后复位）；新增 `autoResumeNetwork` 偏好（SharedPreferences key `auto_resume_network`，默认 false）。
- `BatchCrawlService`：
  - 处理 ACTION_PAUSE / ACTION_RESUME（与 ACTION_STOP 并列）；`pause` 调 machine.pause(USER)，`resume` 调 machine.resume() 并复位 networkRestored。
  - 章节循环：每章开始前若 `machine.isPaused()` 进入等待循环（`delay(200)` 轮询，可被 stop 打断），暂停期间不发起任何请求、不消耗限速间隔；恢复后先 `delay(intervalMs)` 重新限速再请求下一章；当前章请求进行中不强行中断（允许跑完）。
  - 通知：渠道 `batch_progress` 不变；通知 Action 按状态切换为「暂停」或「继续」+「停止」；文案反映「已暂停（用户手动）/已暂停（网络断开）」；暂停态进度条与计数保留。
- `BatchViewModel`/`MainActivity`：进度卡按钮区在「开始/停止」基础上增加「暂停/继续」；按 BatchProgress 状态切换文案与可用态（RUNNING→暂停可用；PAUSED→继续可用；IDLE/FINISHED/STOPPED→开始）；旋转后从 ViewModel/Controller 恢复按钮态。

### 3.2 断网自动暂停（需求 2）
- `BatchCrawlService` 注册 `ConnectivityManager.NetworkCallback`（onLost/onAvailable），onDestroy 反注册；需要 ACCESS_NETWORK_STATE（§1）。
- onLost（且任务 RUNNING/PAUSED 中）：`controller.pause(NETWORK_DOWN)`，通知与 UI 提示「网络已断开，已自动暂停，恢复网络后可继续」。
- 章节请求捕获异常：用 `NetworkClassifier.isNetworkError` 判定；网络类异常 → 该章 `repo.requeue`（状态回 PENDING、errorMsg 清空、retryCount 不增加）、`machine.requeue(index)`、`controller.pause(NETWORK_DOWN)`，**不标 FAILED、不跳下一章、不消耗重试**；非网络错误（HTTP 4xx 除 429、选择器未命中、正文为空、分页超限等）走既有 markFailed/退避重试路径；429/503 仍按 Retry-After 退避，不触发断网暂停。
- onAvailable：置 `networkRestored=true`，UI/通知提示「网络已恢复，点击继续」；**不自动恢复**；仅当 `auto_resume_network=true` 且当前 pauseReason=NETWORK_DOWN 时自动 `resume()`。
- UI：批量进度区显示网络状态横幅（断网暂停 / 网络已恢复待继续）；「继续」按钮在两种暂停原因下均可用；提供「网络恢复后自动继续」开关（默认关，写入 PrefsRepository）。
- 单章模式保持现有错误提示，不接入暂停逻辑。

### 3.3 选择器导入/导出（需求 3）
- `SelectorConfigActivity` 顶部按钮行增加「导入」「导出」（与恢复默认并列）。
- 导入：对话框含多行 EditText（占位提示给出格式示例）、「解析并导入」；解析后展示结果摘要（成功 N 套、跳过/错误明细，错误含行号/字段）；对已存在域名弹冲突选择「覆盖（默认）/跳过/另存为新规则」（另存为新规则时域名可编辑，默认 `{domain}-copy`，并提示需改成真实 host 才能按域名自动匹配）；确认后经 `AndroidSelectorStore.upsertRule` 写入同一 SharedPreferences/JSON 存储，刷新规则列表，可直接点「测试选择器」。
- 导出：对话框只读多行文本框展示 `SelectorTextCodec.export(rules)`，提供「一键复制」（ClipboardManager）与关闭；导出文本可再导入往返。
- `TutorialActivity` 新增「批量导入/导出格式」小节：完整 wodushu 默认规则示例（`[www.wodushu.com]` + 8 字段）、键名对照表、注释/分块/域名规范化说明、冲突处理说明；与导入框占位提示一致。

### 3.4 目录搜索与跳转（需求 4）
- 指定范围/全量面板的目录列表顶部加：搜索 EditText（实时过滤）、结果条数 TextView、清除按钮、「跳到序号」输入框+按钮。
- `BatchViewModel` 持有 `catalogQuery` 与过滤后列表（用 `CatalogFilter.filter`）；输入即过滤（纯内存、无网络）；显示匹配条数；清空恢复完整列表；过滤态下「设为起点/终点」「导出本章」仍可用。
- 跳转：输入数字（支持 `123`/`第123章`，`CatalogFilter.parseIndex`）→ 若当前被过滤先清空查询，再在全量列表定位并 `RecyclerView.scrollToPosition`（列表提交后执行，可用 pendingScrollIndex）；找不到提示。
- 旋转屏幕后搜索词、过滤结果、范围选择由 ViewModel 恢复；Adapter 复用，保证长列表流畅。

### 3.5 横屏双栏（需求 5）
- 新增 `app/src/main/res/layout-sw600dp/activity_main.xml` 与 `app/src/main/res/layout-land/activity_main.xml`（同一套 ViewBinding ID，与默认 `layout/activity_main.xml` 完全对齐，避免缺 ID）：
  - 横屏/宽屏：水平两栏；左栏固定宽 360–420dp（sw600dp）/340dp（land），ScrollView 内放模式选择、单章控件、范围/全量输入、解析目录、开始/暂停/继续/停止、进度卡、导出/分享、搜索框；右栏为目录 RecyclerView（含搜索结果、状态、设起点/终点、导出本章）与单章结果预览区（按模式切换可见性）。
  - 竖屏默认布局保持上下堆叠不变。
  - 单章正文预览在宽屏右栏内限制最大宽度居中，避免超宽单行；进度卡与按钮在左栏合理排布。
- 旋转后状态不丢失（ViewModel/Service 已有；UI 重建后恢复搜索词、范围、进度、暂停态）。
- 所有新增文案入 `strings.xml`；图标用 vector；不新增第三方库。

## 4. 集成与交付（A、B 完成后 B 续做）

1. `export JAVA_HOME=/home/user/android/jdk-17.0.21.1+2; export PATH=$JAVA_HOME/bin:$PATH`；`./gradlew :app:testDebugUnitTest --max-workers=2 --no-daemon` 与 `./gradlew :app:assembleDebug --max-workers=2 --no-daemon` 真实执行，失败修复到 SUCCESS，不得伪造；记录测试总数（49+新增）与 APK 大小。
2. `aapt2 dump badging` 核对 versionName=0.3.0/versionCode=3、权限含 INTERNET/ACCESS_NETWORK_STATE/FOREGROUND_SERVICE/FOREGROUND_SERVICE_DATA_SYNC/POST_NOTIFICATIONS、服务与 Activity 注册、启动页不变。
3. 更新 `README.md` 到 v0.3.0：暂停/继续与停止区别、断网自动暂停/恢复提示/自动继续开关、选择器导入导出格式与示例、目录搜索/跳转、横屏双栏、ACCESS_NETWORK_STATE 权限、真实测试/构建结果、已知限制；zip 内 README 与磁盘一致。
4. 打包 `/home/user/Doubao/chats/38459605963783426/AnTools-WoduSpider/WoduChapterSpider-v0.3.0-src.zip`：顶层 `WoduChapterSpider/` + `samples/`；排除 build/、.gradle/、.work/、local.properties、*.apk、*.iml、.idea/、captures/；含 wrapper jar、gradlew(0755)、全部源码/测试/README；`unzip -l` 自检；扫描无代理密钥、无 local.properties；确认 sw600dp/land 布局与新测试类在包内。
5. 不调用 present_files；回报测试结果、APK 路径/大小/badging、修复清单、README/zip 路径、遗留问题。

## 5. 不变红线

- 仍不做阅读器、EPUB、云端、账号、验证码绕过、登录破解、并发轰炸；批量串行、默认 1500ms、下限 800ms、失败退避最多 3 轮、429/503 Retry-After、单章 50 页保护。
- 保留 v0.2.0 全部功能与合规基线（启动同意页、robots 仅提示、TXT 声明头、个人学习不商用不传播）。
- 不删除上级 `samples/` 与方案 md；不把 samples 放进 main assets；代理参数只走命令行。
