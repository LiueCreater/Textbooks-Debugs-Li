#!/usr/bin/env python3
"""小说选择器配置探测/验证工具（WoduChapterSpider v0.3.1 对齐）。

用法：
  python3 selector_probe.py fetch <url> [--out /path/file.html]
      抓取页面，按 App 规则解码（Content-Type → meta charset → GB18030/UTF-8），
      打印 title 与保存为 UTF-8 文件。

  python3 selector_probe.py verify <url或本地html> <config.txt> [--mode auto|chapter|catalog]
      用配置文本里的规则解析页面，打印：目录容器/条目数/首末条，
      或章节标题/正文容器/段落数/首段/下一页链接。

依赖：requests 可选（无则用 urllib）；beautifulsoup4 + soupsieve 必需。
"""
import argparse
import re
import sys
import urllib.request

UA = ("Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")

DEFAULT_RULE = {
    "domain": "www.wodushu.com",
    "catalogListSelector": "#chapter_list",
    "catalogItemSelector": "li a",
    "titleSelector": "h1.title",
    "contentSelector": "#content",
    "paragraphSelector": "p",
    "nextPageSelector": ".section-opt a:contains(下一页), .section-opt a:contains(下一章)",
    "catalogPagerSelector": "a:contains(下一页)",
}

KEY_TO_CANONICAL = {
    "domain": "domain", "域名": "domain",
    "catalogContainer": "catalogListSelector", "目录列表容器选择器": "catalogListSelector",
    "目录列表容器": "catalogListSelector",
    "catalogItem": "catalogItemSelector", "目录条目选择器": "catalogItemSelector",
    "目录条目": "catalogItemSelector",
    "titleSelector": "titleSelector", "章节标题选择器": "titleSelector", "章节标题": "titleSelector",
    "contentContainer": "contentSelector", "正文容器选择器": "contentSelector",
    "正文容器": "contentSelector",
    "paragraphSelector": "paragraphSelector", "段落选择器": "paragraphSelector",
    "段落": "paragraphSelector",
    "nextPageSelector": "nextPageSelector", "下一页链接选择器": "nextPageSelector",
    "下一页链接": "nextPageSelector",
    "catalogPager": "catalogPagerSelector", "目录分页选择器": "catalogPagerSelector",
    "目录分页": "catalogPagerSelector",
}


# ---------------- fetch / decode ----------------

def decode_bytes(raw: bytes, content_type: str | None) -> tuple[str, str]:
    charset = None
    if content_type:
        m = re.search(r"charset=([\w-]+)", content_type, re.I)
        if m:
            charset = m.group(1)
    if not charset:
        head = raw[:4096].decode("ascii", errors="ignore")
        m = re.search(r"charset\s*=\s*[\"']?([\w-]+)", head, re.I)
        if m:
            charset = m.group(1)
    cs = (charset or "utf-8").lower()
    if cs in ("gb2312", "gbk", "gb18030", "gb-k", "x-gbk"):
        cs = "gb18030"
    enc = "gb18030" if cs == "gb18030" else "utf-8"
    try:
        return raw.decode(enc, errors="replace"), enc
    except Exception:
        return raw.decode("utf-8", errors="replace"), "utf-8"


def fetch(url: str) -> tuple[str, str, str]:
    req = urllib.request.Request(url, headers={
        "User-Agent": UA,
        "Accept-Language": "zh-CN",
        "Referer": re.match(r"^https?://[^/]+", url).group(0) + "/" if url.startswith("http") else "",
    })
    with urllib.request.urlopen(req, timeout=25) as resp:
        raw = resp.read()
        ct = resp.headers.get("Content-Type")
        url_eff = resp.geturl()
    html, enc = decode_bytes(raw, ct)
    return html, enc, url_eff


def load_source(src: str) -> tuple[str, str, str]:
    if src.startswith("http://") or src.startswith("https://"):
        html, enc, eff = fetch(src)
        return html, enc, eff
    with open(src, "rb") as f:
        raw = f.read()
    # 本地文件：先严格按 UTF-8 试解（兼容已转存的 UTF-8 样本），失败再按 meta 嗅探（如原始 GBK 文件）
    try:
        html, enc = raw.decode("utf-8"), "utf-8"
    except UnicodeDecodeError:
        html, enc = decode_bytes(raw, None)
    return html, enc, src


# ---------------- selector engine (Jsoup :contains compatible subset) ----------------

CONTAINS_RE = re.compile(r":contains\(\s*(?:\"([^\"]*)\"|'([^']*)'|([^)]*))\s*\)")


