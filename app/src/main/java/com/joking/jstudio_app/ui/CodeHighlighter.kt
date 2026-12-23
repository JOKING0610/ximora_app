package com.joking.jstudio_app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle

internal object CodeHighlighter {

    private const val MAX_HIGHLIGHT_CHARS = 24_000


    private val KEYWORD = SpanStyle(color = Color(0xFF82AAFF))
    private val STRING = SpanStyle(color = Color(0xFFA5D6A7))
    private val NUMBER = SpanStyle(color = Color(0xFFF2C14E))
    private val COMMENT = SpanStyle(color = Color(0xFF6B7A99), fontStyle = FontStyle.Italic)
    private val ANNOTATION = SpanStyle(color = Color(0xFFC792EA))
    private val FUNC = SpanStyle(color = Color(0xFF56C8B8))
    private val KEY = SpanStyle(color = Color(0xFF79C0FF))
    private val TAG = SpanStyle(color = Color(0xFF7EE787))


    fun highlight(code: String, lang: String?): AnnotatedString {
        if (code.isEmpty() || code.length > MAX_HIGHLIGHT_CHARS) return AnnotatedString(code)
        return when (val conf = confFor(lang)) {
            null -> AnnotatedString(code)
            MARKUP -> highlightMarkup(code)
            else -> scan(code, conf)
        }
    }


    private class Delim(val open: String, val close: String, val escapes: Boolean = true)

    private class TokenConf(
        val keywords: Set<String> = emptySet(),
        val lineComments: List<String> = emptyList(),
        val blockComments: List<Pair<String, String>> = emptyList(),
        val strings: List<Delim> = emptyList(),
        val annotations: Boolean = false,
        val jsonKeys: Boolean = false,
        val hashHex: Boolean = false,
        val caseInsensitive: Boolean = false,
    )

    private val MARKUP = TokenConf()

    private const val BOUNDARY = "{}()[];,=<>+-*/%!&|^~:."

    private fun kw(vararg words: String): Set<String> = linkedSetOf(*words)


