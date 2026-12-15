package com.yvora.app

import android.content.Context
import android.util.AtomicFile
import java.io.File

// Explicit user-approved, bounded local storage; no camera images or landmark sequences.
internal class NeuralDataset(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "neural-samples-v1.csv"))
    private val header = "speed,right_alignment,displacement,openness,label"
    fun rows(): List<String> {
        val lines = try { file.openRead().bufferedReader().use { it.readLines() } }
            catch (e: java.io.FileNotFoundException) { return emptyList() }
        check(lines.firstOrNull() == header) { "Unexpected dataset schema" }
        return lines.drop(1).filter { it.isNotBlank() }
    }
    fun append(sample: NeuralSample): Boolean {
        val existing = rows()
        if (existing.size >= 500) return false
        val output = file.startWrite()
        try {
            output.write((listOf(header) + existing + sample.csv()).joinToString("\n", postfix="\n").toByteArray(Charsets.UTF_8))
            file.finishWrite(output)
        } catch (e: Exception) { file.failWrite(output); throw e }
        return true
    }
    fun export() = (listOf(header) + rows()).joinToString("\n", postfix="\n")
    fun clear() { file.delete() }
}
