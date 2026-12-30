# WoduChapterSpider v0.2.0 迭代契约（冻结，A/B 并行遵守）

> 在现有 v0.1.0 工程上增量修改，**不得新建工程、不得丢失已有功能**（启动合规页+robots、单章抓取+分页合并+只读预览+SAF 单章导出+分享、选择器配置页增删改/恢复默认/测试、目录辅助回填、28 个既有单测）。
> 项目根：`/home/user/Doubao/chats/38459605963783426/AnTools-WoduSpider/WoduChapterSpider`
> 环境：JDK17 `/home/user/android/jdk-17.0.21.1+2`；SDK `/home/user/android-sdk`；Gradle 8.7（wrapper 已生成、dist 已缓存；本机另有 `/home/user/tools/gradle-8.7`）；内存 3.9GiB，构建用 `--max-workers=2 --no-daemon`；代理仅可经命令行 GRADLE_OPTS 传入，**禁止写入任何工程文件**。
> 本轮两大需求：①选择器教程（App 内、离线、可滚动）；②爬取范围三模式（单章/指定范围/全量）+ 前台服务批量 + Room 持久化 + 进度/停止/断点续抓 + 多章合并 TXT 导出。

## 0. 分工与边界（并行阶段）

- **A（core 扩展 + 单测）** 拥有：`app/src/main/java/textbooks/debugs/li/core/**`、`app/src/test/**`。只新增/修改 core 与测试；不得改 `app/build.gradle`、根 gradle、AndroidManifest、res、ui/data/util。core 保持纯 Kotlin/JVM，禁止 `import android.*`。既有 28 个测试必须保持全绿，既有 core 公开签名不得破坏（只允许新增与向后兼容扩展）。
- **B（Android 实现）** 拥有：根 `build.gradle`、`app/build.gradle`、`AndroidManifest.xml`、`app/src/main/java/textbooks/debugs/li/{App.kt,ui,data,util}/**`、`app/src/main/res/**`。按本契约 §2 的 core 新签名编码（A 并行实现，集成阶段统一构建修复）；不得修改 `core/**` 与 `app/src/test/**`。
- **集成阶段（A、B 完成后由 B 续做）**：跑测试与构建、修复、更新 README、打 v0.2.0 zip 与 APK、自检并回报；不调用 present_files（Organizer 交付）。

## 1. 版本与构建配置（B）

- `app/build.gradle`：`versionCode 2`、`versionName "0.2.0"`；保留现有全部依赖与 `buildFeatures { viewBinding true; buildConfig true }`。
- 根 `build.gradle` plugins 增加：`id 'com.google.devtools.ksp' version '1.9.24-1.0.20' apply false`；`app/build.gradle` plugins 增加 `id 'com.google.devtools.ksp'`。
- 新增依赖：
  - `implementation 'androidx.room:room-runtime:2.6.1'`
  - `implementation 'androidx.room:room-ktx:2.6.1'`
  - `ksp 'androidx.room:room-compiler:2.6.1'`
- 不引入 WorkManager、Compose、Glide、Timber、EPUB 库。

## 2. core 新增 API（A 实现，B 只调用；包名 `textbooks.debugs.li.core`）

### 2.1 `core/range/RangeLocator.kt`
```kotlin
data class RangeSelection(
    val startIndex: Int,            // 0-based 含
    val endIndex: Int,              // 0-based 含
    val chapters: List<ChapterLink>,// all.subList(startIndex, endIndex+1)
    val startInput: String,
    val endInput: String,
    val warnings: List<String>
)
sealed class RangeResult {
    data class Ok(val selection: RangeSelection) : RangeResult()
    data class Invalid(val message: String) : RangeResult()
}
object RangeLocator {
    // 1-based 目录序号；越界 Invalid；start>end 自动交换并加 warning
    fun byIndex(all: List<ChapterLink>, startNumber: Int, endNumber: Int): RangeResult
    // URL 按 chapterId（UrlUtils.extractChapterId）定位；任一找不到 Invalid（说明是起点还是终点）；自动交换
    fun byUrls(all: List<ChapterLink>, startUrl: String, endUrl: String): RangeResult
    // 统一入口：每个输入独立解析（含 http 或 /read/ 视为 URL，否则提取首个整数，支持 "第1章"/"1"/"10"）；
    // 两个输入都为空 Invalid；任一无法定位 Invalid；解析后按 index 排序交换，warnings 记录交换/混合方式
    fun locate(all: List<ChapterLink>, startInput: String?, endInput: String?): RangeResult
    fun parseNumber(input: String?): Int?
}
```

