#!/usr/bin/env python3
"""移除源码注释，并在写入前备份原文件与每条被移除的注释，支持恢复。

用法：
    # 预览（默认不修改任何文件）
    python scripts/remove_code_comments.py strip
    python scripts/remove_code_comments.py strip app/src/main/java/.../Foo.kt

    # 实际执行（自动在 .comment-removal-backups/<时间戳>/ 下备份）
    python scripts/remove_code_comments.py strip --apply
    python scripts/remove_code_comments.py strip <文件或目录...> --apply

    # 从某次备份恢复全部文件，或只恢复指定文件
    python scripts/remove_code_comments.py restore .comment-removal-backups/<时间戳>
    python scripts/remove_code_comments.py restore .comment-removal-backups/<时间戳> --only app/src/.../Foo.kt

备份目录结构：
    manifest.json          原文件/清理后文件的 SHA-256、字节数、统计信息
    removed_comments.json  每个文件中被移除注释的原文、行号、列号与偏移量
    files/<相对路径>        被修改文件的完整原始字节（恢复时使用，保证逐字节还原）

支持的文件类型：
    .kt .kts .xml .aidl .js .pro .toml .properties

说明：
    - 默认只扫描源码，不处理 build 等构建产物；但不会误跳过源码包中名为 build 的目录。
    - Kotlin 支持嵌套块注释、普通/原始字符串、字符串模板中的代码、反引号标识符。
    - JavaScript 支持单双引号字符串、模板字符串、正则字面量（含字符类与转义）。
    - 保留 UTF-8 BOM 与原始换行风格；写入前会校验代码字符未被改动且无残留注释。
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import stat
import sys
import tempfile
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path, PurePosixPath

TOOL_NAME = "remove_code_comments"
TOOL_VERSION = 1
ROOT = Path(__file__).resolve().parent.parent
BACKUP_DIR_NAME = ".comment-removal-backups"
DEFAULT_BACKUP_ROOT = ROOT / BACKUP_DIR_NAME

CODE_EXTENSIONS = {".kt", ".kts", ".xml", ".aidl", ".js", ".pro", ".toml", ".properties"}
LANGUAGE_BY_EXT = {
    ".kt": "kotlin",
    ".kts": "kotlin",
    ".xml": "xml",
    ".aidl": "aidl",
    ".js": "js",
    ".pro": "pro",
    ".toml": "toml",
    ".properties": "properties",
}

EXCLUDED_ALWAYS = {
    ".gradle",
    ".kotlin",
    ".git",
    ".idea",
    ".vscode",
    ".trae",
    "node_modules",
    "__pycache__",
    ".cxx",
    ".externalNativeBuild",
    BACKUP_DIR_NAME,
}


class SourceFormatError(ValueError):
    """源码无法安全解析（未闭合注释/字符串或校验失败）。"""


@dataclass(frozen=True)
class CommentSpan:
    start: int
    end: int
    kind: str


def _sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _line_comment_end(text: str, i: int) -> int:
    n = len(text)
    while i < n and text[i] not in "\r\n":
        i += 1
    return i


# ---------------------------------------------------------------------------
# 词法扫描：只识别真正的注释，字符串/正则/CDATA 内的注释符号不算注释
# ---------------------------------------------------------------------------


def _find_kotlin_comments(text: str) -> list[CommentSpan]:
    spans: list[CommentSpan] = []
    n = len(text)

    def read_block_comment(i: int) -> int:
        start = i
        i += 2
        depth = 1
        while i < n and depth:
            if text.startswith("/*", i):
                depth += 1
                i += 2
            elif text.startswith("*/", i):
                depth -= 1
                i += 2
            else:
                i += 1
        if depth:
            raise SourceFormatError(f"未闭合的块注释（偏移 {start}）")
        spans.append(CommentSpan(start, i, "block"))
        return i

    def read_backtick(i: int) -> int:
        j = i + 1
        while j < n and text[j] not in "\r\n`":
            j += 1
        return j + 1 if j < n and text[j] == "`" else i + 1

    def read_char(i: int) -> int:
        i += 1
        while i < n:
            c = text[i]
            if c == "\\":
                i += 2
                continue
            if c == "'":
                return i + 1
            if c in "\r\n":
                return i
            i += 1
        return i

    def scan_code(i: int, inside_template: bool) -> int:
        depth = 0
        while i < n:
            c = text[i]
            if c == "/" and i + 1 < n:
                nxt = text[i + 1]
                if nxt == "/":
                    end = _line_comment_end(text, i + 2)
                    spans.append(CommentSpan(i, end, "line"))
                    i = end
                    continue
                if nxt == "*":
                    i = read_block_comment(i)
                    continue
            if c == '"':
                i = read_string(i)
                continue
            if c == "'":
                i = read_char(i)
                continue
            if c == "`":
                i = read_backtick(i)
                continue
            if inside_template:
                if c == "{":
                    depth += 1
                elif c == "}":
                    if depth == 0:
                        return i + 1
                    depth -= 1
            i += 1
        return i

    def read_string(i: int) -> int:
        if text.startswith('"""', i):
            i += 3
            while i < n:
                c = text[i]
                if c == '"':
                    # Kotlin 原始字符串结尾可连续出现 4/5 个引号：
                    # 多出的引号属于字符串内容，最后 3 个才是结束分隔符。
                    j = i
                    while j < n and text[j] == '"':
                        j += 1
                    if j - i >= 3:
                        return j
                    i = j
                    continue
                if c == "$" and i + 1 < n and text[i + 1] == "{":
                    i = scan_code(i + 2, True)
                    continue
                i += 1
            raise SourceFormatError(f"未闭合的 Kotlin 原始字符串（偏移 {i}）")

        i += 1
        while i < n:
            c = text[i]
            if c == "\\":
                i += 2
                continue
            if c == '"':
                return i + 1
            if c == "$" and i + 1 < n and text[i + 1] == "{":
                i = scan_code(i + 2, True)
                continue
            if c in "\r\n":
                return i
            i += 1
        return i

    scan_code(0, False)
    return spans


