# 已验证站点配置样例

以下 3 套配置均经过实测 HTML 验证，可直接粘贴到 App「选择器配置 → 导入」。

## 1. wodushu（内置默认，参考）

站点：`https://www.wodushu.com/book/159403/`（《十日终焉》）
实测：目录 14 页，每页 100 章（`#chapter_list`），正文 `#content` 每页 33 个 `<p>`；章节内有 `_2.html` 分页。

```text
[www.wodushu.com]
域名=www.wodushu.com
目录列表容器=#chapter_list
目录条目=li a
章节标题=h1.title
正文容器=#content
段落=p
下一页链接=.section-opt a:contains(下一页), .section-opt a:contains(下一章)
目录分页=a:contains(下一页)
```

## 2. xyyuedu（GBK 编码 + `<br>` 换行正文，v0.3.1 兼容）

站点：`https://www.xyyuedu.com/wgmz/dongyeguiwu/shengxiadefangchengshi/`（《盛夏的方程式》）
实测：GB2312（响应头无 charset，meta charset=gb2312）；目录 `<ul class="zhangjie2">` 1 页 63 条（第1节～第64节，站点缺第15节）；目录页无翻页；章节页标题 `#arcxs_title h1`，正文 `#onearcxsbd` 无 `<p>`、用 `<br />` 换行；无章内分页（`284376_2.html` 返回 404）；`.mzpage` 只有「下一篇」指向下一章。

```text
[www.xyyuedu.com]
域名=www.xyyuedu.com
目录列表容器=ul.zhangjie2
目录条目=li a
章节标题=#arcxs_title h1
正文容器=#onearcxsbd
段落=p
下一页链接=.mzpage a:contains(下一页)
目录分页=.list-pages a:contains(下一页)
```

要点：`段落=p` 靠 v0.3.1 的 `<br>` 回退；下一页/目录分页选择器故意匹配不到（本站没有「下一页」）。

## 3. changjin（UTF-8 + 标准 `<p>`，目录 4 页，需跳过最新章节）

站点：`https://www.changjin.org/book/19443/`（《欢迎进入梦魇直播间》）
实测：UTF-8；整页 `<dl>` 内含两个 `<dt>`：第一个是「最新章节」，第二个是「正文」；正文 `dd a` 4 页共 749 条（210+210+210+119，第1章～第746章含番外，缺号/重复为站点本身）；目录分页 `div.chapter_page a.next`，末页「下一页」指回首页；章节页 `h1` = 「第1章德才中学」，`#content` 内 194 个干净 `<p>`；章节页无 `下一页`、只有「下一章」。

```text
[www.changjin.org]
域名=www.changjin.org
目录列表容器=dl
目录条目=dt:nth-of-type(2) ~ dd a
章节标题=h1
正文容器=#content
段落=p
下一页链接=.chapter_page a:contains(下一页)
目录分页=.chapter_page a:contains(下一页)
```

要点：目录条目必须用 `dt:nth-of-type(2) ~ dd a` 跳过「最新章节」区块，否则前 12～13 条是最新章、顺序错乱。

## 4. 验证脚本输出参考

```bash
S=/home/user/.doubao/agent_mode/workspace/.user_skills/novel-selector-config/scripts/selector_probe.py
python3 $S verify "https://www.changjin.org/book/19443/" /tmp/changjin.txt
# catalog container: True, items: 210 (page 1)
#   first: 第1章德才中学 ...
#   last : 第210章昌盛大厦 ...

python3 $S verify "https://www.changjin.org/book/19443/11913703.html" /tmp/changjin.txt
# title: 第1章德才中学
# content container: True, paragraphs: 194
#   first: “砰！”
# next page: None
```