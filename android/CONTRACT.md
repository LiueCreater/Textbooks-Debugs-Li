# WoduChapterSpider 并行开发契约（冻结 v1，两个子任务共同遵守）

> 本文件是 Organizer 冻结的接口与分工契约。A（核心引擎+单测）与 B（Android 工程骨架+UI）并行开发，
> 双方只允许写自己拥有的路径，不得修改对方文件。集成阶段由后续任务统一构建修复。
> 所有路径基于 Linux 云主机，项目根：
> `/home/user/Doubao/chats/38459605963783426/AnTools-WoduSpider/WoduChapterSpider`
> 样本目录（只读，禁止修改/删除）：`/home/user/Doubao/chats/38459605963783426/AnTools-WoduSpider/samples/`

## 0. 产品定位（严格范围）

独立完整原生 Android 应用（Kotlin），不是 AnTools 插件、不是网页、不是阅读器。
本期只做：单章抓取测试 → 自动合并章节内分页 → 清洗 → 结果预览（只读 TextView）→ SAF 导出 UTF-8 TXT（含声明头）→ 分享；
App 内选择器配置（按域名多套预设、增删改、恢复默认、选择器测试）；启动合规同意 + robots.txt 检查（仅提示不阻断）；
目录页 URL 仅作「解析章节列表辅助入口」，点击条目回填 URL，不做全量批量抓取、不做前台服务/通知/断点续抓。

明确不做：批量 1386 章、前台服务、通知进度、阅读器（字号/背景/夜间/翻页/进度）、EPUB、云端、账号、发布传播、验证码绕过、登录破解、并发轰炸。

合规基线（写进 UI 与 TXT 头）：仅限个人学习、技术验证、本地存档；禁止商用、禁止二次发布/转载/传播全文；著作权归原作者与平台所有。

## 1. 环境事实（已实测，直接采用）

- JDK17：`/home/user/android/jdk-17.0.21.1+2`（构建用；系统默认 `java` 是 JDK11，AGP 8.5 需要 17，构建时必须 `export JAVA_HOME=/home/user/android/jdk-17.0.21.1+2`）。
- Android SDK：`/home/user/android-sdk`（platforms/android-34、build-tools/34.0.0、platform-tools、cmdline-tools/latest 齐全）。
- 网络：`dl.google.com`、`repo1.maven.org`、`services.gradle.org` 均可达（走代理，Gradle 需能下载 distribution 与依赖）。
- 无系统 gradle、无 `~/.gradle` 缓存；由 wrapper 下载 Gradle 8.7。
- 样本实测结构（已用脚本核对，禁止臆造）：
  - `catalog_page1.html` / `catalog_page2.html`：`<ul class="section-list fix" id="chapter_list">` 内各 100 个 `<a>`；
    条目形如 `<a href="/read/159403/48009699.html" title="十日终焉 第1章 空屋">第1章 空屋</a>`；
    page1 分页链接 `/book/159403/2/`（文本「下一页」），page2 有 `/book/159403/`（上一页）与 `/book/159403/3/`（下一页）。
  - `chapter_48009699_p1.html`：`h1.title`=「第1章 空屋」；`div#content` 内 33 个 `<p>`；
    `.section-opt` 出现两次，均含 `<a href="/read/159403/48009699_2.html"> 下一页</a>`；脚本内另有 `var nextpage = "/read/159403/48009699_2.html";`。
  - `chapter_48009699_p2.html`：33 个 `<p>`；翻页锚文本为「下一章」→ `/read/159403/48009701.html`（章节 ID 不同，本章结束）；无 `nextpage` 脚本变量。
  - `txt_api_response.txt` 内容 `TXT下载已关闭`（TXT 接口不可用，不要调用）。
  - robots.txt：`User-agent: *` / `Disallow:`（空值），协议层未禁止，但仅君子协议。

## 2. 文件归属（并行边界）

### A（核心引擎 + JVM 单测）拥有
- `app/src/main/java/textbooks/debugs/li/core/**`（全部 core 包，纯 Kotlin/JVM，禁止 import android.*）
- `app/src/test/java/textbooks/debugs/li/**`
- `app/src/test/resources/samples/**`（把上级 samples 的 5 个文件原样复制进来，文件名保持不变）
- 可在项目根下建 `.work/` 临时目录用于独立编译验证，交付前必须删除；不得修改 `app/build.gradle`、`AndroidManifest.xml`、`res/**`、根 gradle 文件。