_JS_REGEX_PREFIX_KEYWORDS = {
    "return",
    "typeof",
    "instanceof",
    "in",
    "of",
    "new",
    "delete",
    "void",
    "throw",
    "case",
    "do",
    "else",
    "yield",
    "await",
    "export",
    "default",
}
_JS_CONTROL_KEYWORDS = {"if", "while", "for", "with"}


def _skip_js_string(text: str, i: int, quote: str) -> int:
    n = len(text)
    i += 1
    while i < n:
        c = text[i]
        if c == "\\":
            if i + 2 < n and text[i + 1] == "\r" and text[i + 2] == "\n":
                i += 3
            else:
                i += 2
            continue
        if c == quote:
            return i + 1
        if c in "\r\n":
            return i
        i += 1
    return i


def _try_scan_js_regex(text: str, i: int) -> int | None:
    """尝试把 i 处的 `/` 作为正则字面量扫描；同一行无法闭合则返回 None。"""
    n = len(text)
    j = i + 1
    in_class = False
    while j < n:
        c = text[j]
        if c in "\r\n":
            return None
        if c == "\\":
            j += 2
            continue
        if c == "[":
            in_class = True
        elif c == "]":
            in_class = False
        elif c == "/" and not in_class:
            j += 1
            while j < n and text[j].isalpha():
                j += 1
            return j
        j += 1
    return None


