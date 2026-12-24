package com.example.markdownsorter

import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.util.Locale
import java.util.concurrent.Executors
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

class MainActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val markdownUris = mutableListOf<Uri>()
    private var spamUri: Uri? = null
    private var processedMarkdown: String? = null
    private var importedSpamText: String? = null

    private lateinit var status: TextView
    private lateinit var filesSummary: TextView
    private lateinit var rulesSummary: TextView
    private lateinit var rulesList: TextView
    private lateinit var progress: ProgressBar
    private lateinit var processButton: Button
    private lateinit var saveButton: Button

    private val pickMarkdown = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        markdownUris.clear()
        markdownUris.addAll(uris)
        processedMarkdown = null
        updateImportViews()
        updateStatus()
    }

    private val pickSpam = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) {
            updateStatus()
        } else {
            spamUri = uri
            setLoading(true, "Reading imported spam rules…")
            worker.execute {
                val text = runCatching { readText(uri) }.getOrElse { "" }
                runOnUiThread {
                    importedSpamText = text
                    updateImportViews()
                    setLoading(false, "Spam rule list imported.")
                    updateStatus()
                }
            }
        }
    }

    private val saveMarkdown = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            // The document picker lets the user choose both storage location and filename.
            writeText(uri, processedMarkdown.orEmpty())
        } else {
            status.text = "Processing finished. Save cancelled; the cleaned result is still available."
        }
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
            setPadding(22, 18, 22, 18)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 12)
        }

        content.addView(textView("Markdown Sorter & Cleaner", 23f, true))
        status = textView("Import Markdown files and a spam rule TXT list.", 14f)
        status.setPadding(0, 10, 0, 12)
        content.addView(status)

        progress = ProgressBar(this).apply { isIndeterminate = true; visibility = android.view.View.GONE }
        content.addView(progress, LinearLayout.LayoutParams(36, 36).apply {
            gravity = android.view.Gravity.CENTER_HORIZONTAL
            bottomMargin = 8
        })

        content.addView(sectionTitle("TARGET FILES"))
        content.addView(actionButton("Import Markdown files (.md)") {
            pickMarkdown.launch(arrayOf("text/*", "application/octet-stream"))
        })
        filesSummary = textView("No Markdown files imported.", 13f)
        filesSummary.setPadding(8, 4, 8, 12)
        content.addView(filesSummary)

        content.addView(sectionTitle("SPAM RULE LIST"))
        content.addView(actionButton("Import spam regex list (.txt)") {
            pickSpam.launch(arrayOf("text/plain", "text/*"))
        })
        rulesSummary = textView("No spam rule list imported.", 13f)
        rulesSummary.setPadding(8, 4, 8, 4)
        content.addView(rulesSummary)
        rulesList = textView("Imported regex entries will appear here.", 12f)
        rulesList.setPadding(12, 8, 8, 12)
        content.addView(rulesList)

        content.addView(sectionTitle("CLEANING"))
        processButton = actionButton("Clean, deduplicate and sort") { processFiles() }
        content.addView(processButton)
        saveButton = actionButton("Save again / choose another name (.md)") {
            val result = processedMarkdown
            if (result == null) status.text = "Process the Markdown files first."
            else saveMarkdown.launch("cleaned_markdown.md")
        }
        content.addView(saveButton)
        content.addView(actionButton("Export imported regex list (.txt)") {
            if (importedSpamText == null) status.text = "Import the spam regex list first."
            else saveSpam.launch("spam_patterns_importable.txt")
        })

        val note = textView(
            "Domain cleanup removes an advertisement line when it contains a domain suffix " +
                "such as .com, .net or .co. If the same line has a sentence before the domain, " +
                "text through the last . ! or ? is kept and the trailing ad is removed. " +
                "Imported regex rules are then applied separately, including obfuscated-text rules.\n\n" +
                "Chapter parsing: headings beginning with ## are chapters; duplicate chapters " +
                "are merged (longest body kept), numbered chapters sort numerically, and " +
                "original input files are never overwritten.", 12f
        )
        note.setPadding(0, 16, 0, 0)
        content.addView(note)

        scroll.addView(content)
        outer.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(outer)
        updateImportViews()
    }

    private fun textView(value: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(0xFF17212B.toInt())
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun sectionTitle(value: String) = TextView(this).apply {
        text = value
        textSize = 12f
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setTextColor(0xFF526273.toInt())
        setPadding(0, 14, 0, 6)
    }

    private fun actionButton(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 5 }
    }

    private fun updateImportViews() {
        filesSummary.text = if (markdownUris.isEmpty()) {
            "No Markdown files imported."
        } else {
            markdownUris.mapIndexed { index, uri ->
                "${index + 1}. ${displayName(uri)}"
            }.joinToString("\n", "${markdownUris.size} target file(s):\n")
        }

        val raw = importedSpamText
        if (raw == null) {
            rulesSummary.text = "No spam rule list imported."
            rulesList.text = "Imported regex entries will appear here."
        } else {
            val entries = raw.lineSequence().mapIndexedNotNull { index, line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) null
                else "${index + 1}. $trimmed"
            }.toList()
            rulesSummary.text = "${displayName(spamUri)} · ${entries.size} active rule(s)"
            rulesList.text = if (entries.isEmpty()) "The imported list has no active rules." else entries.joinToString("\n")
        }
    }

    private fun displayName(uri: Uri?): String {
        if (uri == null) return "Not imported"
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                cursor.getString(0) ?: (uri.lastPathSegment ?: "Imported file")
            } else uri.lastPathSegment ?: "Imported file"
        } catch (_: Exception) {
            uri.lastPathSegment ?: "Imported file"
        } finally {
            cursor?.close()
        }
    }

    private fun setLoading(loading: Boolean, message: String) {
        progress.visibility = if (loading) android.view.View.VISIBLE else android.view.View.GONE
        processButton.isEnabled = !loading
        saveButton.isEnabled = !loading
        status.text = message
    }

    private fun readText(uri: Uri): String =
        contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""

    private fun writeText(uri: Uri, value: String) {
        status.text = "Saving file…"
        worker.execute {
            val result = runCatching {
                val output = contentResolver.openOutputStream(uri, "wt")
                    ?: error("Could not open the selected destination")
                output.bufferedWriter(Charsets.UTF_8).use { it.write(value) }
            }
            runOnUiThread {
                result.onSuccess {
                    status.text = "Saved: ${displayName(uri)}"
                }.onFailure {
                    status.text = "Save failed: ${it.message ?: it.javaClass.simpleName}. Use Save again to retry."
                }
            }
        }
    }

    // CreateDocument displays this as an editable filename; the user can rename it
    // and choose any writable storage location in Android's system picker.
    private fun suggestedOutputName(): String {
        if (markdownUris.size != 1) return "cleaned_markdown.md"
        val sourceName = displayName(markdownUris.first())
        val baseName = sourceName.substringBeforeLast('.', sourceName)
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('.', '_', '-', ' ')
            .ifBlank { "markdown" }
        return "${baseName}_cleaned.md"
    }

    private data class Chapter(
        var title: String,
        var body: String,
        val originalIndex: Int,
        val number: Double?,
        val key: String
    )

    private data class CleanResult(val markdown: String, val read: Int, val unique: Int, val applied: Int, val invalid: List<Int>, val domainLines: Int)

    private fun processFiles() {
        if (markdownUris.isEmpty()) {
            status.text = "Import at least one Markdown file."
            return
        }
        val rulesText = importedSpamText
        if (rulesText == null) {
            status.text = "Import the spam regex .txt list first."
            return
        }

        val targets = markdownUris.toList()
        setLoading(true, "Preparing rules…")
        worker.execute {
            try {
                val result = buildCleanResult(targets, rulesText)
                runOnUiThread {
                    processedMarkdown = result.markdown
                    setLoading(false, "Processing complete: ${result.read} chapter(s) read, ${result.unique} unique chapter(s) prepared.\n" +
                        "Removed ${result.domainLines} domain-ad line(s); applied ${result.applied} imported regex rule(s)." +
                        if (result.invalid.isEmpty()) "" else "\nSkipped invalid regex line(s): ${result.invalid.joinToString()}")
                    // Immediately open Android's Save As picker when processing finishes.
                    // A suggested name is prefilled, but the user can change it.
                    saveMarkdown.launch(suggestedOutputName())
                }
            } catch (e: Exception) {
                runOnUiThread { setLoading(false, "Processing failed: ${e.message ?: e.javaClass.simpleName}") }
            }
        }
    }

    private fun buildCleanResult(targets: List<Uri>, rulesText: String): CleanResult {
        val invalid = mutableListOf<Int>()
        val patterns = rulesText.lineSequence().mapIndexedNotNull { index, line ->
            val expression = line.trim()
            if (expression.isEmpty() || expression.startsWith("#")) null
            else try {
                Pattern.compile(expression, Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE)
            } catch (_: PatternSyntaxException) {
                invalid.add(index + 1)
                null
            }
        }.toList()

        val chapters = mutableListOf<Chapter>()
        var removedDomainLines = 0
        targets.forEach { uri ->
            val cleaned = cleanDomainAds(readText(uri))
            removedDomainLines += cleaned.second
            parseMarkdown(cleaned.first, chapters, patterns)
        }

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
                a.number != null && b.number != null && a.number != b.number -> a.number.compareTo(b.number)
                else -> {
                    val titleOrder = a.title.compareTo(b.title, ignoreCase = false)
                    if (titleOrder != 0) titleOrder else a.originalIndex.compareTo(b.originalIndex)
                }
            }
        }
        val output = buildString {
            sorted.forEach {
                append("## ").append(it.title).append("\n\n")
                append(it.body.trim()).append("\n\n")
            }
        }
        return CleanResult(output, chapters.size, sorted.size, patterns.size, invalid, removedDomainLines)
    }

    // Domain cleanup is intentionally separate from imported text/obfuscation regex rules.
    // Keep a complete sentence before an appended domain ad; otherwise drop that ad line.
    private fun cleanDomainAds(source: String): Pair<String, Int> {
        val domainPattern = Pattern.compile(
            "(?i)(?:https?://|www\\.)?(?:[\\p{L}\\p{N}-]+\\.)*\\p{L}[\\p{L}\\p{N}-]*\\.(?:com|net|co|org|info|biz|xyz|top|site|online|store|live|click|link|me|io|gg|tv|app|ru|cn|in|id)\\b|\\.(?:com|net|co|org|info|biz|xyz|top|site|online|store|live|click|link|me|io|gg|tv|app|ru|cn|in|id)\\b"
        )
        val output = StringBuilder()
        var removed = 0
        source.replace("\r\n", "\n").replace('\r', '\n').lineSequence().forEach { line ->
            val matcher = domainPattern.matcher(line)
            if (!matcher.find()) {
                output.append(line).append('\n')
            } else {
                removed++
                val prefix = line.substring(0, matcher.start())
                val punctuation = maxOf(prefix.lastIndexOf('.'), prefix.lastIndexOf('!'), prefix.lastIndexOf('?'))
                val keep = if (punctuation >= 0) prefix.substring(0, punctuation + 1).trimEnd() else ""
                if (keep.isNotEmpty()) output.append(keep).append('\n')
            }
        }
        return output.toString() to removed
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
        val match = Regex("(?i)(?<![\\p{L}])ch(?:apter)?\\.?\\s*(\\d+(?:\\.\\d+)?)").find(title)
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
        status.text = "${markdownUris.size} Markdown target file(s). " +
            if (spamUri == null) "Import the spam regex TXT list." else "Spam regex list loaded."
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}
