package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.JdRequirementEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

object JdDocumentParser {

    data class ParsedDocument(
        val title: String,
        val companyOrTeam: String,
        val sourceFileName: String,
        val rawText: String,
        val requirements: List<JdRequirementEntity>
    )

    suspend fun readUri(context: Context, uri: Uri): Result<ParsedDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveFileName(context, uri) ?: "Uploaded_JD.txt"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read selected document.")

            val text = if (fileName.lowercase().endsWith(".pdf")) {
                extractTextFromPdfBytes(bytes).ifBlank {
                    throw IllegalStateException(
                        "This PDF appears to be scanned or compressed without readable text. Export it as .txt/.md or paste the JD text directly."
                    )
                }
            } else {
                String(bytes, Charsets.UTF_8)
            }
            parseRawText(text, sourceFileName = fileName)
        }
    }

    fun parseRawText(
        rawText: String,
        explicitTitle: String? = null,
        explicitTeam: String? = null,
        sourceFileName: String = "Pasted JD"
    ): ParsedDocument {
        val cleaned = rawText.replace("\r\n", "\n").trim()
        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }

        val inferredTitle = explicitTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: lines.firstOrNull { !it.startsWith("-") && !it.startsWith("*") && it.length in 4..90 }
                ?.removePrefix("#")
                ?.trim()
            ?: "Untitled Job Description"

        val inferredTeam = explicitTeam?.trim()?.takeIf { it.isNotEmpty() }
            ?: lines.firstOrNull {
                it.startsWith("Team:", ignoreCase = true) ||
                    it.startsWith("Company:", ignoreCase = true) ||
                    it.startsWith("Department:", ignoreCase = true)
            }?.substringAfter(":")?.trim().orEmpty()

        var currentSection = "Overview"
        var currentPriority = "Context"
        val requirements = mutableListOf<JdRequirementEntity>()
        var order = 0

        for (line in lines) {
            val headingClean = line.trimStart('#', '*', ' ').trimEnd(':').lowercase()
            val detectedHeading = when {
                headingClean.contains("must have") || headingClean.contains("required") ||
                    headingClean.contains("minimum qualification") || headingClean.contains("requirements") ->
                    "Must-Have Skills" to "Must-Have"
                headingClean.contains("nice to have") || headingClean.contains("preferred") ||
                    headingClean.contains("bonus") || headingClean.contains("plus") ->
                    "Nice-to-Have Skills" to "Nice-to-Have"
                headingClean.contains("responsibilit") || headingClean.contains("what you'll do") ||
                    headingClean.contains("role overview") || headingClean.contains("day to day") ->
                    "Responsibilities" to "Core"
                headingClean.contains("compensation") || headingClean.contains("salary") ||
                    headingClean.contains("location") || headingClean.contains("logistics") ||
                    headingClean.contains("benefits") ->
                    "Compensation & Logistics" to "Logistics"
                headingClean.contains("interview") || headingClean.contains("process") ||
                    headingClean.contains("hiring steps") ->
                    "Interview Process" to "Process"
                else -> null
            }

            if (detectedHeading != null && line.length < 70) {
                currentSection = detectedHeading.first
                currentPriority = detectedHeading.second
                continue
            }

            val stripped = line.removePrefix("•").removePrefix("-").removePrefix("*").trim()
            if (stripped.length >= 6 && stripped != inferredTitle) {
                requirements.add(
                    JdRequirementEntity(
                        jdId = 0L,
                        section = currentSection,
                        text = stripped,
                        priority = currentPriority,
                        orderIndex = order++
                    )
                )
            }
        }

        return ParsedDocument(
            title = inferredTitle,
            companyOrTeam = inferredTeam,
            sourceFileName = sourceFileName,
            rawText = cleaned,
            requirements = requirements
        )
    }

    private fun resolveFileName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    /**
     * Lightweight pure-Kotlin PDF text extractor supporting uncompressed and FlateDecode text streams.
     */
    private fun extractTextFromPdfBytes(bytes: ByteArray): String {
        val sb = StringBuilder()
        val latin = String(bytes, Charsets.ISO_8859_1)

        // Extract literal text operators from uncompressed sections
        appendPdfTextOperators(latin, sb)

        // Also inflate FlateDecode streams
        var searchFrom = 0
        while (true) {
            val streamIdx = latin.indexOf("stream", searchFrom)
            if (streamIdx < 0) break
            var dataStart = streamIdx + 6
            if (dataStart < bytes.size && bytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < bytes.size && bytes[dataStart] == '\n'.code.toByte()) dataStart++
            val endIdx = latin.indexOf("endstream", dataStart)
            if (endIdx < 0) break
            searchFrom = endIdx + 9

            if (endIdx > dataStart && endIdx - dataStart < 2_000_000) {
                val slice = bytes.copyOfRange(dataStart, endIdx)
                runCatching {
                    val inflater = Inflater()
                    inflater.setInput(slice)
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (!inflater.finished()) {
                        val n = inflater.inflate(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                    inflater.end()
                    val decoded = out.toString(Charsets.ISO_8859_1.name())
                    if (decoded.contains("BT") && decoded.contains("ET")) {
                        appendPdfTextOperators(decoded, sb)
                    }
                }
            }
        }

        return sb.toString()
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun appendPdfTextOperators(content: String, out: StringBuilder) {
        val regex = Regex("\\(([^()\\\\]{2,}|\\\\.)*\\)\\s*Tj|\\[(.*?)\\]\\s*TJ", RegexOption.DOT_MATCHES_ALL)
        for (match in regex.findAll(content)) {
            val raw = match.value
            val innerStrings = Regex("\\(([^()\\\\]*(\\\\.[^()\\\\]*)*)\\)").findAll(raw)
            var lineHasText = false
            for (str in innerStrings) {
                val decoded = str.groupValues[1]
                    .replace("\\n", "\n")
                    .replace("\\r", "")
                    .replace("\\t", " ")
                    .replace("\\(", "(")
                    .replace("\\)", ")")
                    .replace("\\\\", "\\")
                if (decoded.any { it.isLetterOrDigit() }) {
                    out.append(decoded)
                    lineHasText = true
                }
            }
            if (lineHasText) out.append('\n')
        }
    }
}