### B（工程骨架 + Android UI）拥有
- 根：`settings.gradle`、`build.gradle`、`gradle.properties`、`gradlew`、`gradlew.bat`、`gradle/wrapper/gradle-wrapper.properties`（jar 由集成阶段 `gradle wrapper` 生成或下载，B 可先写 properties 与脚本）、`.gitignore`
- `app/build.gradle`、`app/proguard-rules.pro`、`app/src/main/AndroidManifest.xml`
- `app/src/main/java/textbooks/debugs/li/App.kt` 及 `ui/**`、`data/**`、`util/**`（不得写 `core/**`）
- `app/src/main/res/**`（layout/values/drawable/xml/mipmap 等）
- 不得修改 `app/src/test/**` 与 `core/**`。

### 集成阶段（后续任务）统一
运行 `./gradlew :app:testDebugUnitTest` 与 `:app:assembleDebug`，修复双方编译/测试问题，写 README，打包 zip，交付。

## 3. Gradle 工程规格（B 必须照此，A 不得改）

- Gradle 8.7；AGP 8.5.2；Kotlin 1.9.24；`compileSdk 34`、`minSdk 24`、`targetSdk 34`；`namespace = "textbooks.debugs.li"`；`applicationId = "textbooks.debugs.li"`；versionCode 1 / versionName "0.1.0"。
- `buildFeatures { viewBinding = true }`；`compileOptions sourceCompatibility = JavaVersion.VERSION_17`；`kotlinOptions jvmTarget = "17"`。
- 依赖（精确版本）：
  - `androidx.core:core-ktx:1.13.1`
  - `androidx.appcompat:appcompat:1.7.0`
  - `com.google.android.material:material:1.12.0`
  - `androidx.constraintlayout:constraintlayout:2.1.4`
  - `androidx.recyclerview:recyclerview:1.3.2`
  - `androidx.activity:activity-ktx:1.9.0`
  - `androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.0`
  - `androidx.lifecycle:lifecycle-runtime-ktx:2.8.0`
  - `com.squareup.okhttp3:okhttp:4.12.0`
  - `org.jsoup:jsoup:1.17.2`
  - `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1`
  - `testImplementation junit:junit:4.13.2`
  - `testImplementation org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1`
- 不引入 Room、WorkManager、Foreground Service、Timber、Compose、Glide 等。
- `gradle.properties`：`android.useAndroidX=true`、`kotlin.code.style=official`、`org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8`、`android.nonTransitiveRClass=true`。
- `local.properties`（仅本机构建用，不进 zip）：`sdk.dir=/home/user/android-sdk`。
- `app/src/main/res/xml/network_security_config.xml`：`cleartextTrafficPermitted="false"`（不放开明文，仅 HTTPS）。
- `AndroidManifest.xml`：仅申请 `android.permission.INTERNET`；不申请存储/通知/前台服务权限；`application` 设 `android:name=".App"`、`android:label="@string/app_name"`、`android:theme="@style/Theme.WoduSpider"`、`android:icon`（用 vector/adaptive 均可，确保 aapt2 可解析，minSdk24）、`android:allowBackup="true"`；注册 `.ui.compliance.ComplianceActivity`（launcher）、`.ui.main.MainActivity`、`.ui.selector.SelectorConfigActivity`；注册 FileProvider：
  `android:name="androidx.core.content.FileProvider"`，`android:authorities="${applicationId}.fileprovider"`，`android:exported="false"`，`android:grantUriPermissions="true"`，meta-data `android.support.FILE_PROVIDER_PATHS` → `@xml/file_paths`。

## 4. core 冻结 API（A 实现；B 只按此调用，不得改签名）

包根 `textbooks.debugs.li.core`。所有类纯 Kotlin，不 import android。

