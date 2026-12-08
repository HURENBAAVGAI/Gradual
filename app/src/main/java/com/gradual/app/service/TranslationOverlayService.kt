package com.gradual.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.TextView
import android.window.WindowManager
import androidx.core.view.getChildCount
import androidx.core.view.getChildAt
import com.gradual.app.data.WordRepository
import com.gradual.app.model.OverlayMatchContext
import com.gradual.app.model.ScreenMatch
import com.gradual.app.model.WordPair
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class TranslationOverlayService : AccessibilityService() {

    private val TAG = "TranslationOverlay"
    private val windowManager by lazy { getSystemService(Context.WINDOW_SERVICE) as WindowManager }
    private val handler = Handler(Looper.getMainLooper())
    private val activeOverlays = ConcurrentHashMap<Int, OverlayView>()
    private val activeWords = ConcurrentHashMap<Int, WordPair>()
    private val isProcessing = AtomicBoolean(false)
    private val overlayScope = CoroutineScope(Dispatchers.IO)
    private var wordRepository: WordRepository? = null
    private var lastScreenSignature = ""
    private val pendingRemovals = ConcurrentHashMap<Int, Runnable>()

    override fun onCreate() {
        super.onCreate()
        wordRepository = WordRepository.getInstance(this)
        loadActiveWords()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.let {
            when (event.eventType) {
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
                AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                    scheduleScreenScan(event)
                }
            }
        }
    }

    override fun onInterrupt() {
        clearAllOverlays()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val info = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED or
                AccessibilityEvent.TYPE_VIEW_SCROLLED or
                AccessibilityEvent.TYPE_VIEW_CLICKED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_REQUEST_ENHANCED_WEB_ACCESSIBILITY
            notificationTimeout = 100
        }
        setServiceInfo(info)
        loadActiveWords()
    }

    private fun loadActiveWords() {
        overlayScope.launch {
            val words = withContext(Dispatchers.IO) {
                wordRepository?.getActiveWords() ?: emptyList()
            }
            updateActiveWords(words)
        }
    }

    private fun updateActiveWords(words: List<WordPair>) {
        handler.post {
            activeWords.clear()
            words.forEach { activeWords[it.id] = it }
            if (activeWords.isNotEmpty()) {
                scheduleScreenScan(null)
            } else {
                clearAllOverlays()
            }
        }
    }

    private fun scheduleScreenScan(event: AccessibilityEvent?) {
        if (isProcessing.getAndSet(true)) return

        handler.postDelayed({
            try {
                performScreenScan()
            } finally {
                isProcessing.set(false)
            }
        }, 50)
    }

    private fun performScreenScan() {
        val rootNode = rootInActiveWindow ?: return
        val matches = mutableListOf<ScreenMatch>()
        val signatureBuilder = StringBuilder()

        traverseAndMatch(rootNode, matches, signatureBuilder)
        val newSignature = signatureBuilder.toString()

        if (newSignature != lastScreenSignature) {
            lastScreenSignature = newSignature
            updateOverlays(matches)
        }
        rootNode.recycle()
    }

    private fun traverseAndMatch(
        node: AccessibilityNodeInfo,
        matches: MutableList<ScreenMatch>,
        signature: StringBuilder
    ) {
        val text = node.text?.toString()?.trim()
        if (text != null && text.isNotEmpty()) {
            signature.append(text).append(node.boundsInScreen.toShortString())

            val wordPair = findMatchingWord(text, node)
            if (wordPair != null) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (isValidBounds(bounds)) {
                    matches.add(ScreenMatch(wordPair, bounds))
                }
            }
        }

        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { child ->
                traverseAndMatch(child, matches, signature)
                child.recycle()
            }
        }
    }

    private fun findMatchingWord(text: String, node: AccessibilityNodeInfo): WordPair? {
        val normalizedText = text.trim()
        return activeWords.values.find { word ->
            if (!word.english.equals(normalizedText, ignoreCase = true)) return@find false
            if (!contextMatches(word.context, node)) return@find false
            true
        }
    }

    private fun contextMatches(wordContext: String, node: AccessibilityNodeInfo): Boolean {
        return when (wordContext) {
            "navigation" -> isInNavigationContext(node)
            "settings" -> isInSettingsContext(node)
            "notification" -> isInNotificationContext(node)
            "toolbar" -> isInToolbarContext(node)
            "dialog" -> isInDialogContext(node)
            else -> true
        }
    }

    private fun isInNavigationContext(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        repeat(5) {
            current?.let {
                val className = it.className?.toString().lowercase() ?: ""
                val id = it.viewIdResourceName?.lowercase() ?: ""
                if (className.contains("toolbar") || className.contains("actionbar") ||
                    className.contains("navbar") || className.contains("navigation") ||
                    id.contains("nav") || id.contains("toolbar") || id.contains("actionbar") ||
                    id.contains("back") || id.contains("home") || id.contains("recent")) {
                    return true
                }
                current = it.parent
            } ?: return false
        }
        return false
    }

    private fun isInSettingsContext(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        repeat(6) {
            current?.let {
                val className = it.className?.toString().lowercase() ?: ""
                val id = it.viewIdResourceName?.lowercase() ?: ""
                val pkg = it.packageName?.toString().lowercase() ?: ""
                if (pkg.contains("settings") || className.contains("settings") ||
                    id.contains("setting") || id.contains("preference")) {
                    return true
                }
                current = it.parent
            } ?: return false
        }
        return false
    }

    private fun isInNotificationContext(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        repeat(4) {
            current?.let {
                val pkg = it.packageName?.toString().lowercase() ?: ""
                val className = it.className?.toString().lowercase() ?: ""
                if (pkg.contains("notification") || className.contains("notification")) {
                    return true
                }
                current = it.parent
            } ?: return false
        }
        return false
    }

    private fun isInToolbarContext(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        repeat(4) {
            current?.let {
                val className = it.className?.toString().lowercase() ?: ""
                if (className.contains("toolbar") || className.contains("actionbar") ||
                    className.contains("appbar")) {
                    return true
                }
                current = it.parent
            } ?: return false
        }
        return false
    }

    private fun isInDialogContext(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        repeat(5) {
            current?.let {
                val className = it.className?.toString().lowercase() ?: ""
                if (className.contains("dialog") || className.contains("popup") ||
                    className.contains("bottomsheet")) {
                    return true
                }
                current = it.parent
            } ?: return false
        }
        return false
    }

    private fun isValidBounds(bounds: Rect): Boolean {
        return bounds.width() > 0 && bounds.height() > 0 &&
            bounds.left >= 0 && bounds.top >= 0 &&
            bounds.right <= windowManager.currentWindowMetrics.bounds.width() &&
            bounds.bottom <= windowManager.currentWindowMetrics.bounds.height()
    }

    private fun updateOverlays(matches: List<ScreenMatch>) {
        handler.post {
            val matchedIds = mutableSetOf<Int>()

            matches.forEach { match ->
                val overlayId = match.wordPair.id
                matchedIds.add(overlayId)

                val existing = activeOverlays[overlayId]
                if (existing != null) {
                    existing.updatePosition(match.bounds)
                } else {
                    createOverlay(match)
                }
            }

            activeOverlays.entries.forEach { entry ->
                if (entry.key !in matchedIds) {
                    scheduleRemoval(entry.key)
                }
            }
        }
    }

    private fun createOverlay(match: ScreenMatch) {
        val overlayView = OverlayView(this, match.wordPair)
        val params = createOverlayLayoutParams(match.bounds)

        try {
            windowManager.addView(overlayView, params)
            activeOverlays[match.wordPair.id] = overlayView
            overlayScope.launch {
                WordRepository.getInstance(this@TranslationOverlayService).incrementTimesSeen(match.wordPair.id)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add overlay", e)
        }
    }

    private fun createOverlayLayoutParams(bounds: Rect): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }

        return WindowManager.LayoutParams(
            bounds.width(),
            bounds.height(),
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = bounds.left
            y = bounds.top
        }
    }

    private fun scheduleRemoval(overlayId: Int) {
        val existing = pendingRemovals[overlayId]
        existing?.let { handler.removeCallbacks(it) }

        val runnable = Runnable {
            removeOverlay(overlayId)
        }
        pendingRemovals[overlayId] = runnable
        handler.postDelayed(runnable, 300)
    }

    private fun removeOverlay(overlayId: Int) {
        handler.post {
            pendingRemovals.remove(overlayId)
            activeOverlays.remove(overlayId)?.let { overlay ->
                try {
                    windowManager.removeViewImmediate(overlay)
                } catch (e: Exception) {
                    Log.w(TAG, "Error removing overlay", e)
                }
            }
        }
    }

    private fun clearAllOverlays() {
        handler.post {
            pendingRemovals.values.forEach { handler.removeCallbacks(it) }
            pendingRemovals.clear()
            activeOverlays.values.forEach { overlay ->
                try {
                    windowManager.removeViewImmediate(overlay)
                } catch (e: Exception) {
                    Log.w(TAG, "Error clearing overlay", e)
                }
            }
            activeOverlays.clear()
            lastScreenSignature = ""
        }
    }

    override fun onDestroy() {
        clearAllOverlays()
        overlayScope.cancel()
        super.onDestroy()
    }

    fun refreshActiveWords() {
        loadActiveWords()
    }

    inner class OverlayView(context: Context, private val wordPair: WordPair) :
        TextView(context).apply {

        private val backgroundPaint = android.graphics.Paint().apply {
            color = 0xE0000000.toInt()
            isAntiAlias = true
        }

        private val textPaint = android.graphics.Paint().apply {
            color = 0xFFFFFFFF.toInt()
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }

        private var currentBounds = Rect()

        init {
            setBackgroundResource(android.R.color.transparent)
            setPadding(8, 4, 8, 4)
            setText(wordPair.russian)
            setTextColor(0xFFFFFFFF)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setGravity(Gravity.CENTER)
            setBackground(android.graphics.drawable.GradientDrawable().apply {
                color = 0xE0000000
                setCornerRadius(8f)
            })
            setElevation(100f)
        }

        fun updatePosition(bounds: Rect) {
            currentBounds.set(bounds)
            val params = layoutParams as? WindowManager.LayoutParams ?: return
            params.x = bounds.left
            params.y = bounds.top
            params.width = bounds.width()
            params.height = bounds.height()
            try {
                windowManager.updateViewLayout(this, params)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to update overlay position", e)
            }
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            val rect = android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawRoundRect(rect, 8f, 8f, backgroundPaint)
            super.onDraw(canvas)
        }
    }
}