package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/**
 * User-enabled helper. It only inspects Android's own App Info / confirmation screens while
 * completing a force-stop request explicitly spoken by the user. No app content is collected.
 */
class AssistantAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var pendingPackage: String? = null
    private var pendingLabel: String = ""
    private var stage = Stage.IDLE

    private enum class Stage { IDLE, FIND_FORCE_STOP, CONFIRM_FORCE_STOP }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (stage == Stage.IDLE || event == null) return
        // Restrict all UI inspection and clicks to the Android Settings package.
        if (event.packageName?.toString() != "com.android.settings") return
        val root = rootInActiveWindow ?: return
        when (stage) {
            Stage.FIND_FORCE_STOP -> if (clickMatching(root, setOf("force stop", "فرض الإيقاف", "إيقاف إجباري")) == true) {
                stage = Stage.CONFIRM_FORCE_STOP
                armTimeout()
            }
            Stage.CONFIRM_FORCE_STOP -> if (clickMatching(
                root,
                setOf("ok", "موافق", "force stop", "فرض الإيقاف", "إيقاف إجباري"),
            ) == true) {
                clearPending()
            }
            Stage.IDLE -> Unit
        }
    }

    private fun clickMatching(root: AccessibilityNodeInfo, labels: Set<String>): Boolean? {
        val target = findClickable(root, labels) ?: return null
        return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private fun findClickable(node: AccessibilityNodeInfo, labels: Set<String>): AccessibilityNodeInfo? {
        val text = sequenceOf(node.text, node.contentDescription)
            .filterNotNull()
            .joinToString(" ")
            .trim()
            .lowercase(Locale.ROOT)
        if (node.isEnabled && node.isClickable && labels.any { text == it || text.contains(it) }) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findClickable(child, labels)
            if (found != null) return found
        }
        return null
    }

    fun requestForceStop(packageName: String, appLabel: String): Boolean {
        if (packageName.isBlank()) return false
        pendingPackage = packageName
        pendingLabel = appLabel
        stage = Stage.FIND_FORCE_STOP
        armTimeout()
        return runCatching {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        }.getOrElse {
            clearPending()
            false
        }
    }

    private fun armTimeout() {
        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, 12_000L)
    }

    private val timeoutRunnable = Runnable { clearPending() }

    private fun clearPending() {
        handler.removeCallbacks(timeoutRunnable)
        pendingPackage = null
        pendingLabel = ""
        stage = Stage.IDLE
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        clearPending()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        clearPending()
        instance = null
        super.onDestroy()
    }

    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun lockScreen(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) else false

    companion object {
        @Volatile var instance: AssistantAccessibilityService? = null
            private set
        val isEnabled: Boolean get() = instance != null
    }
}