def split_top_level(sel: str) -> list[str]:
    parts, cur, depth = [], "", 0
    for ch in sel:
        if ch in "([":
            depth += 1
        elif ch in ")]":
            depth = max(0, depth - 1)
        if ch == "," and depth == 0:
            parts.append(cur)
            cur = ""
        else:
            cur += ch
    if cur.strip():
        parts.append(cur)
    return [p.strip() for p in parts if p.strip()]


def select_all(soup, selector: str) -> list:
    if not selector or not selector.strip():
        return []
    out, seen = [], set()
    for part in split_top_level(selector):
        texts = []

        def _grab(m):
            t = (m.group(1) if m.group(1) is not None else
                 m.group(2) if m.group(2) is not None else m.group(3))
            texts.append((t or "").strip().lower())
            return ""

        base = CONTAINS_RE.sub(_grab, part).strip()
        if not base:
            base = "*"
        try:
            els = soup.select(base)
        except Exception as e:  # unsupported selector (e.g. Jsoup-only pseudo)
            print(f"[warn] CSS 选择器无法求值: {part!r} ({e})", file=sys.stderr)
            continue
        for el in els:
            if texts:
                t = el.get_text().lower()
                if not any(x and x in t for x in texts):
                    continue
            if id(el) not in seen:
                seen.add(id(el))
                out.append(el)
    return out


def select_first(soup, selector: str):
    els = select_all(soup, selector)
    return els[0] if els else None


def abs_url(base: str, href: str) -> str:
    if not href:
        return ""
    if href.startswith("http://") or href.startswith("https://"):
        return href
    if href.startswith("//"):
        m = re.match(r"^(https?:)", base)
        return (m.group(1) if m else "https:") + href
    m = re.match(r"^(https?://[^/]+)", base)
    if not m:
        return href
    root = m.group(1)
    if href.startswith("/"):
        return root + href
    base_path = base[m.end():].rsplit("/", 1)[0]
    return root + base_path + "/" + href


# ---------------- config parse (mirrors SelectorTextCodec) ----------------

def normalize_domain(d: str) -> str:
    d = d.strip().lower()
    for p in ("http://", "https://"):
        if d.startswith(p):
            d = d[len(p):]
    d = d.split("/", 1)[0]
    return d.rstrip("/")


def parse_config(text: str) -> list[dict]:
    blocks, cur = [], {"header": None, "entries": []}
    for line in text.splitlines():
        t = line.strip()
        if not t or t.startswith("#"):
            continue
        m = re.match(r"^\[(.+)]$", t)
        if m:
            blocks.append(cur)
            cur = {"header": m.group(1).strip(), "entries": []}
            continue
        if re.match(r"^-{3,}$", t):
            blocks.append(cur)
            cur = {"header": None, "entries": []}
            continue
        cur["entries"].append(t)
    blocks.append(cur)
    rules = []
    for b in blocks:
        if not b["header"] and not b["entries"]:
            continue
        rule = dict(DEFAULT_RULE)
        domain = b["header"]
        filled = []
        seen = set()
        for entry in b["entries"]:
            idx = min([i for i in (entry.find("="), entry.find(":"), entry.find("：")) if i >= 0],
                      default=-1)
            if idx < 0:
                print(f"[warn] 字段格式应为 键=值: {entry!r}", file=sys.stderr)
                continue
            key, val = entry[:idx].strip(), entry[idx + 1:].strip()
            canon = KEY_TO_CANONICAL.get(key) or KEY_TO_CANONICAL.get(key.lower())
            if not canon:
                print(f"[warn] 未知字段: {key!r}", file=sys.stderr)
                continue
            if canon == "domain":
                domain = val
            else:
                if not val:
                    print(f"[warn] {key} 值为空（App 导入会报错，整块失败）", file=sys.stderr)
                rule[canon] = val
                seen.add(canon)
        rule["domain"] = normalize_domain(domain or "")
        for k in DEFAULT_RULE:
            if k != "domain" and k not in seen:
                filled.append(k)
        rule["_filled"] = filled
        rules.append(rule)
    return rules


def pick_rule(rules: list[dict], url: str) -> dict:
    m = re.match(r"^[a-zA-Z][\w+.-]*://([^/?#]+)", url)
    host = (m.group(1) if m else url).lower()
    for r in rules:
        d = r["domain"]
        if d and (host == d or host.endswith("." + d)):
            return r
    return rules[0] if rules else dict(DEFAULT_RULE)


# ---------------- verify ----------------

