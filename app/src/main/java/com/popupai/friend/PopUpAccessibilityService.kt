package com.popupai.friend

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class PopUpAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val target = prefs.getString(KEY_TARGET_PACKAGE, DEFAULT_TARGET) ?: DEFAULT_TARGET
        if (target.isNotBlank() && event.packageName?.toString() != target) return

        val root = rootInActiveWindow ?: return
        val texts = mutableListOf<String>()
        collectVisibleText(root, texts)
        root.recycle()

        val cleaned = texts.map { it.trim() }.filter { it.length >= 2 }
            .distinct().takeLast(80).joinToString("\n")
        if (cleaned.isNotBlank()) {
            prefs.edit().putString(KEY_LATEST_ROOM_TEXT, cleaned)
                .putLong(KEY_CAPTURED_AT, System.currentTimeMillis()).apply()
        }

        // Detect a visible !ai: command exposed by PopUp's accessibility tree.
        val command = texts.asReversed()
            .map { it.trim() }
            .firstOrNull { it.startsWith("!ai:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
            .orEmpty()
        val previous = prefs.getString(KEY_LAST_COMMAND, "") ?: ""
        if (command.isNotBlank() && command != previous) {
            prefs.edit().putString(KEY_LAST_COMMAND, command).apply()
            val launch = android.content.Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_AI_COMMAND, command)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                    android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(launch)
        } else if (command.isBlank() && previous.isNotBlank()) {
            prefs.edit().putString(KEY_LAST_COMMAND, "").apply()
        }
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo, out: MutableList<String>) {
        node.text?.toString()?.let { if (it.isNotBlank()) out.add(it) }
        node.contentDescription?.toString()?.let { if (it.isNotBlank()) out.add(it) }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectVisibleText(child, out)
            child.recycle()
        }
    }

    override fun onInterrupt() = Unit

    companion object {
        const val PREFS = "popup_ai_prefs"
        const val KEY_TARGET_PACKAGE = "target_package_name"
        const val DEFAULT_TARGET = "cn.gem.android"
        const val KEY_LATEST_ROOM_TEXT = "latest_room_text"
        const val KEY_CAPTURED_AT = "captured_at"
        const val KEY_LAST_COMMAND = "last_ai_command"
        const val KEY_API_KEY = "gemini_api_key"
        const val KEY_MODEL = "gemini_model_name"
    }
}