def _find_js_comments(text: str) -> list[CommentSpan]:
    spans: list[CommentSpan] = []
    n = len(text)

    def scan_code(i: int, inside_template: bool) -> int:
        regex_allowed = True
        after_dot = False
        last_word = ""
        brace_depth = 0
        paren_stack: list[bool] = []

        while i < n:
            c = text[i]
            if c.isspace():
                i += 1
                continue

            if c == "/" and i + 1 < n:
                nxt = text[i + 1]
                if nxt == "/":
                    end = _line_comment_end(text, i + 2)
                    spans.append(CommentSpan(i, end, "line"))
                    i = end
                    continue
                if nxt == "*":
                    start = i
                    j = text.find("*/", i + 2)
                    if j == -1:
                        raise SourceFormatError(f"未闭合的块注释（偏移 {start}）")
                    i = j + 2
                    spans.append(CommentSpan(start, i, "block"))
                    continue
                if regex_allowed:
                    end = _try_scan_js_regex(text, i)
                    if end is not None:
                        i = end
                        regex_allowed = False
                        after_dot = False
                        last_word = ""
                        continue

            if c in ('"', "'"):
                i = _skip_js_string(text, i, c)
                regex_allowed = False
                after_dot = False
                last_word = ""
                continue

            if c == "`":
                i = scan_template(i)
                regex_allowed = False
                after_dot = False
                last_word = ""
                continue

            if c == "{":
                brace_depth += 1
                i += 1
                regex_allowed = True
                after_dot = False
                last_word = ""
                continue

            if c == "}":
                if inside_template and brace_depth == 0:
                    return i + 1
                if brace_depth > 0:
                    brace_depth -= 1
                i += 1
                regex_allowed = True
                after_dot = False
                last_word = ""
                continue

            if c == "(":
                paren_stack.append(last_word in _JS_CONTROL_KEYWORDS)
                i += 1
                regex_allowed = True
                after_dot = False
                last_word = ""
                continue

            if c == ")":
                control = paren_stack.pop() if paren_stack else False
                i += 1
                regex_allowed = control
                after_dot = False
                last_word = ""
                continue

            if c == "[":
                i += 1
                regex_allowed = True
                after_dot = False
                last_word = ""
                continue

            if c == "]":
                i += 1
                regex_allowed = False
                after_dot = False
                last_word = ""
                continue

            if c.isalpha() or c in "_$" or ord(c) > 127:
                j = i + 1
                while j < n and (text[j].isalnum() or text[j] in "_$" or ord(text[j]) > 127):
                    j += 1
                word = text[i:j]
                regex_allowed = False if after_dot else word in _JS_REGEX_PREFIX_KEYWORDS
                after_dot = False
                last_word = word
                i = j
                continue

            if c.isdigit():
                j = i + 1
                while j < n and (text[j].isalnum() or text[j] in "._"):
                    j += 1
                i = j
                regex_allowed = False
                after_dot = False
                last_word = ""
                continue

            if c == ".":
                if text.startswith("...", i):
                    i += 3
                    regex_allowed = True
                    after_dot = False
                elif i + 1 < n and text[i + 1].isdigit():
                    j = i + 1
                    while j < n and (text[j].isalnum() or text[j] in "._"):
                        j += 1
                    i = j
                    regex_allowed = False
                    after_dot = False
                else:
                    i += 1
                    regex_allowed = False
                    after_dot = True
                last_word = ""
                continue

            if c == "?":
                if i + 1 < n and text[i + 1] == ".":
                    i += 2
                    regex_allowed = False
                    after_dot = True
                else:
                    i += 1
                    regex_allowed = True
                    after_dot = False
                last_word = ""
                continue

            if c in "+-" and i + 1 < n and text[i + 1] == c:
                i += 2
                regex_allowed = False
                after_dot = False
                last_word = ""
                continue

            if c == "=" and i + 1 < n and text[i + 1] == ">":
                i += 2
                regex_allowed = True
                after_dot = False
                last_word = ""
                continue

            # 其余单字符标点/运算符
            i += 1
            regex_allowed = True
            after_dot = False
            last_word = ""

        return i

    def scan_template(i: int) -> int:
        i += 1
        while i < n:
            c = text[i]
            if c == "\\":
                if i + 2 < n and text[i + 1] == "\r" and text[i + 2] == "\n":
                    i += 3
                else:
                    i += 2
                continue
            if c == "`":
                return i + 1
            if c == "$" and i + 1 < n and text[i + 1] == "{":
                i = scan_code(i + 2, True)
                continue
            i += 1
        raise SourceFormatError("未闭合的 JavaScript 模板字符串")

    scan_code(0, False)
    return spans


def _find_aidl_comments(text: str) -> list[CommentSpan]:
    spans: list[CommentSpan] = []
    i = 0
    n = len(text)
    while i < n:
        c = text[i]
        if c == "/" and i + 1 < n:
            nxt = text[i + 1]
            if nxt == "/":
                end = _line_comment_end(text, i + 2)
                spans.append(CommentSpan(i, end, "line"))
                i = end
                continue
            if nxt == "*":
                j = text.find("*/", i + 2)
                if j == -1:
                    raise SourceFormatError(f"未闭合的块注释（偏移 {i}）")
                spans.append(CommentSpan(i, j + 2, "block"))
                i = j + 2
                continue
        if c in ('"', "'"):
            i = _skip_js_string(text, i, c)
            continue
        i += 1
    return spans


def _find_xml_comments(text: str) -> list[CommentSpan]:
    spans: list[CommentSpan] = []
    i = 0
    n = len(text)
    while i < n:
        if text.startswith("<![CDATA[", i):
            j = text.find("]]>", i + 9)
            if j == -1:
                raise SourceFormatError(f"未闭合的 CDATA（偏移 {i}）")
            i = j + 3
            continue
        if text.startswith("<!--", i):
            j = text.find("-->", i + 4)
            if j == -1:
                raise SourceFormatError(f"未闭合的 XML 注释（偏移 {i}）")
            spans.append(CommentSpan(i, j + 3, "xml"))
            i = j + 3
            continue
        if text.startswith("<?", i):
            j = text.find("?>", i + 2)
            if j != -1:
                i = j + 2
                continue
        i += 1
    return spans


def _find_proguard_comments(text: str) -> list[CommentSpan]:
    spans: list[CommentSpan] = []
    i = 0
    n = len(text)
    while i < n:
        c = text[i]
        if c == "#":
            end = _line_comment_end(text, i + 1)
            spans.append(CommentSpan(i, end, "hash"))
            i = end
            continue
        if c in ('"', "'"):
            quote = c
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == quote:
                    i += 1
                    break
                i += 1
            continue
        i += 1
    return spans


