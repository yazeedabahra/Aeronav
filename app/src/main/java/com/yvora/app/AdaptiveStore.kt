package com.yvora.app

import android.content.Context
import android.util.AtomicFile
import java.io.File

// Main-thread only; V1 binary data remains separate and untouched.
internal class AdaptiveStore(context: Context, version: Int = 3) {
    init { require(version in 2..3) }
    private val data = AtomicFile(File(context.noBackupFilesDir,"neural-samples-v$version.csv"))
    private val model = AtomicFile(File(context.noBackupFilesDir,"neural-adaptive-v$version.txt"))
    private val header = "speed,right_alignment,displacement,openness,label,split"
    private fun read(file: AtomicFile): String? = try {
        file.openRead().bufferedReader().use { it.readText() }
    } catch(e: java.io.FileNotFoundException) { null }
    private fun write(file: AtomicFile, value: String) {
        val out=file.startWrite()
        try { out.write(value.toByteArray(Charsets.UTF_8)); file.finishWrite(out) }
        catch(e: Exception) { file.failWrite(out); throw e }
    }
    fun examples(): List<AdaptiveExample> {
        val raw=read(data) ?: return emptyList()
        val lines=raw.lines().filter { it.isNotBlank() }
        require(lines.firstOrNull()==header && lines.size<=501)
        return lines.drop(1).map { AdaptiveExample.parse(it) }
    }
    fun append(s: NeuralSample, validation: Boolean): Boolean {
        val row=AdaptiveExample(listOf(s.speed,s.rightAlignment,s.displacement,s.openness),s.label,validation)
        val old=examples()
        if(old.size>=500 || old.any { it.x==row.x }) return false
        write(data,(listOf(header)+(old+row).map { it.row() }).joinToString("\n",postfix="\n"))
        return true
    }
    fun export()=(listOf(header)+examples().map { it.row() }).joinToString("\n",postfix="\n")
    fun current()=read(model)?.let { AdaptiveModel.decode(it) }
    fun promote(result: AdaptiveResult) {
        require(result.accepted)
        val encoded=result.candidate.encode()
        AdaptiveModel.decode(encoded)
        write(model,encoded)
    }
    fun clear() { model.delete(); data.delete() }
}
