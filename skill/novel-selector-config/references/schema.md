# 选择器配置规范（WoduChapterSpider v0.3.1 源码核对）

## 1. SelectorRule 字段

| 配置页中文 | 导入文本可用键 | 内置默认（wodushu） | 作用 |
|---|---|---|---|
| 域名 | `域名` / `domain` | `www.wodushu.com` | 规则匹配钥匙 |
| 目录列表容器选择器 | `目录列表容器选择器` / `目录列表容器` / `catalogContainer` | `#chapter_list` | `selectFirst` 定位章节列表外层容器 |
| 目录条目选择器 | `目录条目选择器` / `目录条目` / `catalogItem` | `li a` | 在容器内 `select` 每条章节链接 |
| 章节标题选择器 | `章节标题选择器` / `章节标题` / `titleSelector` | `h1.title` | `selectFirst(...).text()`；取不到时回退 `<title>` 按 `_` / `-` 拆分首段 |
| 正文容器选择器 | `正文容器选择器` / `正文容器` / `contentContainer` | `#content` | `selectFirst` 定位正文块 |
| 段落选择器 | `段落选择器` / `段落` / `paragraphSelector` | `p` | 容器内 `select(...).text()` 逐段 |
| 下一页链接选择器 | `下一页链接选择器` / `下一页链接` / `nextPageSelector` | `.section-opt a:contains(下一页), .section-opt a:contains(下一章)` | 章内分页「下一页」链接，取首个 `abs:href` |
| 目录分页选择器（可选） | `目录分页选择器` / `目录分页` / `catalogPager` | `a:contains(下一页)` | 目录翻页链接，取首个 `abs:href` |

注意：英文键没有 `catalogListSelector` / `contentSelector` / `paragraphSelector` 以外的别名；中文键最稳妥。
规则里字段 `builtIn` 由程序维护，导入文本不用写。

## 2. 导入文本格式（SelectorTextCodec）

- 多套规则分块：一行 `---`（≥3 个连字符）或 `[域名]` 方括号头（方括号内容会被当地域名，后续 `域名=` 行可覆盖）；
- 字段行：`键=值`、`键: 值`、`键：值`（全角冒号兼容）；分隔符取行内最先出现的位置；
- 忽略空行与 `#` 开头注释行；
- **值为空即报错**：非域名字段写空值 → `第 N 行：<字段> 值为空`，该块整体失败；缺少某字段才走默认补齐（并把字段名记入「默认补齐字段」清单）；
- 未知字段 → `第 N 行：未知字段 xxx`；行内没有分隔符 → `第 N 行：字段格式应为 键=值`；缺域名 → `第 N 行：缺少域名`；
- 域名规范化：`trim().lowercase()` → 去 `http://` / `https://` 前缀 → 截到第一个 `/` 之前 → 去末尾 `/`；保留 `www.`；
- 导入冲突（同域名已存在）提供三选一：覆盖（默认动作）、跳过、另存为新规则（域名默认 `{domain}-copy`，可编辑）；
- 导入完成弹窗：成功/跳过/错误数 + 错误明细（含行号/字段）+ 默认补齐字段清单；
- 导出：`SelectorTextCodec.export(rules)` 输出每块 `[domain]` + 中文键；注意导出时 `目录分页` 若原规则为 null 会输出空值（重新导入会报错），所以配置里永远给非空值。

## 3. 解析器行为

### 3.1 匹配规则（SelectorDefaults.findRule）
- 取 URL host（小写）；与规则 `domain` 小写后精确相等，或 `host.endsWith(".$domain")` 命中；
- 未命中回退内置 `WODUSHU_RULE`（主界面会提示）；
- `RuleSet.activeDomain` 仅存储，不参与匹配。

### 3.2 目录解析（CatalogParser，v0.3.1）
1. `doc.selectFirst(catalogListSelector)` 找不到 → 返回空列表；
2. 容器内 `select(catalogItemSelector)` 每个元素：
   - 取 `abs:href`（为空则 `UrlUtils.resolve(baseUrl, href)`）；
   - 跳过空 href 与 `javascript:` / `#` / `mailto:` 开头（大小写不敏感）；v0.3.1 已移除 `/read/` 硬编码，普通 `/book/...`、`/wgmz/...` 链接均可；
   - 标题 = 元素文本；空则取 `title` 属性去掉书名前缀（第一个空格后的部分）；
   - 标题为空跳过；按 URL 去重保序。
3. `CatalogCrawler` 翻页：最多 **14 页**；下一页 = `select(catalogPagerSelector ?: "a:contains(下一页)").firstOrNull().abs:href`；URL 相同或已访问则停；页间 `delay(intervalMs)`。