def verify(src: str, cfg_path: str, mode: str) -> None:
    from bs4 import BeautifulSoup  # noqa: F401  (import error handled by caller)

    html, enc, url = load_source(src)
    rules = parse_config(open(cfg_path, encoding="utf-8").read())
    if not rules:
        print("配置为空或解析失败")
        return
    rule = pick_rule(rules, url)
    print(f"URL: {url}")
    print(f"编码: {enc} | 域名规则: {rule['domain']}")
    if rule["_filled"] and rule is rules[0]:
        print(f"[note] 以下字段未在文本中给出，App 会用 wodushu 默认补齐: {', '.join(rule['_filled'])}")

    soup = BeautifulSoup(html, "html.parser")

    # chapter attempt
    title_el = select_first(soup, rule["titleSelector"])
    title = title_el.get_text(strip=True) if title_el else ""
    content = select_first(soup, rule["contentSelector"])
    paragraphs = []
    if content is not None:
        paragraphs = [el.get_text(" ", strip=True) for el in select_all(content, rule["paragraphSelector"])]
        paragraphs = [p for p in paragraphs if p]
    br_used = False
    if content is not None and not paragraphs:
        # <br> fallback (v0.3.1)
        parts = re.split(r"<br\s*/?>", content.decode_contents(), flags=re.I)
        for p in parts:
            txt = BeautifulSoup(p, "html.parser").get_text(" ", strip=True)
            if txt:
                paragraphs.append(txt)
        br_used = len(paragraphs) > 0

    next_el = select_first(soup, rule["nextPageSelector"])
    next_href = abs_url(url, next_el.get("href", "")) if next_el and next_el.get("href") else None
    if not next_href:
        m = re.search(r'nextpage\s*=\s*"([^"]+)"', html)
        if m and m.group(1).strip():
            next_href = abs_url(url, m.group(1).strip())

    if mode == "auto":
        is_chapter = bool(paragraphs) and (title or content is not None)
    else:
        is_chapter = (mode == "chapter")

    if is_chapter:
        print(f"[章节页] 标题选择器: {rule['titleSelector']} -> {title!r}")
        print(f"  正文容器: {rule['contentSelector']} -> {'命中' if content is not None else '未命中'}")
        print(f"  段落数: {len(paragraphs)}{'（<br> 回退分段）' if br_used else ''}")
        if paragraphs:
            print(f"  首段: {paragraphs[0][:80]}")
            print(f"  末段: {paragraphs[-1][:80]}")
        print(f"  下一页链接: {next_href or '无（本章仅一页）'}")
    else:
        container = select_first(soup, rule["catalogListSelector"])
        items = select_all(container, rule["catalogItemSelector"]) if container is not None else []
        print(f"[目录页] 列表容器: {rule['catalogListSelector']} -> {'命中' if container is not None else '未命中'}")
        print(f"  条目选择器: {rule['catalogItemSelector']} -> {len(items)} 条")
        if items:
            for label, el in (("首条", items[0]), ("末条", items[-1])):
                print(f"  {label}: {el.get_text(strip=True)[:40]!r} -> {abs_url(url, el.get('href', ''))}")
        pager = select_first(soup, rule["catalogPagerSelector"])
        pager_href = abs_url(url, pager.get("href", "")) if pager and pager.get("href") else None
        print(f"  目录分页选择器: {rule['catalogPagerSelector']} -> {pager_href or '无（单页）'}")


def main() -> None:
    ap = argparse.ArgumentParser(description="小说选择器配置探测/验证工具")
    sub = ap.add_subparsers(dest="cmd", required=True)
    p_fetch = sub.add_parser("fetch")
    p_fetch.add_argument("url")
    p_fetch.add_argument("--out", default="")
    p_verify = sub.add_parser("verify")
    p_verify.add_argument("src", help="URL 或本地 HTML 文件")
    p_verify.add_argument("config")
    p_verify.add_argument("--mode", choices=["auto", "chapter", "catalog"], default="auto")
    args = ap.parse_args()

    if args.cmd == "fetch":
        html, enc, eff = fetch(args.url)
        m = re.search(r"<title[^>]*>(.*?)</title>", html, re.S | re.I)
        title = re.sub(r"\s+", " ", m.group(1)).strip() if m else ""
        print(f"URL: {eff}\n编码: {enc}\n标题: {title}\n长度: {len(html)}")
        if args.out:
            open(args.out, "w", encoding="utf-8").write(html)
            print(f"已保存(UTF-8): {args.out}")
    else:
        try:
            verify(args.src, args.config, args.mode)
        except ImportError:
            print("缺少 beautifulsoup4，请先: pip install beautifulsoup4", file=sys.stderr)
            sys.exit(2)


if __name__ == "__main__":
    main()