### 2.2 `core/batch/BatchStateMachine.kt`
```kotlin
enum class ChapterStatus { PENDING, RUNNING, SUCCESS, FAILED, SKIPPED }
data class BatchChapterState(
    val index: Int,
    val link: ChapterLink,
    val status: ChapterStatus,
    val error: String? = null,
    val wordCount: Int = 0
)
data class BatchProgress(
    val total: Int,
    val currentIndex: Int,
    val currentTitle: String?,
    val success: Int, val failed: Int, val skipped: Int, val pending: Int,
    val running: Boolean, val stopRequested: Boolean, val finished: Boolean,
    val chapters: List<BatchChapterState>
)
class BatchStateMachine {
    constructor(total: Int)
    constructor(chapters: List<ChapterLink>)
    fun seed(index: Int, status: ChapterStatus, error: String? = null, wordCount: Int = 0) // 断点续抓预置
    fun markRunning(index: Int)
    fun markSuccess(index: Int, wordCount: Int)
    fun markFailed(index: Int, error: String)
    fun markSkipped(index: Int)
    fun requestStop()
    fun isStopRequested(): Boolean
    // 顺序返回下一个待处理 index：PENDING 或 FAILED（includeFailed=true 时重试失败章）；SUCCESS/SKIPPED 跳过；无则 null
    fun nextPendingIndex(includeFailed: Boolean = true): Int?
    fun chapterState(index: Int): BatchChapterState
    fun snapshot(currentIndex: Int = -1, currentTitle: String? = null,
                 running: Boolean = false, finished: Boolean = false): BatchProgress
}
```
计数在 snapshot 内由 states 实时统计；状态迁移仅允许合理流转（如 RUNNING→SUCCESS/FAILED；PENDING→RUNNING；SUCCESS 不可再改，除非 seed）。

### 2.3 `core/export/TxtExporter.kt` 增量（保留现有单章 API 不变）
```kotlin
data class MissingChapter(val index: Int, val title: String, val url: String)
sealed class MultiExportItem {
    data class Content(val chapter: ChapterContent) : MultiExportItem()
    data class Missing(val index: Int, val title: String, val url: String) : MultiExportItem()
}
object TxtExporter {
    // 现有 buildSingleTxt/toUtf8BomBytes/... 保留
    fun buildMultiTxt(bookTitle: String?, sourceUrl: String, exportedAtEpochMs: Long,
                      items: List<MultiExportItem>): String
    // 便捷重载：chapters 与 missing 按 index 合并排序后渲染
    fun buildMultiTxt(bookTitle: String?, sourceUrl: String, exportedAtEpochMs: Long,
                      chapters: List<ChapterContent>, missing: List<MissingChapter> = emptyList()): String
}
```
多章格式：复用 `buildHeader` 头部（书名/来源/导出时间/DECLARATION）；每个成功章：`\n\n{title}\n\n{paragraphs.joinToString("\n\n")}\n`；缺失章：`\n\n{title}\n\n【本章未成功抓取，已跳过】来源：{url}\n`；章节以标题行分隔、段落空行；最终仍由 `toUtf8BomBytes` 加 BOM。