### 3.3 章节解析（ChapterParser，v0.3.1）
1. 标题 `selectFirst(titleSelector).text().trim()`；空则 fallback `<title>` 按 `_` / `-` 取第一段；
2. 正文容器 `selectFirst(contentSelector)`；
3. 段落 = 容器内 `select(paragraphSelector).map { it.text() }` → `TextCleaner.cleanParagraphs`；
4. **`<br>` 回退**：若清洗后为空且容器存在 → 用 `Regex("<br\\s*/?>", IGNORE_CASE)` 切分容器 HTML，逐段 Jsoup 取文本并清洗；选择器有结果时一律优先选择器；
5. 下一页：`select(nextPageSelector).firstOrNull().attr("abs:href")`；没有则匹配脚本 `nextpage\s*=\s*"([^"]+)"` 并 resolve。

### 3.4 章内分页合并（ChapterCrawler）
- 起始章 chapterId：`UrlUtils.extractChapterId` 先匹配 `/read/\d+/(\d+?)(?:_\d+)?\.html`，不匹配则取 URL 最后一段文件名，去掉 `_N` 与扩展名后末尾数字；
- 下一页 URL 的 chapterId 与起始章相同才继续合并；不同（下一章）即停止；
- 单章最多 **50 页**（`CrawlSettings.maxChapterPages`），超过报 `PAGE_LIMIT`；
- 第 1 页清洗后段落为空 → `EMPTY_CONTENT`（「正文为空，可能选择器不匹配或章节无内容」）。

### 3.5 编码探测（CharsetSniffer，v0.3.1）
- 读 `response.body.bytes()`；优先 `Content-Type` 的 charset；
- 否则在前 4096 字节内正则找 `<meta charset=...>` / `charset=xxx`；
- `gb2312` / `gbk` / `gb18030` / `gb-k` → Java `GB18030`（超集）；`utf-8` → UTF-8；判定不了或解码异常回退 UTF-8。

### 3.6 文本清洗（TextCleaner）
- `\u00A0` 转空格、去零宽字符、连续空白压成一个空格、trim；
- 长度 < 30 且以「热门推荐 / 加入书签 / TXT下载 / 上一页 / 下一页 / 下一章 / 书首页 / 章节列表 / 网站地图」开头 → 丢弃；
- 段落用 `\n\n` 连接。

### 3.7 其它运行参数
- 请求间隔默认 1500ms（可设 800–5000ms）；重试最多 3 次指数退避（1/2/4s）；429/503 读 `Retry-After`；连接超时 15s、读取 20s；
- 移动端 Chrome UA；Referer 自动设为站点根；
- robots.txt 结果仅提示不阻断（`RobotsChecker`）。

## 4. 配置页功能速览
- 已保存规则列表：点击回填表单；可删除；「恢复默认（wodushu）」清空自定义规则；
- 「保存规则」：按域名 upsert（`selector_rules_json`），同时保存请求间隔；
- 「测试选择器」：输入 URL（目录页或正文页），用**表单当前值**临时解析、不持久化；正文页有段落 → 回显「章节标题 / 段落数 / 下一页 URL」，否则按目录页回显「目录条目数 / 首条 / URL」；
- 「导入」「导出」「选择器教程」（离线页，含 8 字段说明与批量格式示例）。

## 5. 常见坑

1. 字段写空 → 整块导入失败；没分页/没翻页请给匹配不到的选择器。
2. 省略字段 → 用 wodushu 默认值补齐（如省略 `目录分页` 会得到 `a:contains(下一页)`，`目录列表容器` 会得到 `#chapter_list`），务必 8 个字段全部写。
3. 目录容器选太外层 → 把「最新章节」「推荐阅读」「导航」的链接全抓进来（顺序乱/重复）；用最贴近正文目录的容器或用 `nth-of-type` / 后代选择器限定。
4. 目录容器选太窄 → 条目 0 条；用「测试选择器」看回显条目数。
5. 「下一章」vs「下一页」：很多站只有「下一章」（指向下一章）；`下一页链接` 若误匹配到它能命中，分页合并会因 chapterId 不同自动停（安全），但仍建议用匹配不到或专指「下一页」的选择器。
6. 目录最后一页的「下一页」指回第 1 页 → App 靠已访问 URL 去重停止，无需特殊处理。
7. 正文无 `<p>` 只有 `<br>`：段落填 `p` 依靠 br 回退；不要填容器本身当段落。
8. 正文字段被拆分在脚本里（JS 渲染）→ 静态 HTML 拿不到正文，本 App 不支持，如实告知。