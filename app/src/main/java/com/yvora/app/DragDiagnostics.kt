package com.yvora.app

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Bounded in-memory drag trace; no frames, screen text or coordinates are stored. */
internal object DragDiagnostics {
    private const val MAX_EVENTS = 250
    private val lock = Any()
    private val events = ArrayDeque<String>()
    private var session = 0L
    private var sessionStarted = 0L
    private var lastEvent = "No drag attempt recorded"

    fun record(name: String, detail: String = "") {
        synchronized(lock) {
            val now = android.os.SystemClock.elapsedRealtime()
            if (name == "DRAG_START_REQUESTED") {
                session++
                sessionStarted = now
            }
            val elapsed = if (sessionStarted == 0L) 0L else now - sessionStarted
            val line = "${now}ms +${elapsed}ms $name" + if (detail.isBlank()) "" else " | $detail"
            events.addLast(line)
            while (events.size > MAX_EVENTS) events.removeFirst()
            lastEvent = name
        }
    }

    fun snapshot(): String = synchronized(lock) {
        val header = "YVORA DRAG DIAGNOSTICS\nSession: $session\nLast event: $lastEvent\nEvents are process-local; no coordinates, frames or app content are stored.\n"
        header + if (events.isEmpty()) "No drag events yet." else events.joinToString("\n")
    }

    fun clear() = synchronized(lock) {
        events.clear()
        sessionStarted = 0L
        lastEvent = "Cleared"
    }
}

class DragDiagnosticsActivity : Activity() {
    private lateinit var logView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(0xFF090D18.toInt())
        }
        root.addView(TextView(this).apply {
            text = "DRAG DIAGNOSTICS"
            textSize = 20f
            setTextColor(0xFF62E5ED.toInt())
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Start Yvora tracking, attempt one drag, then return here and export the report."
            textSize = 14f
            setTextColor(0xFFB7C6D4.toInt())
            setPadding(0, pad / 2, 0, pad)
        })
        logView = TextView(this).apply {
            textSize = 12f
            typeface = Typeface.MONOSPACE
            setTextColor(0xFFE4EDF5.toInt())
            text = DragDiagnostics.snapshot()
        }
        root.addView(ScrollView(this).apply { addView(logView) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(Button(this).apply {
            text = "Refresh"
            setOnClickListener { refresh() }
        })
        root.addView(Button(this).apply {
            text = "Export report"
            setOnClickListener {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Yvora drag diagnostic report")
                    putExtra(Intent.EXTRA_TEXT, DragDiagnostics.snapshot())
                }
                startActivity(Intent.createChooser(share, "Share diagnostic report"))
            }
        })
        root.addView(Button(this).apply {
            text = "Clear report"
            setOnClickListener { DragDiagnostics.clear(); refresh() }
        })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        if (::logView.isInitialized) logView.text = DragDiagnostics.snapshot()
    }
}