def _find_toml_comments(text: str) -> list[CommentSpan]:
    spans: list[CommentSpan] = []
    i = 0
    n = len(text)
    while i < n:
        c = text[i]
        if c == "#":
            end = _line_comment_end(text, i + 1)
            spans.append(CommentSpan(i, end, "hash"))
            i = end
            continue
        if text.startswith('"""', i):
            i += 3
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text.startswith('"""', i):
                    i += 3
                    extra = 0
                    while i < n and text[i] == '"' and extra < 2:
                        i += 1
                        extra += 1
                    break
                i += 1
            else:
                raise SourceFormatError("未闭合的 TOML 多行字符串")
            continue
        if text.startswith("'''", i):
            j = text.find("'''", i + 3)
            if j == -1:
                raise SourceFormatError("未闭合的 TOML 多行字面量字符串")
            i = j + 3
            extra = 0
            while i < n and text[i] == "'" and extra < 2:
                i += 1
                extra += 1
            continue
        if c == '"':
            i += 1
            while i < n:
                if text[i] == "\\":
                    i += 2
                    continue
                if text[i] == '"':
                    i += 1
                    break
                if text[i] in "\r\n":
                    break
                i += 1
            continue
        if c == "'":
            j = text.find("'", i + 1)
            i = j + 1 if j != -1 else i + 1
            continue
        i += 1
    return spans


def _find_properties_comments(text: str) -> list[CommentSpan]:
    spans: list[CommentSpan] = []
    i = 0
    n = len(text)
    while i < n:
        j = i
        while j < n and text[j] not in "\r\n":
            j += 1
        line = text[i:j]
        m = re.match(r"[ \t\f]*([#!])", line)
        if m:
            spans.append(CommentSpan(i + m.start(1), j, "hash"))
        if j < n and text[j] == "\r" and j + 1 < n and text[j + 1] == "\n":
            i = j + 2
        else:
            i = j + 1
    return spans


def find_comments(text: str, ext: str) -> list[CommentSpan]:
    lang = LANGUAGE_BY_EXT.get(ext.lower())
    if lang == "kotlin":
        return _find_kotlin_comments(text)
    if lang == "xml":
        return _find_xml_comments(text)
    if lang == "js":
        return _find_js_comments(text)
    if lang == "aidl":
        return _find_aidl_comments(text)
    if lang == "pro":
        return _find_proguard_comments(text)
    if lang == "toml":
        return _find_toml_comments(text)
    if lang == "properties":
        return _find_properties_comments(text)
    raise ValueError(f"不支持的文件类型: {ext}")


# ---------------------------------------------------------------------------
# 注释移除与完整性校验
# ---------------------------------------------------------------------------


def _remove_one(text: str, start: int, end: int, *, xml_mode: bool) -> str:
    """从右向左逐个移除注释，使左侧注释偏移保持有效。"""
    n = len(text)
    line_start = text.rfind("\n", 0, start) + 1
    nl = text.find("\n", end)
    line_end = n if nl == -1 else nl
    content_end = line_end
    if content_end > end and text[content_end - 1] == "\r":
        content_end -= 1

    before = text[line_start:start]
    after = text[end:content_end]
    before_empty = not before.strip()
    after_empty = not after.strip()

    if xml_mode:
        # XML 注释不产生文本内容：非独占行时只删注释本身，避免改变文本节点空白；
        # 独占一行的注释则连行一起移除。
        if before_empty and after_empty:
            cut_end = line_end + 1 if line_end < n else line_end
            return text[:line_start] + text[cut_end:]
        return text[:start] + text[end:]

    if before_empty and after_empty:
        # 整行只有注释（可跨多行）：移除整行，避免留下空行。
        cut_end = line_end + 1 if line_end < n else line_end
        return text[:line_start] + text[cut_end:]

    if after_empty:
        # 行尾注释：去掉代码后的空白和注释，保留行结束符。
        del_start = line_start + len(before.rstrip())
        return text[:del_start] + text[content_end:]

    if before_empty:
        # 行首块注释后还有代码：保留缩进，删除注释及其后的空白（可跨行）。
        non_ws = re.search(r"\S", after)
        assert non_ws is not None
        after_code = end + non_ws.start()
        return text[:start] + text[after_code:]

    # 代码中间的块注释：删除注释及其两侧空白，并插入分隔符。
    del_start = line_start + len(before.rstrip())
    non_ws = re.search(r"\S", after)
    assert non_ws is not None
    after_code = end + non_ws.start()
    ws_after = text[end:after_code]
    removed_segment = text[del_start:after_code]
    if "\n" in removed_segment:
        # 跨行块注释可能承担换行分隔作用，替换为换行 + 原代码前空白，避免两条语句粘连。
        eol_match = re.search(r"\r\n|\n|\r", removed_segment)
        assert eol_match is not None
        separator = eol_match.group(0) + ws_after
    else:
        separator = " "
    return text[:del_start] + separator + text[after_code:]


def _code_signature(text: str, comments: list[CommentSpan]) -> str:
    """去掉注释与所有空白后的代码签名，用于校验除注释/空白外未改动任何字符。"""
    pieces: list[str] = []
    pos = 0
    for span in comments:
        if span.start < pos:
            raise SourceFormatError("检测到重叠的注释区间")
        pieces.append(text[pos:span.start])
        pos = span.end
    pieces.append(text[pos:])
    return "".join("".join(pieces).split())