### 2.4 A 的新增单测（`app/src/test/java/textbooks/debugs/li/`，无网络，复用 samples fixture）
- `RangeLocatorTest`：用 CatalogParser 解析 samples 两页（或 page1 100 条）；byIndex(1,10)→0..9 且首末标题正确；byUrls 起点 48009699、终点 48009915；反序 URL 自动交换+warning；越界序号 Invalid；未知 URL Invalid；`locate` 混合「第1章」+URL；parseNumber 各形态。
- `BatchStateMachineTest`：初始计数；markRunning/Success/Failed；nextPendingIndex 跳过 SUCCESS、默认重试 FAILED、includeFailed=false 跳过 FAILED；requestStop 标志；seed 续抓场景（预置 3 SUCCESS/1 FAILED/其余 PENDING，nextPendingIndex 指向 FAILED）；snapshot 计数与 finished。
- `MultiTxtExportTest`：两章 Content + 一个 Missing 按 index 交错；BOM 头；头部四字段+声明；章节标题分隔；缺失占位文案；空 items 仍含头部；段落 `\n\n` 分隔。
- 既有 7 个测试类 28 用例保持全绿（如确需微调断言，必须在回报中说明原因）。

## 3. Android 实现规格（B）

### 3.1 权限与 Manifest
- 新增权限：`android.permission.FOREGROUND_SERVICE`、`android.permission.FOREGROUND_SERVICE_DATA_SYNC`、`android.permission.POST_NOTIFICATIONS`（仅声明，运行时在 API33+ 申请）。
- 注册服务：
```xml
<service android:name=".data.batch.BatchCrawlService"
    android:exported="false" android:foregroundServiceType="dataSync" />
```
- 注册 `ui.tutorial.TutorialActivity`（exported=false）；保留现有 ComplianceActivity(LAUNCHER)、MainActivity、SelectorConfigActivity、FileProvider。
- 权限清单最终仅：INTERNET、FOREGROUND_SERVICE、FOREGROUND_SERVICE_DATA_SYNC、POST_NOTIFICATIONS（外加 androidx 自动生成的 DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION）。

### 3.2 Room（`data/db/`，KSP）
- `AppDatabase`（version=1, exportSchema=false），单例；`fallbackToDestructiveMigration()` 可接受（v0.1.0 无库，无升级数据）。
- 实体：
  - `BookEntity(id: String PK, url: String, title: String?, totalChapters: Int, crawledChapters: Int, failedChapters: Int, updatedAt: Long)`
  - `ChapterEntity(id: String PK, bookId: String, index: Int, title: String, url: String, state: Int, retryCount: Int, errorMsg: String?, wordCount: Int, pageCount: Int, updatedAt: Long)`（state: 0 待抓/1 抓取中/2 成功/3 失败/4 跳过）
  - `ChapterContentEntity(chapterId: String PK, content: String, wordCount: Int, pageCount: Int, fetchedAt: Long)`
- DAO：upsert 书籍/章节/正文；按 bookId+index 有序查询章节；按 state 计数；查询正文；更新状态。
- `data/batch/BatchRepository.kt`：封装 DAO + 网络（CatalogCrawler/ChapterCrawler/HttpPageFetcher/SelectorStore），提供 `ensureBook`、`saveCatalog(bookId, links)`、`loadChapters(bookId)`、`seedMachine(bookId, machine)`、`markRunning/Success/Failed`、`getContent(chapterId)`、`exportItems(bookId, indices)` 等；所有 DB 操作在 IO 调度器。

### 3.3 批量控制器与前台服务（`data/batch/`）
- `BatchController`（object 单例）：持有 `MutableStateFlow<BatchProgress?>`、当前 Job、`start(...)`/`stop()`/`isRunning`；UI 与 Service 共用同一状态源；停止标志写入 core `BatchStateMachine.requestStop()`。
- `BatchCrawlService`：
  - `onStartCommand` 处理 ACTION_START（extras：bookId、catalogUrl、startIndex、endIndex、intervalMs、mode）与 ACTION_STOP；
  - 创建通知渠道 `batch_progress`（IMPORTANCE_LOW，名称「章节抓取进度」）；`startForeground` 带 dataSync 类型与进度通知（当前 x/total、标题、成功/失败/跳过；含「停止」Action，PendingIntent 回传 ACTION_STOP）；
  - 服务内 `CoroutineScope(SupervisorJob() + Dispatchers.IO)` 串行循环：按区间/续抓队列逐章处理；每章先 `markRunning`→`ChapterCrawler.crawl`（规则取自 SelectorStore 按域名匹配，fetcher 用 HttpPageFetcher，间隔 `intervalMs.coerceAtLeast(800)`）；成功写 ChapterContentEntity + state=2，失败（CrawlException/异常）写 state=3+errorMsg；章间 `delay`；每步更新 BatchController 与通知；检查 stopRequested 及时退出；
  - 结束：更新 BookEntity 计数、发完成通知、`stopSelf`；停止动作：controller.stop() + 循环退出后 stopSelf。
  - 断点续抓：启动时从 Room 载入该 bookId 章节并 seed 进 machine；SUCCESS/SKIPPED 跳过，PENDING/FAILED 处理（FAILED 重试，受 fetcher 3 次退避与章节级重试计数约束，避免无限重试：章节级最多重试 3 轮，仍失败保持 FAILED）。