### 4.1 model（`core/model/Models.kt`）
```kotlin
data class ChapterLink(val title: String, val url: String)
data class ChapterContent(
    val title: String,
    val paragraphs: List<String>,
    val pageCount: Int,
    val sourceUrl: String,
    val wordCount: Int = paragraphs.joinToString("").count { !it.isWhitespace() }
)
data class CrawlSettings(
    val intervalMs: Long = 1500L,
    val minIntervalMs: Long = 800L,
    val maxRetries: Int = 3,
    val connectTimeoutSec: Long = 15L,
    val readTimeoutSec: Long = 20L,
    val maxChapterPages: Int = 50,
    val userAgent: String = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
)
data class SelectorRule(
    val domain: String,
    val catalogListSelector: String,
    val catalogItemSelector: String,
    val titleSelector: String,
    val contentSelector: String,
    val paragraphSelector: String,
    val nextPageSelector: String,
    val catalogPagerSelector: String? = null,
    val builtIn: Boolean = false
)
data class RuleSet(val rules: List<SelectorRule>, val activeDomain: String)
data class RobotsResult(
    val fetched: Boolean,
    val allowed: Boolean?,   // true 允许 / false 禁止 / null 无法获取或无法判定
    val raw: String,
    val message: String
)
data class FetchedPage(val url: String, val html: String, val code: Int = 200)
data class CrawlError(
    val kind: Kind,
    val message: String,
    val httpCode: Int? = null,
    val retryAfterSec: Long? = null,
    val cause: Throwable? = null
) {
    enum class Kind { NETWORK, HTTP, SELECTOR_MISS, EMPTY_CONTENT, PAGE_LIMIT, PARSE, CANCELLED, UNKNOWN }
}
sealed class CrawlResult<out T> {
    data class Success<T>(val value: T) : CrawlResult<T>()
    data class Failure(val error: CrawlError) : CrawlResult<Nothing>()
}
```

### 4.2 selector（`core/selector/SelectorDefaults.kt`、`SelectorStore.kt`）
```kotlin
object SelectorDefaults {
    const val DOMAIN_WODUSHU = "www.wodushu.com"
    val WODUSHU_RULE: SelectorRule  // 字段值见 §4.4
    fun defaultRule(): SelectorRule = WODUSHU_RULE
    fun findRule(rules: List<SelectorRule>, urlOrDomain: String?): SelectorRule
    // 匹配：host 完全相等，或 host 以 "."+domain 结尾；匹配不到返回 WODUSHU_RULE
}
interface SelectorStore {
    fun load(): RuleSet
    fun save(ruleSet: RuleSet)
    fun upsertRule(rule: SelectorRule, activeDomain: String)
    fun deleteRule(domain: String): RuleSet
    fun resetDefault(): RuleSet
}
```

### 4.3 net（`core/net/`）
```kotlin
object HttpFactory {
    fun create(settings: CrawlSettings): OkHttpClient  // 连接/读取超时；不强制加拦截器（拦截器由 HttpPageFetcher 加）
}
interface PageFetcher {
    @Throws(IOException::class)
    fun fetch(url: String, referer: String? = null): FetchedPage
}
class HttpPageFetcher(
    private val client: OkHttpClient,
    private val settings: CrawlSettings
) : PageFetcher {
    // 每次请求带 User-Agent、Accept-Language: zh-CN、Referer（可空）；
    // 失败指数退避重试最多 settings.maxRetries 次（1s,2s,4s 封顶）；
    // 429/503 读取 Retry-After（秒，支持数字；HTTP-date 可忽略按退避）；
    // IOException 与 429/503 重试；其余 4xx 不重试；
    // 最终失败抛 CrawlException(CrawlError(...))；HTTP 非 2xx 且不可重试同样抛 CrawlException。
}
class CrawlException(val error: CrawlError) : IOException(error.message)
```