def strip_comments(text: str, ext: str) -> tuple[str, list[dict[str, object]]]:
    comments = sorted(find_comments(text, ext), key=lambda item: item.start)
    if not comments:
        return text, []

    for left, right in zip(comments, comments[1:]):
        if left.end > right.start:
            raise SourceFormatError("检测到重叠的注释区间")

    records: list[dict[str, object]] = []
    for span in comments:
        line = text.count("\n", 0, span.start) + 1
        column = span.start - (text.rfind("\n", 0, span.start) + 1) + 1
        records.append(
            {
                "kind": span.kind,
                "line": line,
                "column": column,
                "start": span.start,
                "end": span.end,
                "text": text[span.start : span.end],
            }
        )

    xml_mode = LANGUAGE_BY_EXT[ext.lower()] == "xml"
    working = text
    for span in reversed(comments):
        working = _remove_one(working, span.start, span.end, xml_mode=xml_mode)

    # 文件以注释开头时，删除注释后可能留下无意义的开头空行。
    first_non_ws = len(text) - len(text.lstrip())
    if first_non_ws < len(text) and any(
        span.start <= first_non_ws < span.end for span in comments
    ):
        working = working.lstrip("\r\n")

    remaining = find_comments(working, ext)
    if remaining:
        first = remaining[0]
        raise SourceFormatError(f"移除后仍检测到注释（偏移 {first.start}）")
    if _code_signature(text, comments) != _code_signature(working, remaining):
        raise SourceFormatError("完整性校验失败：注释之外的代码字符发生变化")

    return working, records


# ---------------------------------------------------------------------------
# 文件扫描、编解码与备份
# ---------------------------------------------------------------------------


def _decode_utf8(raw: bytes) -> tuple[str, bool]:
    has_bom = raw.startswith(b"\xef\xbb\xbf")
    body = raw[3:] if has_bom else raw
    return body.decode("utf-8"), has_bom


def _encode_utf8(text: str, has_bom: bool) -> bytes:
    data = text.encode("utf-8")
    return b"\xef\xbb\xbf" + data if has_bom else data


def _relative_posix(path: Path, root: Path) -> str:
    return path.resolve().relative_to(root.resolve()).as_posix()


def _is_excluded_dir(
    path: Path,
    name: str,
    root: Path,
    excluded_backup_root: Path | None,
) -> bool:
    if name in EXCLUDED_ALWAYS:
        return True
    rel_parts = path.resolve().relative_to(root.resolve()).parts
    # 仅跳过根目录与一级模块目录下的 build（Gradle 构建输出）；
    # 源码包路径中的 .../build/... 必须保留。
    if name == "build" and len(rel_parts) <= 2:
        return True
    if name == "dist" and len(rel_parts) == 1:
        return True
    if excluded_backup_root is not None:
        resolved = path.resolve()
        if resolved == excluded_backup_root or excluded_backup_root in resolved.parents:
            return True
    return False


def collect_target_files(
    targets: list[str],
    *,
    root: Path,
    backup_root: Path,
) -> list[Path]:
    backup_resolved = backup_root.resolve()
    excluded_backup_root = None if backup_resolved == root.resolve() else backup_resolved
    found: dict[Path, None] = {}

    for raw in targets:
        path = Path(raw)
        if not path.is_absolute():
            path = Path.cwd() / path
        path = path.resolve()
        if not path.exists():
            raise FileNotFoundError(f"目标不存在: {raw}")
        try:
            path.relative_to(root.resolve())
        except ValueError as exc:
            raise ValueError(f"目标必须位于项目根目录内: {raw}") from exc

        if path.is_file():
            if path.suffix.lower() not in CODE_EXTENSIONS:
                raise ValueError(f"不支持的文件类型: {raw}")
            found[path] = None
            continue

        if not path.is_dir():
            raise ValueError(f"目标既不是文件也不是目录: {raw}")

        for dirpath, dirnames, filenames in os.walk(path):
            current = Path(dirpath)
            dirnames[:] = sorted(
                name
                for name in dirnames
                if not _is_excluded_dir(
                    current / name, name, root, excluded_backup_root
                )
            )
            for filename in sorted(filenames):
                file_path = current / filename
                if file_path.suffix.lower() in CODE_EXTENSIONS and not file_path.is_symlink():
                    found[file_path.resolve()] = None

    return sorted(found, key=lambda item: _relative_posix(item, root))


def _unique_backup_dir(backup_root: Path) -> Path:
    backup_root.mkdir(parents=True, exist_ok=True)
    base = datetime.now().strftime("%Y%m%d-%H%M%S")
    for suffix in ("",) + tuple(f"-{i:02d}" for i in range(1, 100)):
        candidate = backup_root / (base + suffix)
        try:
            candidate.mkdir()
            return candidate
        except FileExistsError:
            continue
    raise RuntimeError("无法创建唯一的备份目录")


