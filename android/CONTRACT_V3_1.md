# WoduChapterSpider v0.3.1 迭代契约（冻结，A/B 并行遵守）

> 在 v0.3.0（72 测试全绿、APK 0.3.0/3）基础上做**通用兼容性修复**，不是对 xyyuedu.com 写死。
> 工程根：`/home/user/Doubao/chats/38459605963783426/AnTools-WoduSpider/WoduChapterSpider`
> 上级样本目录：`/home/user/Doubao/chats/38459605963783426/AnTools-WoduSpider/samples/`（现有 8 个文件：wodushu 5 个 + xyy 3 个，只读，禁止删除/修改）。
> 环境：JDK17 `/home/user/android/jdk-17.0.21.1+2`；SDK `/home/user/android-sdk`；Gradle 8.7 wrapper 已缓存；构建 `--max-workers=2 --no-daemon`；代理仅命令行，禁止写入工程文件。
> 版本：versionName=0.3.1、versionCode=4；**Manifest 权限不变（本次无需新权限）**。

## 0. 分工与边界

- **A（core + 单测）**：拥有 `core/**` 与 `app/src/test/**`；实现 §1–§3 三处通用修复、复制 xyy fixture、新增 §4 测试；既有 72 用例（14 类）必须继续全绿；禁止 `import android.*`；不改 build.gradle/Manifest/res/ui/data。
- **B（Android 集成/打包）**：拥有 `app/build.gradle`、`README.md`、打包与构建；并行阶段只做版本号、README 草稿、确认 presets 入包等不依赖 A 代码的准备，**不要在 A 完成前跑 gradle**；收到集成消息后再跑测试/构建/修复/打 zip/自检；不改 `core/**` 与 `app/src/test/**`（编译必须的最小适配除外，需回报）。
- 集成阶段 B 负责真实 `:app:testDebugUnitTest` 与 `:app:assembleDebug`，失败修复到 SUCCESS，不得伪造；不调用 present_files。

## 1. 编码探测（A）

新增 `core/net/CharsetSniffer.kt`：
```kotlin
object CharsetSniffer {
    /** 优先 Content-Type charset 参数；缺失时在前 4096 字节内嗅探 <meta charset>；仍无法判定回退 UTF-8。 */
    fun detect(bytes: ByteArray, contentTypeHeader: String?): Charset
    /** 便捷解码：detect 后 String(bytes, charset)，解码异常回退 UTF-8。 */
    fun decode(bytes: ByteArray, contentTypeHeader: String?): String
}
```
规则：
- Content-Type 头大小写不敏感解析 `charset=xxx`（兼容 `text/html; charset=gb2312`、`charset="gbk"` 等）；`gb2312/gbk/gb18030/gb-k/gb_2312-80` 统一映射 `Charset.forName("GB18030")`（超集，可解 GB2312/GBK）；`utf-8/utf8` → `Charsets.UTF_8`；其他合法 charset 用 `Charset.forName` 尝试，不支持则继续嗅探。
- 头缺失/不支持时：取前 `min(4096, bytes.size)` 字节，按 ASCII（Latin-1 安全）解码后用正则 `<meta[^>]+charset\s*=\s*["']?([A-Za-z0-9\-_]+)`（忽略大小写）嗅探，命中后同上映射。
- 全部失败 → `Charsets.UTF_8`；`decode` 中任何 `CharacterCodingException`/异常回退 `String(bytes, Charsets.UTF_8)`。
- `HttpPageFetcher.kt`：2xx 分支改为 `val bytes = response.body?.bytes() ?: ByteArray(0); val html = CharsetSniffer.decode(bytes, response.header("Content-Type"))`；删除 `body.string()` 调用。重试/退避/429/503/IOException/CrawlException 逻辑与错误结构保持不变；非 2xx 分支不解码 body。

## 2. `<br>` 分段回退（A）

`core/parse/ChapterParser.kt`：
- 现有选择器路径不变：`container.select(rule.paragraphSelector)` 映射 text → `TextCleaner.cleanParagraphs`。
- 当清洗结果为空且 `container != null` 时回退：取 `container.html()`，按正则 `<br\s*/?>`（忽略大小写）切分；每段用 Jsoup 解析取文本（如 `Jsoup.parse(chunk).text()`，必要时 `parseBodyFragment`），经 `TextCleaner.cleanParagraph`（或 cleanParagraphs 单段）清洗，过滤空白段，得到段落列表。
- 选择器能匹配到非空段落时一律优先选择器结果（wodushu 的 `<p>` 路径行为与 33 段断言不变）。
- 标题、`nextPageUrl`（选择器 + nextpage 脚本）逻辑不变；xyy 的 `.mzpage a:contains(下一页)` 匹配不到、无 nextpage 脚本 → null。

## 3. 目录链接过滤去硬编码（A）

`core/parse/CatalogParser.kt`：
- 删除 `"/read/" !in href` 条件。
- 保留 `abs:href` 优先、`UrlUtils.resolve(baseUrl, href)` 兜底、标题非空、`seen` 去重。
- 新增通用 scheme 过滤：href trim 后为空、以 `javascript:`/`#`/`mailto:` 开头（大小写不敏感）的跳过；接受 `http://`/`https://` 绝对地址与根相对/相对路径（容器选择器已限定范围）。
- wodushu 既有 3 个 CatalogParserTest 必须继续通过（其 href 为 `/read/...` 相对路径，仍被接受）。

## 4. 测试（A，无网络）

### 4.1 fixture 复制
将上级 `samples/` 的 `xyy_catalog.html`、`xyy_chapter_284376.html`、`xyy_chapter_284377.html` 复制到 `app/src/test/resources/samples/`（与现有 5 个 wodushu fixture 同目录；文件保持 UTF-8 转存版本）。