### 4.4 parse（`core/parse/`）
```kotlin
object UrlUtils {
    fun extractChapterId(url: String): String?   // /read/159403/48009699_2.html -> 48009699
    fun extractBookId(url: String): String?       // /book/159403/ -> 159403
    fun isSameChapter(urlA: String, urlB: String): Boolean
    fun domainOf(url: String): String?            // host 小写，去开头 www. 保留？统一返回 host 原文小写
    fun resolve(baseUrl: String, href: String): String  // 相对路径补全（HttpUrl.resolve）
}
object TextCleaner {
    fun cleanParagraph(raw: String): String
    fun cleanParagraphs(raws: List<String>): List<String>
    fun joinParagraphs(paragraphs: List<String>): String  // "\n\n" 连接
}
class ChapterParser(private val rule: SelectorRule) {
    data class ParsedChapter(val title: String, val paragraphs: List<String>, val nextPageUrl: String?)
    fun parse(html: String, baseUrl: String): ParsedChapter
}
class CatalogParser(private val rule: SelectorRule) {
    fun parse(html: String, baseUrl: String): List<ChapterLink>
}
object RobotsChecker {
    suspend fun check(client: OkHttpClient, siteUrl: String): RobotsResult
    // 取 scheme://host/robots.txt；解析 User-agent/Disallow；
    // 空 Disallow => allowed=true；非空且匹配 * 或本 UA => false；
    // 网络异常/非200 => fetched=false, allowed=null, message 中文说明；不抛异常。
}
```
解析规则细节：
- `ChapterParser`：标题取 `doc.selectFirst(rule.titleSelector)?.text()?.trim()`；为空时回退 `<title>` 文本按 `_`/`-` 切分取首段并 trim。正文容器 `selectFirst(rule.contentSelector)`；段落 `container.select(rule.paragraphSelector).map { it.text() }`，经 TextCleaner 清洗并丢弃空段。下一页：`doc.select(rule.nextPageSelector).firstOrNull()?.attr("abs:href")?.takeIf { it.isNotBlank() }`；若为空，回退正则 `nextpage\s*=\s*"([^"]+)"` 并用 `UrlUtils.resolve` 补全。
- `CatalogParser`：`doc.selectFirst(rule.catalogListSelector)` 内 `select(rule.catalogItemSelector)`；href 取 `abs:href`（缺失则 resolve）；标题取 `a.text()`  trim，为空用 `attr("title")` 去掉「书名 」前缀；仅保留 href 含 `/read/` 的条目；按 url 去重保序。
- `TextCleaner.cleanParagraph`：trim；`\u00A0`→空格；删除零宽字符 `\u200B-\u200F\uFEFF`；连续空格压缩为 1 个；过滤纯导航/广告短句（以「热门推荐/加入书签/TXT下载/上一页/下一页/下一章/书首页/章节列表/网站地图」开头且长度 < 30 的段落）；不改动正文文字、不繁简转换。

### 4.5 crawl（`core/crawl/`）
```kotlin
class ChapterCrawler(
    private val fetcher: PageFetcher,
    private val settings: CrawlSettings,
    private val parserFactory: (SelectorRule) -> ChapterParser = { ChapterParser(it) },
    private val intervalMs: Long = settings.intervalMs
) {
    suspend fun crawl(
        startUrl: String,
        rule: SelectorRule,
        onPage: suspend (page: Int, accumulatedParagraphs: Int) -> Unit = { _, _ -> }
    ): CrawlResult<ChapterContent>
}
class CatalogCrawler(
    private val fetcher: PageFetcher,
    private val settings: CrawlSettings,
    private val parserFactory: (SelectorRule) -> CatalogParser = { CatalogParser(it) },
    private val intervalMs: Long = settings.intervalMs
) {
    // 辅助入口：从 firstPageUrl 起，按 catalogPagerSelector/文本「下一页」翻页，最多 14 页，
    // 每页解析去重；无下一页或 URL 重复即停；页间 delay(intervalMs)。
    suspend fun crawl(firstPageUrl: String, rule: SelectorRule,
                      onPage: suspend (page: Int, count: Int) -> Unit = { _, _ -> }): CrawlResult<List<ChapterLink>>
}
```
`ChapterCrawler.crawl` 流程：page=1 起循环（≤ settings.maxChapterPages）；`fetcher.fetch` 捕获 `CrawlException`→`Failure(error)`，其他异常→`Failure(UNKNOWN)`；解析；首页段落为空→`Failure(EMPTY_CONTENT)`；`onPage` 回调；`nextPageUrl` 为空→成功；`UrlUtils.extractChapterId(next)` 与 `extractChapterId(startUrl)` 不同→成功（本章结束，p2 情形）；相同→`delay(intervalMs)`（可取消）后继续；超过 maxChapterPages→`Failure(PAGE_LIMIT)`。成功返回 `ChapterContent(title, paragraphs, pageCount=page, sourceUrl=startUrl)`。