    private val KOTLIN = TokenConf(
        keywords = kw(
            "package", "import", "as", "val", "var", "fun", "class", "object", "interface", "enum",
            "sealed", "data", "when", "if", "else", "for", "while", "do", "return", "try", "catch",
            "finally", "throw", "null", "true", "false", "this", "super", "is", "in", "out", "by",
            "lateinit", "const", "companion", "init", "constructor", "override", "open", "abstract",
            "final", "internal", "private", "protected", "public", "suspend", "inline", "operator",
            "infix", "reified", "vararg", "where", "typealias", "expect", "actual", "external",
            "tailrec", "annotation", "field", "it", "break", "continue", "value", "noinline",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("//"),
        strings = listOf(
            Delim("\"\"\"", "\"\"\""),
            Delim("\"", "\""),
            Delim("'", "'"),
            Delim("`", "`"),
        ),
        annotations = true,
    )

    private val JAVA = TokenConf(
        keywords = kw(
            "package", "import", "public", "private", "protected", "class", "interface", "enum",
            "extends", "implements", "static", "final", "abstract", "void", "int", "long", "short",
            "byte", "char", "boolean", "float", "double", "new", "return", "if", "else", "for",
            "while", "do", "switch", "case", "break", "continue", "try", "catch", "finally",
            "throw", "throws", "null", "true", "false", "this", "super", "instanceof",
            "synchronized", "volatile", "transient", "native", "assert", "var", "record", "sealed",
            "permits", "yield", "module", "requires", "exports", "opens", "provides", "uses",
            "with", "default", "strictfp", "goto", "const",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("//"),
        strings = listOf(Delim("\"", "\""), Delim("'", "'")),
        annotations = true,
    )

    private val JS = TokenConf(
        keywords = kw(
            "function", "var", "let", "const", "if", "else", "for", "while", "do", "switch", "case",
            "break", "continue", "return", "try", "catch", "finally", "throw", "class", "extends",
            "implements", "new", "this", "super", "typeof", "instanceof", "in", "of", "null",
            "undefined", "true", "false", "async", "await", "yield", "static", "get", "set",
            "import", "export", "from", "as", "default", "delete", "void", "debugger", "with",
            "interface", "type", "enum", "namespace", "declare", "readonly", "public", "private",
            "protected", "abstract", "any", "string", "number", "boolean", "object", "symbol",
            "unknown", "never", "keyof", "infer", "is", "asserts", "satisfies", "override",
            "accessor", "module",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("//"),
        strings = listOf(
            Delim("`", "`"),
            Delim("\"", "\""),
            Delim("'", "'"),
        ),
        annotations = true,
    )

    private val PYTHON = TokenConf(
        keywords = kw(
            "def", "class", "if", "elif", "else", "for", "while", "break", "continue", "return",
            "import", "from", "as", "pass", "raise", "try", "except", "finally", "with", "lambda",
            "global", "nonlocal", "yield", "assert", "del", "in", "is", "not", "and", "or", "None",
            "True", "False", "async", "await", "match", "case",
        ),
        lineComments = listOf("#"),
        strings = listOf(
            Delim("\"\"\"", "\"\"\""),
            Delim("'''", "'''"),
            Delim("\"", "\""),
            Delim("'", "'"),
        ),
        annotations = true,
    )

    private val CPP = TokenConf(
        keywords = kw(
            "auto", "break", "case", "char", "const", "continue", "default", "do", "double", "else",
            "enum", "extern", "float", "for", "goto", "if", "inline", "int", "long", "register",
            "restrict", "return", "short", "signed", "sizeof", "static", "struct", "switch",
            "typedef", "union", "unsigned", "void", "volatile", "while", "class", "new", "delete",
            "this", "virtual", "override", "final", "private", "public", "protected", "template",
            "typename", "namespace", "using", "try", "catch", "throw", "operator", "friend",
            "explicit", "mutable", "constexpr", "nullptr", "NULL", "true", "false", "bool",
            "wchar_t", "concept", "requires", "co_await", "co_yield", "co_return", "consteval",
            "constinit", "export", "import", "module", "alignas", "alignof", "decltype", "noexcept",
            "static_assert", "static_cast", "dynamic_cast", "const_cast", "reinterpret_cast",
            "thread_local",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("//"),
        strings = listOf(Delim("\"", "\""), Delim("'", "'")),
        annotations = true,
    )

    private val CSHARP = TokenConf(
        keywords = kw(
            "using", "namespace", "class", "struct", "interface", "enum", "record", "static",
            "readonly", "const", "public", "private", "protected", "internal", "abstract", "sealed",
            "virtual", "override", "new", "return", "if", "else", "for", "foreach", "while", "do",
            "switch", "case", "break", "continue", "try", "catch", "finally", "throw", "null",
            "true", "false", "this", "base", "is", "as", "in", "out", "ref", "params", "var",
            "dynamic", "async", "await", "yield", "get", "set", "value", "nameof", "typeof",
            "sizeof", "lock", "checked", "unchecked", "fixed", "unsafe", "event", "delegate",
            "operator", "implicit", "explicit", "partial", "where", "when", "select", "from",
            "let", "orderby", "group", "by", "into", "string", "int", "long", "short", "byte",
            "char", "bool", "float", "double", "decimal", "object", "void", "uint", "ulong",
            "ushort", "sbyte",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("//"),
        strings = listOf(Delim("\"", "\""), Delim("'", "'")),
        annotations = true,
    )

    private val GO = TokenConf(
        keywords = kw(
            "package", "import", "func", "var", "const", "type", "struct", "interface", "map",
            "chan", "go", "defer", "select", "switch", "case", "default", "if", "else", "for",
            "range", "break", "continue", "return", "fallthrough", "nil", "true", "false", "iota",
            "make", "new", "len", "cap", "append", "copy", "delete", "panic", "recover", "close",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("//"),
        strings = listOf(Delim("\"", "\""), Delim("`", "`"), Delim("'", "'")),
    )

    private val RUST = TokenConf(
        keywords = kw(
            "fn", "let", "mut", "const", "static", "struct", "enum", "trait", "impl", "for", "in",
            "if", "else", "match", "loop", "while", "break", "continue", "return", "use", "mod",
            "pub", "crate", "super", "self", "Self", "where", "as", "dyn", "ref", "move", "async",
            "await", "unsafe", "extern", "type", "box", "true", "false", "Some", "None", "Ok", "Err",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("//"),
        strings = listOf(Delim("\"\"\"", "\"\"\""), Delim("\"", "\"")),
    )

    private val SWIFT = TokenConf(
        keywords = kw(
            "func", "let", "var", "class", "struct", "enum", "protocol", "extension", "typealias",
            "init", "deinit", "subscript", "if", "else", "for", "in", "while", "repeat", "switch",
            "case", "default", "break", "continue", "return", "throw", "do", "try", "catch",
            "defer", "guard", "where", "as", "is", "nil", "true", "false", "static", "public",
            "private", "internal", "open", "final", "override", "required", "convenience", "lazy",
            "weak", "unowned", "inout", "mutating", "nonmutating", "self", "super", "import",
            "associatedtype", "some", "any", "async", "await", "throws", "rethrows", "willSet",
            "didSet", "get", "set", "indirect",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("//"),
        strings = listOf(Delim("\"\"\"", "\"\"\""), Delim("\"", "\"")),
        annotations = true,
    )

    private val DART = TokenConf(
        keywords = kw(
            "import", "export", "library", "part", "class", "extends", "implements", "with",
            "mixin", "abstract", "interface", "enum", "extension", "typedef", "function", "void",
            "var", "final", "const", "late", "static", "dynamic", "new", "return", "if", "else",
            "for", "while", "do", "switch", "case", "break", "continue", "try", "catch", "finally",
            "throw", "rethrow", "this", "super", "null", "true", "false", "async", "await", "yield",
            "get", "set", "operator", "is", "as", "in", "default",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("//"),
        strings = listOf(Delim("\"\"\"", "\"\"\""), Delim("'''", "'''"), Delim("\"", "\""), Delim("'", "'")),
        annotations = true,
    )

    private val PHP = TokenConf(
        keywords = kw(
            "function", "return", "if", "else", "elseif", "while", "for", "foreach", "as", "break",
            "continue", "class", "extends", "implements", "interface", "trait", "namespace", "use",
            "public", "private", "protected", "static", "const", "new", "echo", "print", "require",
            "include", "require_once", "include_once", "try", "catch", "finally", "throw", "null",
            "true", "false", "this", "instanceof", "and", "or", "xor", "array", "list", "empty",
            "isset", "unset", "global", "abstract", "final", "clone", "yield",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("//", "#"),
        strings = listOf(Delim("\"", "\""), Delim("'", "'")),
        annotations = true,
    )

    private val RUBY = TokenConf(
        keywords = kw(
            "def", "end", "class", "module", "if", "elsif", "else", "unless", "while", "until",
            "for", "do", "begin", "rescue", "ensure", "raise", "yield", "return", "self", "nil",
            "true", "false", "and", "or", "not", "require", "require_relative", "include",
            "extend", "attr_accessor", "attr_reader", "attr_writer", "lambda", "proc", "then",
            "case", "when", "in", "new",
        ),
        lineComments = listOf("#"),
        strings = listOf(Delim("\"", "\""), Delim("'", "'")),
    )

    private val LUA = TokenConf(
        keywords = kw(
            "function", "end", "if", "then", "else", "elseif", "for", "while", "do", "repeat",
            "until", "local", "return", "break", "nil", "true", "false", "and", "or", "not", "in",
            "goto", "self",
        ),
        lineComments = listOf("--"),
        strings = listOf(Delim("\"", "\""), Delim("'", "'")),
    )

    private val SQL = TokenConf(
        keywords = kw(
            "select", "from", "where", "insert", "into", "values", "update", "set", "delete",
            "create", "table", "drop", "alter", "add", "column", "primary", "key", "foreign",
            "references", "index", "view", "join", "inner", "left", "right", "outer", "full",
            "cross", "on", "group", "by", "order", "having", "limit", "offset", "union", "all",
            "distinct", "as", "and", "or", "not", "null", "is", "in", "like", "between", "exists",
            "case", "when", "then", "else", "end", "count", "sum", "avg", "min", "max", "desc",
            "asc", "default", "constraint", "unique", "check", "cascade", "begin", "commit",
            "rollback", "transaction", "grant", "revoke", "truncate", "with", "over", "partition",
        ),
        blockComments = listOf("/*" to "*/"),
        lineComments = listOf("--"),
        strings = listOf(Delim("'", "'")),
        caseInsensitive = true,
    )

    private val BASH = TokenConf(
        keywords = kw(
            "if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done", "case",
            "esac", "function", "in", "select", "time", "coproc", "break", "continue", "return",
            "exit", "local", "export", "readonly", "declare", "typeset", "unset", "shift", "eval",
            "exec", "trap", "source", "alias", "set", "echo", "cd", "printf", "read", "test",
        ),
        lineComments = listOf("#"),
        strings = listOf(Delim("'", "'", escapes = false), Delim("\"", "\"")),
    )

    private val YAML = TokenConf(
        keywords = kw("true", "false", "null", "yes", "no", "on", "off"),
        lineComments = listOf("#"),
        strings = listOf(Delim("\"", "\""), Delim("'", "'", escapes = false)),
    )

    private val DOCKER = TokenConf(
        keywords = kw(
            "FROM", "RUN", "CMD", "LABEL", "EXPOSE", "ENV", "ADD", "COPY", "ENTRYPOINT", "VOLUME",
            "USER", "WORKDIR", "ARG", "ONBUILD", "STOPSIGNAL", "HEALTHCHECK", "SHELL", "MAINTAINER",
            "true", "false",
        ),
        lineComments = listOf("#"),
        strings = listOf(Delim("\"", "\""), Delim("'", "'", escapes = false)),
    )

    private val JSON = TokenConf(
        keywords = kw("true", "false", "null"),
        strings = listOf(Delim("\"", "\"")),
        jsonKeys = true,
    )

    private val CSS = TokenConf(
        keywords = emptySet(),
        blockComments = listOf("/*" to "*/"),
        strings = listOf(Delim("\"", "\""), Delim("'", "'")),
        annotations = true,
        hashHex = true,
    )


    private fun confFor(lang: String?): TokenConf? {
        if (lang.isNullOrBlank()) return null
        return when (lang.trim().lowercase()) {
            "kotlin", "kt", "kts", "gradle", "gradle.kts" -> KOTLIN
            "java", "groovy" -> JAVA
            "js", "javascript", "jsx", "mjs", "cjs", "ts", "typescript", "tsx", "mts", "cts" -> JS
            "py", "python", "python3" -> PYTHON
            "c", "h", "cpp", "c++", "cc", "cxx", "hpp", "hxx", "objc", "obj-c", "m", "mm" -> CPP
            "cs", "csharp", "c#" -> CSHARP
            "go", "golang" -> GO
            "rs", "rust" -> RUST
            "swift" -> SWIFT
            "dart" -> DART
            "php" -> PHP
            "rb", "ruby" -> RUBY
            "lua" -> LUA
            "sql", "mysql", "sqlite", "postgresql", "postgres" -> SQL
            "sh", "bash", "shell", "zsh", "console", "shell-session" -> BASH
            "yaml", "yml", "toml", "ini", "cfg", "conf", "properties", "makefile", "mk", "nginx", "perl", "r", "julia" -> YAML
            "dockerfile", "docker" -> DOCKER
            "json", "json5", "jsonc" -> JSON
            "xml", "html", "htm", "xhtml", "svg", "wxml" -> MARKUP
            "css", "scss", "less" -> CSS
            else -> null
        }
    }


    private fun scan(code: String, conf: TokenConf): AnnotatedString {
        val out = AnnotatedString.Builder()
        var plainStart = 0
        var i = 0
        val n = code.length

        fun flush(to: Int) {
            if (to > plainStart) {
                out.append(code.substring(plainStart, to))
                plainStart = to
            }
        }
        fun emit(from: Int, to: Int, style: SpanStyle) {
            if (to <= from) return
            flush(from)
            out.pushStyle(style)
            out.append(code.substring(from, to))
            out.pop()
            plainStart = to
        }

        while (i < n) {
            val c = code[i]
            val prevOk = i == 0 || code[i - 1].isWhitespace() || code[i - 1] in BOUNDARY

            val bc = conf.blockComments.firstOrNull { code.startsWith(it.first, i) }
            if (bc != null) {
                val end = code.indexOf(bc.second, i + bc.first.length)
                    .let { if (it < 0) n else it + bc.second.length }
                emit(i, end, COMMENT)
                i = end
                continue
            }
            val lc = if (prevOk) conf.lineComments.firstOrNull { code.startsWith(it, i) } else null
            if (lc != null) {
                val end = code.indexOf('\n', i).let { if (it < 0) n else it }
                emit(i, end, COMMENT)
                i = end
                continue
            }
            val d = conf.strings.firstOrNull { code.startsWith(it.open, i) }
            if (d != null) {
                var j = i + d.open.length
                while (j < n) {
                    if (d.escapes && code[j] == '\\' && j + 1 < n) {
                        j += 2
                        continue
                    }
                    if (code.startsWith(d.close, j)) {
                        j += d.close.length
                        break
                    }
                    if (code[j] == '\n' && d.open.length == 1) break
                    j++
                }
                val style = if (conf.jsonKeys) {
                    var k = j
                    while (k < n && (code[k] == ' ' || code[k] == '\t')) k++
                    if (k < n && code[k] == ':') KEY else STRING
                } else {
                    STRING
                }
                emit(i, j, style)
                i = j
                continue
            }
            if (conf.hashHex && c == '#' && i + 1 < n && code[i + 1].isLetterOrDigit()) {
                var j = i + 1
                while (j < n && (code[j].isDigit() || code[j] in 'a'..'f' || code[j] in 'A'..'F')) j++
                if (j - i in 4..9) {
                    emit(i, j, NUMBER)
                    i = j
                    continue
                }
            }
            if (c.isDigit()) {
                var j = i
                while (j < n) {
                    val d2 = code[j]
                    if (d2 == '.' && j + 1 < n && code[j + 1] == '.') break
                    if (d2.isLetterOrDigit() || d2 == '.' || d2 == '_') j++ else break
                }
                emit(i, j, NUMBER)
                i = j
                continue
            }
            if (conf.annotations && c == '@' && i + 1 < n && (code[i + 1].isLetter() || code[i + 1] == '_')) {
                var j = i + 1
                while (j < n && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                emit(i, j, ANNOTATION)
                i = j
                continue
            }
            if (c.isLetter() || c == '_' || c == '$') {
                var j = i
                while (j < n && (code[j].isLetterOrDigit() || code[j] == '_' || code[j] == '$')) j++
                val word = if (conf.caseInsensitive) code.substring(i, j).lowercase() else code.substring(i, j)
                when {
                    word in conf.keywords -> emit(i, j, KEYWORD)
                    else -> {
                        var k = j
                        while (k < n && (code[k] == ' ' || code[k] == '\t')) k++
                        if (k < n && code[k] == '(' && j - i > 1) emit(i, j, FUNC)
                    }
                }
                i = j
                continue
            }
            i++
        }
        flush(n)
        return out.toAnnotatedString()
    }


    private fun highlightMarkup(code: String): AnnotatedString {
        val out = AnnotatedString.Builder()
        var plainStart = 0
        var i = 0
        val n = code.length

        fun flush(to: Int) {
            if (to > plainStart) {
                out.append(code.substring(plainStart, to))
                plainStart = to
            }
        }
        fun emit(from: Int, to: Int, style: SpanStyle) {
            if (to <= from) return
            flush(from)
            out.pushStyle(style)
            out.append(code.substring(from, to))
            out.pop()
            plainStart = to
        }

        while (i < n) {
            val c = code[i]
            if (code.startsWith("<!--", i)) {
                val end = code.indexOf("-->", i + 4).let { if (it < 0) n else it + 3 }
                emit(i, end, COMMENT)
                i = end
                continue
            }
            if (code.startsWith("<![CDATA[", i)) {
                val end = code.indexOf("]]>", i + 9).let { if (it < 0) n else it + 3 }
                emit(i, (i + 9).coerceAtMost(end), COMMENT)
                if (end > i + 9) {
                    val closeStart = (end - 3).coerceAtLeast(i + 9)
                    emit(closeStart, end, COMMENT)
                }
                i = end
                continue
            }
            if (c == '<' && i + 1 < n && (code[i + 1] == '!' || code[i + 1] == '?')) {
                val end = code.indexOf('>', i).let { if (it < 0) n else it + 1 }
                emit(i, end, COMMENT)
                i = end
                continue
            }
            if (c == '<' && i + 1 < n && (code[i + 1].isLetter() || code[i + 1] == '/')) {
                var j = i + 1
                if (code[j] == '/') j++
                val nameStart = j
                while (j < n && (code[j].isLetterOrDigit() || code[j] in "-._:")) j++
                emit(nameStart, j, TAG)
                while (j < n && code[j] != '>') {
                    when {
                        code[j].isWhitespace() -> j++
                        code[j] == '/' && j + 1 < n && code[j + 1] == '>' -> j = n.coerceAtMost(j + 1)
                        code[j] == '=' -> j++
                        code[j] == '"' || code[j] == '\'' -> {
                            val q = code[j]
                            val vs = j
                            j++
                            while (j < n && code[j] != q) j++
                            if (j < n) j++
                            emit(vs, j, STRING)
                        }
                        code[j].isLetterOrDigit() || code[j] in "-:_" -> {
                            val asStart = j
                            while (j < n && (code[j].isLetterOrDigit() || code[j] in "-:._")) j++
                            emit(asStart, j, KEY)
                        }
                        else -> j++
                    }
                }
                if (j < n) j++
                i = j
                continue
            }
            i++
        }
        flush(n)
        return out.toAnnotatedString()
    }
}
