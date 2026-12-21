package com.example.markdownsorter

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

class MainActivity : ComponentActivity() {
    private val markdownUris = mutableListOf<Uri>()
    private var spamUri: Uri? = null
    private var processedMarkdown: String? = null
    private var importedSpamText: String? = null
    private lateinit var status: TextView

    private val pickMarkdown = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        markdownUris.clear()
        markdownUris.addAll(uris)
        updateStatus()
    }

    private val pickSpam = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        spamUri = uri
        if (uri != null) {
            importedSpamText = readText(uri)
            status.text = "Spam regex list loaded. ${importedSpamText?.lineSequence()?.count { it.isNotBlank() } ?: 0} pattern line(s)."
        } else updateStatus()
    }

    private val saveMarkdown = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) writeText(uri, processedMarkdown.orEmpty())
    }

    private val saveSpam = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) writeText(uri, importedSpamText.orEmpty())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 28, 28, 24)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 12)
        }
        val heading = TextView(this).apply {
            text = "Markdown Sorter & Cleaner"
            textSize = 23f
            setTextColor(0xFF17212B.toInt())
        }
        status = TextView(this).apply {
            textSize = 14f
            setPadding(0, 18, 0, 18)
            text = "Choose one or more .md files, then import your spam regex .txt list."
        }
        content.addView(heading)
        content.addView(status)
        content.addView(actionButton("1. Import Markdown files (.md)") {
            pickMarkdown.launch(arrayOf("text/*", "application/octet-stream"))
        })
        content.addView(actionButton("2. Import spam regex list (.txt)") {
            pickSpam.launch(arrayOf("text/plain", "text/*"))
        })
        content.addView(actionButton("3. Clean, deduplicate and sort") { processFiles() })
        content.addView(actionButton("Save processed Markdown (.md)") {
            if (processedMarkdown == null) status.text = "Process the Markdown files first."
            else saveMarkdown.launch("file.md")
        })
        content.addView(actionButton("Export imported regex list (.txt)") {
            if (importedSpamText == null) status.text = "Import the spam regex list first."
            else saveSpam.launch("spam_patterns_importable.txt")
        })
        val note = TextView(this).apply {
            text = """
                Processing follows the supplied C sorter:
                • Markdown chapters start at lines beginning with ## .
                • Duplicate numbered chapters are merged; the longest body is kept.
                • Unnumbered duplicates use normalized title + first body line.
                • Numbered chapters sort numerically, then other titles alphabetically.
                • Repeated chapter titles at the start of a body are removed.

                Every non-empty line in the imported TXT is compiled as a Java regular expression.
                Matching spam text is removed from chapter titles and bodies. Invalid regex lines are
                skipped and reported. The original input files are never overwritten.
            """.trimIndent()
            textSize = 13f
            setPadding(0, 20, 0, 0)
        }
        content.addView(note)
        scroll.addView(content)
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(outer)
    }

    private fun actionButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 7 }
        }

    private fun readText(uri: Uri): String =
        contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: ""

    private fun writeText(uri: Uri, value: String) {
        contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(value) }
        status.text = "Saved: ${uri.lastPathSegment ?: "output"}"
    }

    private data class Chapter(
        var title: String,
        var body: String,
        val originalIndex: Int,
        val number: Double?,
        val key: String
    )

    private fun processFiles() {
        if (markdownUris.isEmpty()) {
            status.text = "Import at least one Markdown file."
            return
        }
        if (importedSpamText == null) {
            status.text = "Import the spam regex .txt list first."
            return
        }
        try {
            val invalid = mutableListOf<Int>()
            val patterns = importedSpamText.orEmpty().lineSequence()
                .mapIndexedNotNull { index, line ->
                    val expression = line.trim()
                    if (expression.isEmpty() || expression.startsWith("#")) null
                    else try { Pattern.compile(expression, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE) }
                    catch (_: PatternSyntaxException) { invalid.add(index + 1); null }
                }.toList()

            val chapters = mutableListOf<Chapter>()
            markdownUris.forEach { uri ->
                parseMarkdown(readText(uri), chapters, patterns)
            }

            // Keep first-seen order for deduplication; longest body wins.
            val unique = LinkedHashMap<String, Chapter>()
            chapters.forEach { chapter ->
                val old = unique[chapter.key]
                if (old == null) unique[chapter.key] = chapter
                else if (chapter.body.length > old.body.length) {
                    old.title = chapter.title
                    old.body = chapter.body
                }
            }
            val sorted = unique.values.sortedWith { a, b ->
                when {
                    a.number != null && b.number == null -> -1
                    a.number == null && b.number != null -> 1
                    a.number != null && b.number != null && a.number != b.number ->
                        a.number.compareTo(b.number)
                    else -> {
                        val titleOrder = a.title.compareTo(b.title, ignoreCase = false)
                        if (titleOrder != 0) titleOrder else a.originalIndex.compareTo(b.originalIndex)
                    }
                }
            }
            processedMarkdown = buildString {
                sorted.forEach { append("## ").append(it.title).append("\n\n")
                    .append(it.body.trim()).append("\n\n") }
            }
            status.text = "Done: ${chapters.size} chapter(s) read, ${sorted.size} unique chapter(s) output. " +
                "Applied ${patterns.size} regex pattern(s)." +
                if (invalid.isEmpty()) "" else "\nSkipped invalid regex line(s): ${invalid.joinToString()}"
        } catch (e: Exception) {
            status.text = "Processing failed: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun parseMarkdown(source: String, output: MutableList<Chapter>, patterns: List<Pattern>) {
        val text = source.replace("\r\n", "\n").replace('\r', '\n')
        val lines = text.split('\n')
        val starts = lines.indices.filter { lines[it].startsWith("## ") }
        for (i in starts.indices) {
            val start = starts[i]
            val end = if (i + 1 < starts.size) starts[i + 1] else lines.size
            val rawTitle = lines[start].removePrefix("## ").trim()
            val rawBody = if (start + 1 < end) lines.subList(start + 1, end).joinToString("\n") else ""
            val title = cleanText(rawTitle, patterns).trim()
            var body = cleanText(rawBody, patterns)
            body = skipRepeatedTitle(title, body)
            val number = extractChapterNumber(title)
            val normalizedTitle = normalize(title)
            val firstLine = normalize(body.trimStart().lineSequence().firstOrNull().orEmpty())
            val key = if (number != null) "num:${"%.4f".format(Locale.US, number)}"
                      else "title:$normalizedTitle|$firstLine"
            output.add(Chapter(title, body.trim(), output.size, number, key))
        }
    }

    private fun cleanText(value: String, patterns: List<Pattern>): String {
        var result = value
        patterns.forEach { result = it.matcher(result).replaceAll("") }
        return result
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()

    private fun extractChapterNumber(title: String): Double? {
        val match = Regex("""(?i)(?<![\p{L}])ch(?:apter)?\.?\s*(\d+(?:\.\d+)?)""").find(title)
        return match?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    private fun skipRepeatedTitle(title: String, body: String): String {
        val wanted = normalize(title)
        if (wanted.isEmpty()) return body
        val lines = body.split('\n').toMutableList()
        var removed = false
        while (lines.isNotEmpty()) {
            val acc = StringBuilder()
            var matchedAt = -1
            val limit = minOf(8, lines.size)
            for (i in 0 until limit) {
                if (acc.isNotEmpty()) acc.append(' ')
                acc.append(lines[i])
                val candidate = normalize(acc.toString())
                if (candidate == wanted) { matchedAt = i; break }
                if (candidate.length >= wanted.length || !wanted.startsWith(candidate)) break
            }
            if (matchedAt < 0) break
            repeat(matchedAt + 1) { lines.removeAt(0) }
            removed = true
        }
        return if (removed) lines.joinToString("\n") else body
    }

    private fun updateStatus() {
        status.text = "${markdownUris.size} Markdown file(s) selected. " +
            if (spamUri == null) "Import the spam regex TXT list next." else "Spam regex list loaded."
    }
}