### 4.6 export（`core/export/TxtExporter.kt`）
```kotlin
object TxtExporter {
    const val DECLARATION = "说明：本文件仅供个人学习与技术验证使用，禁止商用、禁止二次发布或传播全文；著作权归原作者及平台所有。"
    fun formatTime(epochMs: Long): String  // yyyy-MM-dd HH:mm，Locale.CHINA
    fun buildHeader(bookTitle: String?, sourceUrl: String, exportedAtEpochMs: Long): String
    fun buildChapterText(chapter: ChapterContent): String
    fun buildSingleTxt(bookTitle: String?, chapter: ChapterContent, sourceUrl: String, exportedAtEpochMs: Long): String
    fun toUtf8BomBytes(text: String): ByteArray  // EF BB BF + UTF-8
}
```
TXT 结构（段落空行分隔）：
```
书名：<bookTitle 或 章节标题>
来源：<sourceUrl>
导出时间：<yyyy-MM-dd HH:mm>
<DECLARATION>

<章节标题>

<段落1>

<段落2>
...
```

### 4.7 默认规则值（§4.4 引用，B 的「恢复默认」与 A 的单测共用）
```kotlin
SelectorRule(
    domain = "www.wodushu.com",
    catalogListSelector = "#chapter_list",
    catalogItemSelector = "li a",
    titleSelector = "h1.title",
    contentSelector = "#content",
    paragraphSelector = "p",
    nextPageSelector = ".section-opt a:contains(下一页), .section-opt a:contains(下一章)",
    catalogPagerSelector = "a:contains(下一页)",
    builtIn = true
)
```

## 5. UI 契约（B 实现）

### 5.1 页面与流程
1. **ComplianceActivity（launcher）**：首次（SharedPreferences `compliance_accepted=false`）展示免责声明全文（个人学习/不商用/不传播/尊重版权/robots 仅提示），CheckBox 勾选后「同意并进入」按钮才可用；进入时 `lifecycleScope` 异步 `RobotsChecker.check(HttpFactory.create(settings), "https://www.wodushu.com/")`，结果卡片显示「允许/禁止/无法获取」+ raw 摘要（小字可滚动），仅提示不阻断；已同意则直接跳转 MainActivity。
2. **MainActivity**：
   - 顶部常驻合规小字条；
   - URL 输入框默认 `https://www.wodushu.com/read/159403/48009699.html`；按钮：抓取本章、解析目录(辅助)、选择器配置；
   - 进度条 + 状态文本（含分页进度 `第 x 页 / 已累计 n 段`）；
   - 结果卡片：章节标题、字数、段落数、分页数、状态/可读错误（网络异常/HTTP 码/选择器未命中/正文为空/分页超限/已取消）；
   - 只读预览：`ScrollView` + `TextView`（仅结果预览，禁止字号/背景/翻页等阅读器功能），正文段落空行分隔；
   - 「导出 TXT」：`ActivityResultContracts.CreateDocument("text/plain")`，建议文件名 `章节标题_yyyyMMdd_HHmm.txt`；`ContentResolver.openOutputStream(uri)` 写入 `TxtExporter.toUtf8BomBytes(...)`；成功提示并提供「分享」（先写 `cacheDir/exports/` 临时文件，`FileProvider.getUriForFile` + `ACTION_SEND` type text/plain + `FLAG_GRANT_READ_URI_PERMISSION`）；
   - 「解析目录(辅助)」：粘贴目录页 URL → `CatalogParser`（按域名匹配规则）→ 列表（RecyclerView 或 LinearLayout）显示序号+标题，点击条目把 URL 回填输入框，不自动抓取；
   - `MainViewModel`（`ViewModel` + `StateFlow<MainUiState>`），抓取在 `viewModelScope` + `Dispatchers.IO`；旋转屏幕结果保留；取消按钮（`Job.cancel()`）。
3. **SelectorConfigActivity**：
   - 已保存域名规则列表（切换/删除）、「恢复默认（wodushu）」按钮；
   - 表单 7 个 EditText：目录列表容器、目录条目、章节标题、正文容器、段落、下一页链接、目录分页（可选）；
   - 「保存规则」按当前域名 upsert（SharedPreferences `wodu_spider_prefs`，key `selector_rules_json`，org.json 序列化 `RuleSet`）；
   - 「测试选择器」：输入 URL → 用表单临时规则解析（目录页回显条目数+首条标题/URL；正文页回显标题、段落数、下一页 URL），不写持久化；
   - 域名匹配：抓取/解析时按 URL host 经 `SelectorDefaults.findRule` 匹配；未命中自定义规则时使用内置默认并在 UI 状态中提示「未找到该域名自定义规则，已使用内置 wodushu 规则」。