- 单章模式仍走现有 MainViewModel 轻量协程路径，**不经过 Service**。

### 3.4 主界面三模式（`ui/main/`，布局 `activity_main.xml` 改造，保留单章现有控件与逻辑）
- 顶部「爬取范围」RadioGroup：单章（默认）/ 指定范围 / 全量。
- **单章面板**：保持现有 URL 输入、抓取本章、结果卡片、只读预览、SAF 导出、分享、取消。
- **指定范围面板**：目录页 URL 输入 +「解析目录」按钮；起止输入（各一个 EditText，接受序号或章节 URL，hint 写明「如 1 或 第1章，或粘贴章节 URL」）；「解析目录」后用 CatalogCrawler 得到有序去重列表并入库、展示在可滚动 RecyclerView（序号/标题/状态/字数，条目带「设为起点」「设为终点」按钮）；「开始抓取」按 RangeLocator.locate 结果取区间；区间非法时用 Invalid.message 提示。
- **全量面板**：目录 URL +「解析目录」+「开始全量」（区间=全部章节）；同样展示列表与进度。
- **批量进度卡片**（范围/全量模式可见）：当前章节序号/总数、当前标题、成功/失败/跳过计数、ProgressBar（determinate）、「开始」「停止」按钮；批量结果列表复用 CatalogAdapter 扩展状态显示；完成后显示「导出合并 TXT」（SAF CreateDocument，文件名 `书名_范围_yyyyMMdd_HHmm.txt`）与「分享」；列表条目提供「导出本章」按钮（从 Room 取正文，无正文则提示未成功）。
- **开始前合规二次确认**：批量开始弹 AlertDialog，文案含「仅限个人学习、不商用不传播、遵守 robots 与服务条款、默认低速串行（1500ms，下限 800ms）」，按钮「确认开始」/「取消」；确认后在 API33+ 用 `registerForActivityResult(RequestPermission())` 申请 POST_NOTIFICATIONS；拒绝时 Snackbar 提示通知可能不显示但仍可开始（Service 照常运行）。
- `BatchViewModel`（AndroidViewModel）：观察 BatchController.flow、目录解析状态、RangeResult；提供 parseCatalog/startBatch/stopBatch/exportMerged/exportChapter；旋转屏幕由 ViewModel 与 Service 共同保证不中断（Service 独立于 Activity）。
- 导出合并：`TxtExporter.buildMultiTxt` 组装 items（区间内 SUCCESS→Content；其余→Missing 占位），`SafWriter` 写 `toUtf8BomBytes`，`ShareHelper` 分享；单章导出沿用现有路径。

