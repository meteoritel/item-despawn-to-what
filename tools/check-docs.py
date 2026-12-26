#!/usr/bin/env python3
"""文档链接、禁用路径、指针方向与开发者文档防膨胀校验。

扫描仓库内所有 Markdown 文档，检查以下规则：
1) 相对链接必须可解析（悬空链接即违规）：直接命中目标文件，或补 `.md` 后命中
   （`docs/wiki/` 的页间链接是 GitHub Wiki 页名写法，不带扩展名）；
2) 现役文档不得出现禁用路径（归档路径：.local/archive、docs/archive）；
3) 现役文档不得反向指向 AGENTS.md：指针方向只能由 AGENTS.md 单向发出，
   其它文档以链接、路径或依赖方式指回即违规；
4) 开发者核心文档不得泄漏 Java 包路径、源码文件名（package-info.java 除外）、
   类/方法调用签名或 Java 类型声明语法；
5) 开发者核心文档不得出现文件数、类数、代码行数或字节数等静态体量统计。

退出码：0 = 通过；1 = 存在违规；2 = 配置错误（未找到 Markdown 文档）。
用法：python tools/check-docs.py [--root <仓库根目录>]
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

from toolslib.checks import CheckResult, Finding, run
from toolslib.repo import collect_files

FORBIDDEN_PATHS = (".local/archive", "docs/archive")
# 指针方向只由 AGENTS.md 单向发出：该文件自身豁免，其它文档出现其文件名即违规。
POINTER_ORIGIN = "AGENTS.md"
LINK_RE = re.compile(r"\[[^\]]*\]\(([^)\s]+)\)")
EXTERNAL_PREFIXES = ("http://", "https://", "mailto:", "#", "tel:")
FENCE = chr(96) * 3

# 开发者文档防膨胀门禁作用域（玩家 Wiki、历史 ADR 与 Agent 工作协议各自有独立约定）
DEV_DOC_SINGLE_FILES = ("docs/README.md", "docs/quickstart.md")
DEV_DOC_PREFIXES = ("docs/architecture/", "docs/contracts/", "docs/guides/", "docs/ops/")
JAVA_PACKAGE_RE = re.compile(
    r"\bcom\.meteorite\."
    r"|\b(?:common|fabric|neoforge)/(?:core|client|platform|src/main)/[a-z_]+"
    r"|\b(?:core|client)/(?:api|model|load|runtime|service|state|catalog|command|config|extension|host|network|registry|type|edit|net|ui)(?:/[a-z_]+)+\b"
)
JAVA_FILE_RE = re.compile(r"(?<![A-Za-z0-9_-])(?!package-info\.java(?![A-Za-z0-9_-]))[A-Za-z_][A-Za-z0-9_]*\.java\b")
JAVA_CALL_RE = re.compile(
    r"\b(?:public|private|protected)\s+(?:static\s+|final\s+|abstract\s+|sealed\s+)*(?:class|interface|enum|record)\b"
    r"|\b[A-Z][A-Za-z0-9_]*\.[a-z][A-Za-z0-9_]*\("
    r"|\b[a-z][a-zA-Z0-9_]+\(\)"
)
STATIC_METRIC_RE = re.compile(
    r"(?:共有|包含|总计|共)\s*\d+\s*(?:个|篇|条)?\s*(?:文件|类|接口|方法|行|KB|MB)"
    r"|\b\d+\s*(?:LOC|lines of code)\b",
    re.IGNORECASE,
)


def collect_docs(root: Path) -> list[Path]:
    return collect_files(root, ".md")


def is_dev_doc(rel: str) -> bool:
    return rel in DEV_DOC_SINGLE_FILES or rel.startswith(DEV_DOC_PREFIXES)


def link_exists(base: Path, clean: str) -> bool:
    """判断相对链接目标是否存在。

    GitHub Wiki 的页间链接写成不带扩展名的页面名，因此直接命中失败时再补 `.md` 试一次。
    """
    if (base / clean).resolve().exists():
        return True
    if clean.endswith(".md"):
        return False
    return (base / f"{clean}.md").resolve().exists()


def check(root: Path) -> CheckResult:
    docs = collect_docs(root)
    if not docs:
        raise ValueError(f"未找到任何 Markdown 文档：{root}")

    violations: list[tuple[str, int, str, str]] = []
    link_total = 0
    for doc in docs:
        rel = doc.relative_to(root).as_posix()
        text = doc.read_text(encoding="utf-8", errors="replace")
        dev_doc = is_dev_doc(rel)
        in_fence = False
        for line_no, line in enumerate(text.splitlines(), 1):
            if line.lstrip().startswith(FENCE):
                in_fence = not in_fence
                continue
            if in_fence:
                continue
            for forbidden in FORBIDDEN_PATHS:
                if forbidden in line:
                    violations.append((rel, line_no, "禁用路径", forbidden))
            if rel != POINTER_ORIGIN and POINTER_ORIGIN in line:
                violations.append((rel, line_no, "反向指针", POINTER_ORIGIN))
            for match in LINK_RE.finditer(line):
                target = match.group(1).strip()
                if not target or target.startswith(EXTERNAL_PREFIXES):
                    continue
                clean = target.split("#", 1)[0]
                if not clean:
                    continue
                link_total += 1
                if not link_exists(doc.parent, clean):
                    violations.append((rel, line_no, "悬空链接", target))
            if dev_doc:
                # 剔除 Markdown 链接目标，避免文档相对路径误命中包路径规则
                prose = LINK_RE.sub("", line)
                for pattern, kind in (
                    (JAVA_PACKAGE_RE, "禁止Java包路径"),
                    (JAVA_FILE_RE, "禁止Java文件名"),
                    (JAVA_CALL_RE, "禁止Java签名或调用"),
                    (STATIC_METRIC_RE, "禁止静态体量统计"),
                ):
                    hit = pattern.search(prose)
                    if hit:
                        violations.append((rel, line_no, kind, hit.group(0)))

    return CheckResult(
        [Finding(rel, kind, detail, line) for rel, line, kind, detail in violations],
        [f"扫描文档：{len(docs)} 个，相对链接：{link_total} 条"],
        "文档链接、禁用路径、指针方向与防膨胀检查通过：0 处违规。",
        "改指现行文档、删除失效指针或归档引用；反向指针写回 AGENTS.md；"
        "开发者文档中的包路径、类名、方法签名与静态计数请删除或下沉至源码 package-info.java / 公开类型 JavaDoc。",
    )


def main() -> int:
    return run(check, "文档链接与防膨胀校验")


if __name__ == "__main__":
    sys.exit(main())