4. **网络装配**：`HttpPageFetcher` 使用 `HttpFactory.create(CrawlSettings(intervalMs = prefs.intervalMs.coerceAtLeast(800)))`；`Referer` 取 URL 的 `scheme://host/`；请求间隔默认 1500ms，设置项可调（下限 800ms，上限 5000ms），本期可在选择器页或主界面放一个简单 SeekBar/EditText 即可，不必做复杂设置页。
5. **持久化**：SharedPreferences 存 `compliance_accepted`、`selector_rules_json`、`interval_ms`、`last_url`；不使用 Room。
6. **资源**：中文 `strings.xml`；Material3 `Theme.Material3.DayNight.NoActionBar`（或 MaterialComponents 兼容主题，确保 material 1.12.0 可用）；布局用 ViewBinding；图标用 vector drawable，不要引用不存在的 PNG。

### 5.2 错误可读映射
- `NETWORK` → 「网络异常，请检查连接后重试（已重试 n 次）」；
- `HTTP` → 「HTTP {code}：{message}」（429/503 附 Retry-After）；
- `SELECTOR_MISS` → 「选择器未命中，页面结构可能已变更，可在选择器配置中调整」；
- `EMPTY_CONTENT` → 「正文为空，可能选择器不匹配或章节无内容」；
- `PAGE_LIMIT` → 「章节分页数超过保护上限 50，已停止」；
- `CANCELLED` → 「已取消」。

## 6. 单测要求（A）

- fixture：`app/src/test/resources/samples/` 放 5 个样本文件；测试用 `javaClass.getResourceAsStream("/samples/xxx.html")` 读取，全程无网络。
- 必测：
  1. `CatalogParserTest`：page1=100 条；首条 `48009699.html`/「第1章 空屋」；末条 `48009915.html`/「第100章 韩一墨的担忧」；page2=100 条；首条 `48009917.html`/「第101章 破灾」；末条 `48010139.html`/「第200章 纯粹的恶」；相对 URL 补全为 `https://www.wodushu.com/...`。
  2. `ChapterParserTest`：p1 标题「第1章 空屋」、33 段、next 以 `48009699_2.html` 结尾；p2 33 段、next 指向 `48009701.html`。
  3. `TextCleanerTest`：首尾空白/`\u00A0`/零宽/空段/导航短句过滤。
  4. `UrlUtilsTest`：`48009699.html` 与 `48009699_2.html` 同章；与 `48009701.html` 不同章；bookId 提取。
  5. `ChapterCrawlerPaginationTest`：FakePageFetcher 按 URL 返回 p1/p2；结果 pageCount=2、paragraphs=66、title 正确，且不会请求第三页（p2 next 异章）；另用最小构造 HTML 验证同章 `_3` 继续与 50 页上限保护。
  6. `TxtExporterTest`：BOM 字节头、头部四行字段、段落 `\n\n` 分隔、声明存在。
  7. `SelectorDefaultsTest`：默认规则字段非空；`findRule` 命中 `www.wodushu.com` 与带协议的 URL；未知域名回退默认。
- 计数以样本真实解析为准；若与上述数字不符，以实测为准并在返回说明中写明，禁止硬编码。
- 测试只依赖 JUnit4 + Jsoup + OkHttp + coroutines-test，不依赖 Android。

## 7. 完成返回格式（A、B 各自返回）

1. 新增/修改文件绝对路径清单（按目录分组）；
2. 实现要点与与契约的偏差（如有，必须说明原因）；
3. A：core 公开 API 实际签名、单测用例清单与（若自行跑过）结果；B：Activity/ViewModel/资源清单、构建配置要点；
4. 遇到的问题与需要集成阶段注意的点；
5. 不要执行最终打包/zip/present_files，不要删除 samples 与上级方案 md。

## 8. 禁止事项

- 不做 §0 排除项；不申请多余权限；不写死密钥/账号；不修改 samples 与上级方案文档；
- 不把 samples HTML 放进 `app/src/main/assets`（仅 test resources）；
- 不使用 `androidx.room`、前台服务、WorkManager；
- 任何网络请求必须带 UA/Referer/超时/重试，禁止并发轰炸（单章串行、间隔下限 800ms）。
