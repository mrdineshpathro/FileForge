package com.mrdineshpathro.fileforge.core.filesystem

/**
 * Declarative batch-rename operation. Pure data — safe to preview in the UI
 * before any file is touched.
 */
data class RenameSpec(
    val mode: Mode,
    /** Prefix text, suffix text, find text (REPLACE) or separator (NUMBER). */
    val text: String = "",
    /** Replacement text for REPLACE mode. */
    val replacement: String = "",
    /** Interpret [text] as a regular expression (REPLACE mode only). */
    val useRegex: Boolean = false,
    /** First number used in NUMBER mode (1-based). */
    val startNumber: Int = 1,
    /** Zero-pad width for NUMBER mode. */
    val padWidth: Int = 2
) {
    enum class Mode { PREFIX, SUFFIX, REPLACE, NUMBER }
}

/**
 * Applies [RenameSpec] to file names without touching the filesystem.
 * Extension handling: the "extension" is everything after the last dot;
 * names starting with a dot (e.g. `.gitignore`) are treated as having no
 * base/extension split for suffixing purposes only when there is no other dot.
 */
object BatchRenamer {

    /** New name for [original] at zero-based [index] within the batch. */
    fun rename(original: String, spec: RenameSpec, index: Int): String {
        val firstDot = original.indexOf('.')
        val hasExt = firstDot > 0
        val base = if (hasExt) original.substring(0, firstDot) else original
        val ext = if (hasExt) original.substring(firstDot) else ""
        return when (spec.mode) {
            RenameSpec.Mode.PREFIX -> spec.text + original
            RenameSpec.Mode.SUFFIX -> base + spec.text + ext
            RenameSpec.Mode.REPLACE ->
                if (spec.useRegex) original.replace(Regex(spec.text), spec.replacement)
                else original.replace(spec.text, spec.replacement)
            RenameSpec.Mode.NUMBER -> {
                val width = spec.padWidth.coerceIn(1, 10)
                val n = (spec.startNumber + index).toString().padStart(width, '0')
                base + spec.text + n + ext
            }
        }
    }

    /** Planned names for [names] in order; index-based numbering stays stable. */
    fun plan(names: List<String>, spec: RenameSpec): List<String> =
        names.mapIndexed { i, name -> rename(name, spec, i) }

    /**
     * Problems with applying [spec] to [originals]; empty list = safe to run.
     * [planned] must be the output of [plan] for the same inputs.
     */
    fun validate(originals: List<String>, planned: List<String>): List<String> {
        if (originals.isEmpty()) return listOf("Nothing selected")
        val errors = mutableListOf<String>()
        if (planned.any { it.isBlank() }) errors += "A new name would be empty"
        if (planned.any { it.contains('/') || it.contains('\\') }) {
            errors += "Names cannot contain path separators"
        }
        planned.firstOrNull { it == "." || it == ".." }?.let {
            errors += "\"$it\" is not a valid file name"
        }
        val duplicates = planned.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        if (duplicates.isNotEmpty()) errors += "Duplicate result: \"${duplicates.first()}\""
        if (originals.size == planned.size && originals.zip(planned).all { (o, n) -> o == n }) {
            errors += "Nothing would change"
        }
        return errors
    }
}