def _atomic_write_bytes(path: Path, data: bytes, mode_from: Path | None = None) -> None:
    fd, temp_name = tempfile.mkstemp(prefix=".comment-strip-", dir=str(path.parent))
    try:
        with os.fdopen(fd, "wb") as handle:
            handle.write(data)
            handle.flush()
            os.fsync(handle.fileno())
        if mode_from is not None and mode_from.exists():
            try:
                os.chmod(temp_name, stat.S_IMODE(os.stat(mode_from).st_mode))
            except OSError:
                pass
        os.replace(temp_name, path)
    except BaseException:
        try:
            os.unlink(temp_name)
        except OSError:
            pass
        raise


def _write_json(path: Path, payload: object) -> None:
    path.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
        newline="\n",
    )


def _now_iso() -> str:
    return datetime.now().astimezone().isoformat(timespec="seconds")


# ---------------------------------------------------------------------------
# strip 命令
# ---------------------------------------------------------------------------


@dataclass
class PlannedChange:
    path: Path
    rel: str
    raw_before: bytes
    raw_after: bytes
    records: list[dict[str, object]]
    has_bom: bool


def _plan_changes(
    files: list[Path],
    root: Path,
) -> tuple[list[PlannedChange], list[tuple[str, str]]]:
    changes: list[PlannedChange] = []
    errors: list[tuple[str, str]] = []
    for path in files:
        rel = _relative_posix(path, root)
        ext = path.suffix.lower()
        try:
            raw_before = path.read_bytes()
            text, has_bom = _decode_utf8(raw_before)
            cleaned_text, records = strip_comments(text, ext)
            if not records:
                continue
            raw_after = _encode_utf8(cleaned_text, has_bom)
            changes.append(
                PlannedChange(
                    path=path,
                    rel=rel,
                    raw_before=raw_before,
                    raw_after=raw_after,
                    records=records,
                    has_bom=has_bom,
                )
            )
        except (OSError, UnicodeDecodeError, SourceFormatError, ValueError) as exc:
            errors.append((rel, str(exc)))
    return changes, errors


def _print_plan(
    changes: list[PlannedChange],
    errors: list[tuple[str, str]],
    *,
    files_scanned: int,
    apply: bool,
    backup_root: Path,
    verbose: bool,
) -> None:
    mode_label = "执行" if apply else "预览"
    total_comments = sum(len(item.records) for item in changes)
    bytes_before = sum(len(item.raw_before) for item in changes)
    bytes_after = sum(len(item.raw_after) for item in changes)
    print(
        f"[{mode_label}] 扫描 {files_scanned} 个文件，"
        f"{len(changes)} 个含注释，共 {total_comments} 处，"
        f"预计字节变化 {bytes_after - bytes_before:+d}"
    )

    show_files = verbose or len(changes) <= 40
    if show_files:
        for item in changes:
            print(
                f"  {item.rel}: {len(item.records)} 处注释, "
                f"{len(item.raw_after) - len(item.raw_before):+d} 字节"
            )
    elif changes:
        by_ext: dict[str, list[PlannedChange]] = {}
        for item in changes:
            by_ext.setdefault(item.path.suffix.lower(), []).append(item)
        for ext in sorted(by_ext):
            group = by_ext[ext]
            comments = sum(len(entry.records) for entry in group)
            print(f"  {ext}: {len(group)} 个文件, {comments} 处注释")
        print("  （--verbose 可列出全部文件）")

    if errors:
        print(f"发现 {len(errors)} 个无法安全处理的文件：")
        for rel, message in errors:
            print(f"  {rel}: {message}")
    if apply and changes:
        print(f"备份根目录: {backup_root}")