### 3.5 选择器教程（`ui/tutorial/TutorialActivity.kt` + `res/layout/activity_tutorial.xml`）
- 入口：SelectorConfigActivity 顶部「选择器教程」按钮（卡片/按钮均可），点击打开 TutorialActivity；返回键回到配置页。
- 纯原生离线布局：ScrollView + 纵向 LinearLayout，内容来自 strings.xml（或代码内常量），不使用 WebView/网络。
- 必须覆盖 8 个字段：①域名（只填 host，不带 https://、路径、尾斜杠；按 host 匹配，未命中回退默认）；②目录列表容器（默认 `#chapter_list`，圈定大容器防误抓推荐位）；③目录条目（默认 `li a`，取其内 `<a>` 链接与文字）；④章节标题（默认 `h1.title`）；⑤正文容器（默认 `#content`，最关键，填错会抓到杂讯或正文为空）；⑥段落（默认 `p`）；⑦下一页链接（内置实际值 `.section-opt a:contains(下一页), .section-opt a:contains(下一章)`，说明同章 `_2/_3` 续页自动合并、异章链接停止；需求文案中的 `.section-opt a:contains(下一页)` 作为简写示例）；⑧目录分页（可选，仅目录辅助入口；通用示例 `select option, a.index-container-btn`，本机 wodushu 内置值为 `a:contains(下一页)`，样本实测）。
- 另含：浏览器「检查/元素审查」定位方法（右键检查、复制 selector、优先 #id/.class）；用「测试选择器」回显标题/段落数/下一页 URL（目录 URL 回显条目数）验证；保存后按域名生效；常见问题排查（SELECTOR_MISS/选择器未命中、正文为空、段落数 0、分页不合并/误并）。
- SelectorConfigActivity 的「测试选择器」对目录 URL 必须回显命中条目数（核对现有实现，不足则修）。

### 3.6 资源与文案
- 全部新增文案入 `values/strings.xml`（中文）；通知渠道名、批量状态、教程正文、合规对话框、权限说明。
- 布局沿用现有 Material3 主题与 ViewBinding；新增图标用 vector，不引用不存在的 PNG。

## 4. 集成与交付（A、B 完成后由 B 续做）

1. `export JAVA_HOME=/home/user/android/jdk-17.0.21.1+2; export PATH=$JAVA_HOME/bin:$PATH`；在项目根用 `./gradlew :app:testDebugUnitTest --max-workers=2 --no-daemon` 与 `./gradlew :app:assembleDebug --max-workers=2 --no-daemon` 真实构建；失败修复到 BUILD SUCCESSFUL，不得伪造。
2. 核对 APK：`aapt2 dump badging` 显示 versionName=0.2.0/versionCode=2、minSdk24/targetSdk34、权限含 INTERNET/FOREGROUND_SERVICE/FOREGROUND_SERVICE_DATA_SYNC/POST_NOTIFICATIONS、启动页仍为 ComplianceActivity、BatchCrawlService 已注册。
3. 更新 `README.md` 到 v0.2.0：三模式用法、前台服务与 dataSync 类型、POST_NOTIFICATIONS 权限说明、断点续抓/失败重试、多章合并导出与缺失占位、选择器教程入口、Room 存储、权限清单变化、本机测试/构建真实结果（测试数、APK 大小）、已知限制（无真机实测、无阅读器/EPUB/云端/账号/验证码绕过）。
4. 打包 `/home/user/Doubao/chats/38459605963783426/AnTools-WoduSpider/WoduChapterSpider-v0.2.0-src.zip`：顶层 `WoduChapterSpider/` + `samples/`；排除 build/、.gradle/、.work/、local.properties、*.apk、*.iml、.idea/、captures/；含 gradle-wrapper.jar、gradlew(0755)、全部源码/测试/README；`unzip -l` 自检；扫描无代理账号密码、无 local.properties。
5. 不调用 present_files；回报：测试结果、APK 路径与大小、修复清单、README/zip 路径、遗留问题。

## 5. 不变红线

- 仍不做：阅读器（字号/背景/夜间/翻页/进度）、EPUB、云端、账号、发布传播、验证码绕过、登录破解、并发轰炸；批量严格串行、默认 1500ms、下限 800ms、失败退避最多 3 次、429/503 读 Retry-After、单章分页 50 页保护。
- 保留 v0.1.0 全部既有功能与合规基线（启动同意页、robots 仅提示、TXT 声明头、个人学习不商用不传播）。
- 不删除上级 `samples/` 与 `爬虫方案-Android-Kotlin.md`；不把 samples 放进 main assets。