### 4.2 新增测试类
- `CharsetSnifferTest`：
  - GBK/GB2312 字节：构造含 `<meta http-equiv="Content-Type" content="text/html; charset=gb2312">` 与中文（如「盛夏的方程式」「柄崎恭平」）的字符串，用 `Charset.forName("GBK")`（或 GB2312）编码为字节；`detect(bytes, null)` 得到 GB18030，`decode` 结果与原字符串一致、无乱码；
  - Content-Type 头 `text/html; charset=gb2312` + GBK 字节 → 正确解码；
  - UTF-8 字节 + `charset=utf-8` 头 → UTF-8 解码正确；
  - 无头无 meta 的字节 → 回退 UTF_8（断言 `detect` 返回 `Charsets.UTF_8`）；
  - 可加 gb18030 别名映射断言。
- `ChapterParserXyyTest`：用 xyy 预设规则（domain `www.xyyuedu.com`；catalogList `ul.zhangjie2`、catalogItem `li a`、title `#arcxs_title h1`、content `#onearcxsbd`、paragraph `p`、nextPage `.mzpage a:contains(下一页)`、catalogPager `.list-pages a:contains(下一页)`）解析 `xyy_chapter_284376.html`，baseUrl `https://www.xyyuedu.com/wgmz/dongyeguiwu/shengxiadefangchengshi/284376.html`：
  - `paragraphs.size > 10`；
  - 任一段落包含「柄崎恭平」；
  - `title == "第1节"`；
  - `nextPageUrl == null`。
- `CatalogParserXyyTest`：同规则解析 `xyy_catalog.html`，baseUrl `https://www.xyyuedu.com/wgmz/dongyeguiwu/shengxiadefangchengshi/`：
  - `links.size == 63`；
  - 首条 url 以 `284376.html` 结尾、title「第1节」；末条以 `284438.html` 结尾、title「第64节」；
  - 全部 url 以 `https://www.xyyuedu.com/` 开头（根相对被正确解析）；
  - 不依赖 `/read/` 路径（断言中不得出现该硬编码要求）。
- 既有 14 类 72 用例全绿；如确需微调既有断言，必须在回报中说明原因。

## 5. B 集成与交付

1. `app/build.gradle`：`versionCode 4`、`versionName "0.3.1"`；依赖/插件/Manifest 不变（不新增权限、不新增 Service/Activity）。
2. `README.md` 更新到 v0.3.1（中文，保留 v0.3.0 全部内容），新增小节：
   - **GBK/GB2312 站点兼容**：Content-Type charset 优先、前 4096 字节 meta 嗅探、gb2312/gbk/gb18030 统一 GB18030 解码、UTF-8 与异常回退；
   - **`<br>` 换行正文兼容**：选择器段落为空时按 `<br>` 切分回退，`<p>` 路径不变；
   - **目录链接通用化**：不再限定 `/read/`，接受 http/https 与相对链接，过滤 javascript:/#/mailto:；
   - **xyyuedu《盛夏的方程式》配置示例与导入步骤**：给出 `presets/xyyuedu-选择器配置.txt` 全文要点（63 节、缺第15节属站点本身、无章内分页、目录 1 页无翻页、下一页选择器故意匹配不到），说明 App 内「选择器配置 → 导入 → 粘贴 → 解析并导入」，导入后可直接测试；
   - 真实测试/构建结果（用集成后的实际数字：测试总数、APK 字节数、badging）；
   - 合规边界与未做项不变；如实写明无真机端到端实测。
3. 确认 `WoduChapterSpider/presets/xyyuedu-选择器配置.txt` 存在且与上级源文件字节一致（Organizer 已复制，B 仅校验，勿改内容）；zip 内路径为 `WoduChapterSpider/presets/xyyuedu-选择器配置.txt`。
4. 集成命令（每条前 export JAVA_HOME/PATH/ANDROID_HOME）：
   - `./gradlew :app:testDebugUnitTest --max-workers=2 --no-daemon`
   - `./gradlew :app:assembleDebug --max-workers=2 --no-daemon`
   失败修复到 SUCCESS；记录测试类/用例总数（72 + 新增）、APK 路径与字节数；`aapt2 dump badging` 核对 0.3.1/4、权限清单与 v0.3.0 一致、启动页/服务/Activity/FileProvider 不变。
5. 打包 `/home/user/Doubao/chats/38459605963783426/AnTools-WoduSpider/WoduChapterSpider-v0.3.1-src.zip`：顶层 `WoduChapterSpider/`（含 presets/）+ `samples/`（上级 8 个样本）；排除 build/、.gradle/、.work/、local.properties、*.apk、*.iml、.idea/、captures/；含 wrapper jar、gradlew(0755)、全部源码/测试/README/CONTRACT*.md/presets；`unzip -l` 自检关键条目（3 个新测试类、CharsetSniffer.kt、presets txt、更新 README、app/build.gradle）；无 local.properties/*.apk/密钥；zip 内 README 与磁盘 cmp 一致；gradlew 0755。
6. 不调用 present_files；回报：测试结果、APK 路径/大小/badging、修复清单、README/zip 字节与条目数、自检、遗留问题。

## 6. 不变红线

- 不做阅读器/EPUB/云端/账号/验证码绕过/登录破解/并发轰炸；批量串行、限速、退避、50 页保护等 v0.3.0 行为不变。
- 不删除上级 samples/ 与旧版 zip（v0.1/v0.2/v0.3.0）；代理参数只走命令行。
- 通用修复不得出现 xyyuedu 域名硬编码（测试与 presets/README 示例除外）。