def _apply_changes(
    changes: list[PlannedChange],
    *,
    files_scanned: int,
    root: Path,
    backup_root: Path,
) -> Path:
    backup_dir = _unique_backup_dir(backup_root)
    created_at = _now_iso()

    manifest_files: list[dict[str, object]] = []
    removed_by_file: dict[str, list[dict[str, object]]] = {}

    try:
        for item in changes:
            backup_file_rel = f"files/{item.rel}"
            backup_path = backup_dir / Path(*PurePosixPath(backup_file_rel).parts)
            backup_path.parent.mkdir(parents=True, exist_ok=True)
            backup_path.write_bytes(item.raw_before)
            if _sha256(backup_path.read_bytes()) != _sha256(item.raw_before):
                raise OSError(f"备份写入校验失败: {item.rel}")

            removed_by_file[item.rel] = item.records
            manifest_files.append(
                {
                    "path": item.rel,
                    "original_sha256": _sha256(item.raw_before),
                    "cleaned_sha256": _sha256(item.raw_after),
                    "bytes_before": len(item.raw_before),
                    "bytes_after": len(item.raw_after),
                    "comments_removed": len(item.records),
                    "removed_chars": sum(len(str(entry["text"])) for entry in item.records),
                    "backup_file": backup_file_rel,
                }
            )

        _write_json(
            backup_dir / "removed_comments.json",
            {
                "tool": TOOL_NAME,
                "version": TOOL_VERSION,
                "created_at": created_at,
                "root": str(root),
                "files": removed_by_file,
            },
        )

        by_extension: dict[str, dict[str, int]] = {}
        for entry in manifest_files:
            ext = Path(str(entry["path"])).suffix.lower()
            bucket = by_extension.setdefault(ext, {"files_changed": 0, "comments_removed": 0})
            bucket["files_changed"] += 1
            bucket["comments_removed"] += int(entry["comments_removed"])

        manifest = {
            "tool": TOOL_NAME,
            "version": TOOL_VERSION,
            "created_at": created_at,
            "root": str(root),
            "backup_dir": str(backup_dir),
            "files_scanned": files_scanned,
            "files_changed": len(manifest_files),
            "comments_removed": sum(int(entry["comments_removed"]) for entry in manifest_files),
            "bytes_before": sum(int(entry["bytes_before"]) for entry in manifest_files),
            "bytes_after": sum(int(entry["bytes_after"]) for entry in manifest_files),
            "by_extension": by_extension,
            "files": manifest_files,
        }
        # manifest 最后写入：只有备份完整后，该目录才会被 restore 视为有效备份。
        _write_json(backup_dir / "manifest.json", manifest)
    except BaseException:
        print(f"备份创建失败，未修改任何源码文件；不完整目录: {backup_dir}", file=sys.stderr)
        raise

    for item in changes:
        _atomic_write_bytes(item.path, item.raw_after, mode_from=item.path)

    return backup_dir


def command_strip(args: argparse.Namespace) -> int:
    backup_root = Path(args.backup_root)
    if not backup_root.is_absolute():
        backup_root = (Path.cwd() / backup_root).resolve()
    else:
        backup_root = backup_root.resolve()

    targets = args.paths or [str(ROOT)]
    try:
        files = collect_target_files(targets, root=ROOT, backup_root=backup_root)
    except (OSError, ValueError) as exc:
        print(f"错误: {exc}", file=sys.stderr)
        return 2

    changes, errors = _plan_changes(files, ROOT)
    _print_plan(
        changes,
        errors,
        files_scanned=len(files),
        apply=args.apply,
        backup_root=backup_root,
        verbose=args.verbose,
    )

    if errors:
        print("存在无法安全解析的文件，已中止；未修改任何源码文件。", file=sys.stderr)
        return 1
    if not changes:
        print("没有需要移除的注释。")
        return 0
    if not args.apply:
        print("当前为预览模式；加 --apply 才会备份并写入。")
        return 0

    backup_dir = _apply_changes(
        changes,
        files_scanned=len(files),
        root=ROOT,
        backup_root=backup_root,
    )
    print(f"已移除 {len(changes)} 个文件中的注释并完成备份。")
    print(f"备份目录: {backup_dir}")
    print(
        "恢复命令: python scripts/remove_code_comments.py restore "
        f"\"{backup_dir}\""
    )
    return 0


# ---------------------------------------------------------------------------
# restore 命令
# ---------------------------------------------------------------------------


def _normalize_only_path(raw: str) -> str:
    path = Path(raw.replace("\\", "/"))
    if path.is_absolute():
        return path.resolve().relative_to(ROOT.resolve()).as_posix()
    return PurePosixPath(raw.replace("\\", "/")).as_posix()


