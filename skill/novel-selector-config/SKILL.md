---
name: novel-selector-config
display_name: "小说爬虫选择器生成"
description: "为安卓小说抓取 App「WoduChapterSpider（章节抓取测试器）」生成可直接粘贴导入的 CSS 选择器配置文本。当用户发来小说目录页/书籍链接（如 https://xxx/book/123/ 或 /wgmz/xxx/xxx/）并希望得到选择器配置、导入文本、站点适配、或要求验证/修复某站点的选择器时使用。覆盖：抓取并分析目录页与章节页结构、识别编码/分页/正文标签、输出 8 字段配置文本（全字段非空，避免默认值补齐陷阱）、用脚本本地验证命中数量、给出导入步骤与合规提示。也用于用户说“给这个链接生成选择器配置”“适配新站点”“看看这个站的选择器怎么填”等场景。"
---

# 小说爬虫选择器生成

## 用途

给定一个中文小说站的书籍/目录 URL，实测目录页与章节页的真实 HTML 结构，输出「WoduChapterSpider（章节抓取测试器，包名 com.anttools.woduspider，v0.3.1）」中「选择器配置 → 导入」可一次性粘贴的规则文本。

配置文本格式、字段含义、解析器行为与已知陷阱见 `references/schema.md`；已实测并通过的站点配置样例见 `references/examples.md`。

## 硬性规则

1. **必须先实测再写配置**：至少抓到目录页 + 一个章节页的真实 HTML，核对每个选择器确实命中；不要凭经验或只看 URL 猜选择器。
2. **8 个字段全部给出非空值**（域名 + 7 个选择器）。某字段写空值（如 `目录分页=`）会导致该块导入报「值为空」失败；省略字段会被内置 wodushu 默认值补齐（通常不是你想要的）。不想翻页/没有章内分页时，给一个**页面上匹配不到**的选择器。
3. **域名只写 host**：小写、不带 `https://`、路径、尾斜杠，保留 `www.`（如 `www.changjin.org`）。规则按 URL host 精确或 `.{domain}` 后缀匹配。
4. **字段行用中文键**，格式 `键=值`：
   - `域名` `目录列表容器` `目录条目` `章节标题` `正文容器` `段落` `下一页链接` `目录分页`
   - 英文键只有 `domain / catalogContainer / catalogItem / titleSelector / contentContainer / paragraphSelector / nextPageSelector / catalogPager` 可用，**不要写** `catalogListSelector`、`contentSelector` 之类（会报未知字段）。
5. **输出格式**：`[域名]` 头 + 8 行 `键=值`，前面可加 `#` 注释。最终配置保存为 `.txt` 文件并用附件交付（present_files），正文同时给出可复制代码块与字段依据。
6. **合规**：先查 `robots.txt`；若 `User-agent: *` 下 Disallow 覆盖了书籍路径，明确告知用户并停止生成。所有配置仅限个人学习/技术验证/本地存档，不商用、不传播全文。

## 工作流程

### 1. 抓取样本

用 curl 带移动端 UA 抓目录页与章节页（章节链接从目录第一个取）；也可用自带脚本：

```bash
S=/home/user/.doubao/agent_mode/workspace/.user_skills/novel-selector-config/scripts/selector_probe.py
python3 $S fetch "<目录URL>" --out /tmp/site_catalog.html
python3 $S fetch "<章节URL>" --out /tmp/site_chapter.html
```

脚本会按 App 相同规则解码（Content-Type → 前 4096 字节 meta charset → gb2312/gbk 用 GB18030，否则 UTF-8）并打印 `<title>`。若不用脚本：注意响应头可能无 charset 而页面是 GBK，直接 curl 出来是乱码，需要先探测编码再转 UTF-8。

同时抓 `https://<host>/robots.txt`，记录 `User-agent: *` 段对书籍路径的约束。

### 2. 分析目录页

在目录页 HTML 中定位章节链接列表，确定：

- **目录列表容器**：包裹章节 `<a>` 的最近的、且**只包含正文目录**的元素（常见 `#chapter_list`、`ul.zhangjie2`、`dl`、`#list`、`.chapter-list`）。若页面同时有「最新章节」区块（如 changjin 的 `<dl>` 内两个 `<dt>`），必须用限定选择器只取正文区块（如 `dt:nth-of-type(2) ~ dd a`、`.box_con #list a`），否则最新章节会重复/乱序混入。
- **目录条目**：容器内每条章节的 CSS，通常是 `li a`、`dd a`、`a`。验证条目数应等于或略多于章节数，首条是「第1章/第1节」，末条是最后一章。
- **目录分页**：目录多页时翻页链接的选择器（如 `.chapter_page a:contains(下一页)`、`.section-opt a:contains(下一页)`、`a:contains(下一页)`）。目录只有 1 页时，同样给一个匹配不到的选择器（如 `.list-pages a:contains(下一页)`），避免空值。注意末页「下一页」指回首页的情况 App 会自动按已访问 URL 去重停止。
- 目录翻页格式若非标准下一页（如 `2s.html`、`index_2.html`），用 `a:contains(下一页)` 或 `a.next` 通常可覆盖。

