package com.mrdineshpathro.fileforge.feature.viewer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Lightweight regex-based syntax highlighting for the built-in text editor.
 * Covers comment / string / number / keyword rules for the common source and
 * data formats FileForge opens as text. Purely presentational: the buffer is
 * never modified, so offsets map 1:1 ([OffsetMapping.Identity]).
 */
object SyntaxHighlight {

    private val COMMENT = Color(0xFF7D8590)
    private val STRING = Color(0xFF9ECBFF)
    private val NUMBER = Color(0xFFF0883E)
    private val KEYWORD = Color(0xFFD2A8FF)
    private val HEADING = Color(0xFF7EE787)

    private val KEYWORDS = mapOf(
        "c_like" to setOf(
            "if", "else", "for", "while", "do", "switch", "case", "default", "break",
            "continue", "return", "class", "object", "interface", "fun", "val", "var",
            "const", "struct", "enum", "extends", "implements", "new", "this", "super",
            "static", "public", "private", "protected", "internal", "override", "open",
            "abstract", "final", "try", "catch", "finally", "throw", "throws", "import",
            "package", "in", "is", "as", "null", "true", "false", "void", "int", "long",
            "float", "double", "boolean", "char", "string", "function", "let", "var",
            "async", "await", "yield", "typedef", "namespace", "using", "match", "impl",
            "fn", "mut", "pub", "where", "type", "record", "del", "lambda", "global",
            "func", "end", "then", "elseif", "elif", "unless", "each", "my", "local"
        ),
        "python" to setOf(
            "def", "class", "import", "from", "as", "return", "if", "elif", "else",
            "for", "while", "break", "continue", "pass", "try", "except", "finally",
            "raise", "with", "lambda", "yield", "global", "nonlocal", "assert", "del",
            "in", "is", "not", "and", "or", "True", "False", "None", "async", "await"
        ),
        "shell" to setOf(
            "if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done",
            "case", "esac", "function", "return", "export", "local", "readonly", "source",
            "echo", "exit", "set", "unset", "shift", "trap", "cd", "eval", "exec"
        ),
        "sql" to setOf(
            "select", "from", "where", "insert", "into", "values", "update", "set",
            "delete", "create", "table", "drop", "alter", "add", "join", "left", "right",
            "inner", "outer", "on", "group", "by", "order", "having", "limit", "offset",
            "as", "and", "or", "not", "null", "primary", "key", "foreign", "references",
            "unique", "index", "default", "distinct", "union", "all", "exists", "case",
            "when", "then", "end"
        )
    )

    private enum class Lang { C_LIKE, PYTHON, SHELL, SQL, MARKUP, MARKDOWN, OTHER }

    private fun langFor(fileName: String): Lang {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "kt", "kts", "java", "js", "jsx", "ts", "tsx", "c", "h", "cpp", "hpp",
            "cc", "cs", "go", "rs", "swift", "m", "r", "groovy", "gradle", "rb" -> Lang.C_LIKE
            "py" -> Lang.PYTHON
            "sh", "bash", "zsh", "bat", "cmd", "ps1" -> Lang.SHELL
            "sql" -> Lang.SQL
            "html", "htm", "xml", "svg", "yaml", "yml", "json", "toml" -> Lang.MARKUP
            "md", "markdown" -> Lang.MARKDOWN
            else -> Lang.OTHER
        }
    }

    private fun keywordRule(lang: Lang): Regex? {
        val words = when (lang) {
            Lang.C_LIKE -> KEYWORDS.getValue("c_like")
            Lang.PYTHON -> KEYWORDS.getValue("python")
            Lang.SHELL -> KEYWORDS.getValue("shell")
            Lang.SQL -> KEYWORDS.getValue("sql")
            else -> return null
        }
        val alt = words.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        return Regex("""\b(?:$alt)\b""", RegexOption.IGNORE_CASE)
    }

    private fun rulesFor(fileName: String): List<Pair<Regex, SpanStyle>> {
        val lang = langFor(fileName)
        val rules = mutableListOf<Pair<Regex, SpanStyle>>()
        val keywordStyle = SpanStyle(color = KEYWORD)
        keywordRule(lang)?.let { rules += it to keywordStyle }
        when (lang) {
            Lang.C_LIKE, Lang.PYTHON, Lang.SHELL, Lang.SQL, Lang.OTHER -> {
                val lineComment = when (lang) {
                    Lang.PYTHON, Lang.SHELL -> Regex("""(?m)^\s*(?:#|//).*""")
                    Lang.SQL -> Regex("""(?m)--.*""")
                    Lang.OTHER -> Regex("""(?m)(?:#|//).*""")
                    else -> Regex("""(?m)//.*""")
                }
                rules += Regex("""("(?:[^"\\\n]|\\.)*"|'(?:[^'\\\n]|\\.)*')""") to SpanStyle(color = STRING)
                rules += Regex("""\b\d+(?:\.\d+)?(?:[eE][+-]?\d+)?\b""") to SpanStyle(color = NUMBER)
                rules += lineComment to SpanStyle(color = COMMENT)
                if (lang == Lang.C_LIKE) {
                    rules += Regex("""/\*[\s\S]*?\*/""") to SpanStyle(color = COMMENT)
                }
            }
            Lang.MARKUP -> {
                rules += Regex("""("(?:[^"]*)"|'(?:[^']*)')""") to SpanStyle(color = STRING)
                rules += Regex("""<[/!?]?[A-Za-z][A-Za-z0-9:_-]*|</[A-Za-z][A-Za-z0-9:_-]*>""") to SpanStyle(color = KEYWORD)
            }
            Lang.MARKDOWN -> {
                rules += Regex("""(?m)^#{1,6} .*$""") to SpanStyle(color = HEADING)
                rules += Regex("""(`[^`\n]+`|\*\*[^*\n]+\*\*)""") to SpanStyle(color = STRING)
            }
        }
        return rules
    }

    /**
     * Visual transformation for the editor field. Must be created inside a
     * composable (or remembered) per file name — rules depend on the extension.
     */
    fun transformation(fileName: String): VisualTransformation {
        val rules = rulesFor(fileName)
        return object : VisualTransformation {
            override fun filter(text: AnnotatedString): TransformedText {
                if (rules.isEmpty() || text.text.isEmpty()) {
                    return TransformedText(text, OffsetMapping.Identity)
                }
                val builder = AnnotatedString.Builder(text.text)
                for ((regex, style) in rules) {
                    regex.findAll(text.text).forEach { match ->
                        builder.addStyle(style, match.range.first, match.range.last + 1)
                    }
                }
                return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
            }
        }
    }
}