def command_restore(args: argparse.Namespace) -> int:
    backup_arg = Path(args.backup)
    backup_dir = backup_arg if backup_arg.is_absolute() else (Path.cwd() / backup_arg)
    backup_dir = backup_dir.resolve()
    manifest_path = backup_dir / "manifest.json"
    if not manifest_path.is_file():
        print(f"错误: 找不到备份清单: {manifest_path}", file=sys.stderr)
        return 2

    try:
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        entries = manifest["files"]
        if not isinstance(entries, list):
            raise ValueError("manifest.files 格式错误")
    except (OSError, ValueError, KeyError, json.JSONDecodeError) as exc:
        print(f"错误: 备份清单无效: {exc}", file=sys.stderr)
        return 2

    only: set[str] | None = None
    if args.only:
        only = set()
        for raw in args.only:
            try:
                only.add(_normalize_only_path(raw))
            except ValueError:
                print(f"错误: --only 路径不在项目内: {raw}", file=sys.stderr)
                return 2

    matched_only: set[str] = set()
    restored: list[str] = []
    already_original: list[str] = []
    skipped_modified: list[str] = []
    errors: list[tuple[str, str]] = []

    for entry in entries:
        try:
            rel = PurePosixPath(str(entry["path"]))
            if rel.is_absolute() or ".." in rel.parts:
                raise ValueError("非法路径")
            rel_str = rel.as_posix()
            if only is not None and rel_str not in only:
                continue
            if only is not None:
                matched_only.add(rel_str)

            target = (ROOT / Path(*rel.parts)).resolve()
            target.relative_to(ROOT.resolve())

            backup_rel = PurePosixPath(str(entry["backup_file"]))
            if backup_rel.is_absolute() or ".." in backup_rel.parts:
                raise ValueError("非法备份路径")
            backup_file = (backup_dir / Path(*backup_rel.parts)).resolve()
            backup_file.relative_to(backup_dir)
            if not backup_file.is_file():
                raise FileNotFoundError(f"缺少备份文件: {backup_file}")

            original_bytes = backup_file.read_bytes()
            expected_original_sha = str(entry["original_sha256"])
            expected_cleaned_sha = str(entry["cleaned_sha256"])
            if _sha256(original_bytes) != expected_original_sha:
                raise ValueError("备份文件 SHA-256 与清单不一致")
        except (OSError, ValueError, KeyError, TypeError) as exc:
            rel_label = str(entry.get("path", "<未知>")) if isinstance(entry, dict) else "<未知>"
            errors.append((rel_label, str(exc)))
            continue

        if target.exists():
            current_bytes = target.read_bytes()
            current_sha = _sha256(current_bytes)
            if current_sha == expected_original_sha:
                already_original.append(rel_str)
                continue
            if current_sha != expected_cleaned_sha and not args.force:
                skipped_modified.append(rel_str)
                continue

        target.parent.mkdir(parents=True, exist_ok=True)
        _atomic_write_bytes(target, original_bytes, mode_from=target if target.exists() else None)
        restored.append(rel_str)

    if only is not None:
        unmatched = sorted(only - matched_only)
        if unmatched:
            print("错误: 以下 --only 路径不在备份清单中:", file=sys.stderr)
            for item in unmatched:
                print(f"  {item}", file=sys.stderr)
            return 2

    for rel_str in restored:
        print(f"  已恢复 {rel_str}")
    if already_original:
        print(f"{len(already_original)} 个文件已经是原始内容，无需恢复。")
    if skipped_modified:
        print(
            f"跳过 {len(skipped_modified)} 个清理后被修改过的文件（加 --force 可强制覆盖）:",
            file=sys.stderr,
        )
        for rel_str in skipped_modified:
            print(f"  {rel_str}", file=sys.stderr)
    for rel_label, message in errors:
        print(f"  错误 {rel_label}: {message}", file=sys.stderr)

    print(f"恢复完成: {len(restored)} 个已恢复，{len(already_original)} 个原本未变，{len(skipped_modified) + len(errors)} 个未恢复。")
    return 1 if (errors or skipped_modified) else 0


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="remove_code_comments.py",
        description="移除源码注释，自动备份原文件与被移除的注释，并支持恢复。",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=(
            "示例:\n"
            "  python scripts/remove_code_comments.py strip\n"
            "  python scripts/remove_code_comments.py strip --apply\n"
            "  python scripts/remove_code_comments.py strip app/src/.../Foo.kt --apply\n"
            "  python scripts/remove_code_comments.py restore .comment-removal-backups/<时间戳>\n"
        ),
    )
    subparsers = parser.add_subparsers(dest="command", required=True)

    strip_parser = subparsers.add_parser(
        "strip",
        help="移除注释（默认仅预览；--apply 才写入并备份）",
    )
    strip_parser.add_argument(
        "paths",
        nargs="*",
        help="要处理的文件或目录（默认项目根目录；相对路径按当前工作目录解析）",
    )
    strip_parser.add_argument(
        "--apply",
        action="store_true",
        help="实际写入文件；写入前自动创建包含原文件备份的备份目录",
    )
    strip_parser.add_argument(
        "--backup-root",
        default=str(DEFAULT_BACKUP_ROOT),
        help=f"备份根目录（默认: {DEFAULT_BACKUP_ROOT}）",
    )
    strip_parser.add_argument(
        "--verbose",
        action="store_true",
        help="列出所有将被修改的文件",
    )
    strip_parser.set_defaults(func=command_strip)

    restore_parser = subparsers.add_parser(
        "restore",
        help="从一次备份恢复原文件",
    )
    restore_parser.add_argument("backup", help="备份目录（包含 manifest.json 的那一层）")
    restore_parser.add_argument(
        "--only",
        action="append",
        default=[],
        metavar="REL_PATH",
        help="只恢复指定相对路径，可重复指定",
    )
    restore_parser.add_argument(
        "--force",
        action="store_true",
        help="即使文件在清理后又被修改过，也强制恢复为备份内容",
    )
    restore_parser.set_defaults(func=command_restore)

    return parser


def main(argv: list[str] | None = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)
    return int(args.func(args))


if __name__ == "__main__":
    raise SystemExit(main())