### 3. 分析章节页

- **章节标题**：正文页唯一标题元素，常见 `h1`、`h1.title`、`#arcxs_title h1`、`.bookname h1`。确认文本是「第N章 xxx」而非书名。
- **正文容器**：包裹正文的整块元素（常见 `#content`、`#onearcxsbd`、`#htmlContent`、`.content`、`#chaptercontent`）。务必选最内层只含正文的容器，避开导航/推荐/广告。
- **段落**：容器内正文段落标签，标准是 `p`。若正文用 `<br>` 换行、没有 `<p>`（如 xyyuedu），仍填 `p`——App v0.3.1 在选择器段落为空时会自动按 `<br>` 切分容器 HTML 回退分段；**不要**把 `段落` 改成整个容器（会变成单段）。若正文是 `<div class="reader-content">` 内每段一个 `<div>`，则填对应的 `div` 选择器。
- **下一页链接（章内分页）**：定位同章续页（如 `_2.html`）的链接。常见 `.section-opt a:contains(下一页)`。**若站点只有「下一章」没有「下一页」**（或「下一页」根本不存在），给一个匹配不到的选择器（如 `.mzpage a:contains(下一页)`、`.chapter_page a:contains(下一页)`），避免把「下一章」误当作章内续页。中文章节页一般有 `下一页` 链接时可用 `a:contains(下一页)`。
- **编码**：若页面为 GB2312/GBK，无需在选择器里配置，App 自动探测（v0.3.1）。
- 检查脚本变量 `nextpage = "..."`（App 会作为下一页兜底）；以及 `_2.html` 分页是否真实存在（可 curl `..._2.html` 验证 200/404）。

### 4. 用脚本本地验证选择器

把候选配置写入临时 txt，然后对目录页和章节页分别跑：

```bash
python3 $S verify "<目录URL或本地html>" /tmp/candidate.txt
python3 $S verify "<章节URL或本地html>" /tmp/candidate.txt
```

目录页应输出：容器命中、条目数、首条/末条标题与 URL。
章节页应输出：标题、正文容器命中、段落数、首段预览、下一页链接（应为空或同章续页 URL）。
若命中数为 0 或明显不符预期，回到第 2/3 步换选择器，直到全对。
（脚本不支持 Jsoup 的 `:contains()` 时就地处理，等价实现忽略大小写的文本包含匹配。）

### 5. 交付

1. 写配置文件到项目目录（命名如 `<站名>-选择器配置.txt`），内容模板：

```text
# ============================================================
# 选择器规则导入文件（WoduChapterSpider / 章节抓取测试器）
# 站点：https://<host>/...  书籍：《书名》（作者）
# 实测日期：YYYY-MM-DD；目录 N 页，共 M 章；章节有无章内分页
# 用法：App → 选择器配置 → 导入 → 粘贴本文件全部内容 → 解析并导入
# ============================================================

[<host>]
域名=<host>
目录列表容器=<selector>
目录条目=<selector>
章节标题=<selector>
正文容器=<selector>
段落=p
下一页链接=<selector>
目录分页=<selector>

# 字段依据与实测数据（注释）
# ...
```

2. 用附件交付该 txt（present_files），正文给出字段对照表、实测计数（目录条目数/分页数/章节段数）、导入后建议用「测试选择器」回显什么值、robots 与版权提示。
3. 若站点结构与 App 既有能力不兼容（如需要登录、JS 动态渲染拿不到静态 HTML、专题页结构异常），如实说明并给出替代（换站点或换移动端页面 URL），不要伪造可用配置。

## 常见结构速查

| 站点形态 | 目录容器/条目 | 正文 | 注意事项 |
|---|---|---|---|
| 标准 `<ul id="chapter_list">` | `#chapter_list` / `li a` | `#content` 内 `p` | 常见，直接可用 |
| 单 `<dl>` 含「最新章节」+「正文」 | `dl` / `dt:nth-of-type(2) ~ dd a` | `#content` 内 `p` | 必须跳过第一个 dt 区 |
| GBK + `<br>` 正文无 `<p>`（xyyuedu） | `ul.zhangjie2` / `li a` | `#onearcxsbd`，段落 `p` | 靠 v0.3.1 br 回退；标题 `#arcxs_title h1` |
| 章节 URL 带 `/read/<book>/<id>.html` | 同上 | 同上 | App 分页合并按 chapterId 判定同章；非此格式也会兜底取文件名数字 |
| 目录分页 `2s.html` / `index_2.html` | `a:contains(下一页)` | — | 用文本选择器即可 |

更多字段含义、解析细节与陷阱见 `references/schema.md`。