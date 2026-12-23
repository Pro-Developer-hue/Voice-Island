package io.github.prodeveloperhue.voiceisland

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo

/** Puts text at the cursor of the focused field. */
object Inserter {
    enum class Result { TYPED, COPIED, PASSWORD }

    private fun focused(service: AccessibilityService) =
        service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)

    fun inPassword(service: AccessibilityService) = focused(service)?.isPassword == true

    fun inTextBox(service: AccessibilityService) = focused(service)?.isEditable == true

    fun insert(service: AccessibilityService, spoken: String): Result {
        val node = focused(service)
        if (node?.isPassword == true) return Result.PASSWORD
        if (node == null || !node.isEditable) {
            copy(service, spoken)
            return Result.COPIED
        }
        val old = if (node.isShowingHintText) "" else node.text?.toString().orEmpty()
        val a = node.textSelectionStart
        val b = node.textSelectionEnd
        val valid = a in 0..old.length && b in 0..old.length
        val from = if (valid) minOf(a, b) else old.length
        val to = if (valid) maxOf(a, b) else old.length
        val before = old.substring(0, from)

        var piece = spoken
        val last = before.trimEnd().lastOrNull()
        if (last == null || last in ".!?") piece = piece.replaceFirstChar { it.uppercase() }
        if (before.isNotEmpty() && !before.last().isWhitespace()) piece = " $piece"

        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
            before + piece + old.substring(to))
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            val cursor = Bundle()
            val at = from + piece.length
            cursor.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, at)
            cursor.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, at)
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, cursor)
            return Result.TYPED
        }
        copy(service, piece)
        return if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) Result.TYPED
        else Result.COPIED
    }

    private fun copy(service: AccessibilityService, text: String) {
        service.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Voice Island", text))
    }
}
