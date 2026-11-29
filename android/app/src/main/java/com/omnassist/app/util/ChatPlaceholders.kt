package com.omnassist.app.util

/**
 * Chat apps often expose their empty-field hint (e.g. Telegram "پیام...") as node.text.
 * Treat those as empty so the user does not have to delete them manually.
 */
object ChatPlaceholders {

    private val exact = setOf(
        "پیام",
        "پیام...",
        "پیام…",
        "پیامت را بنویس",
        "پیام خود را بنویسید",
        "message",
        "message...",
        "message…",
        "write a message...",
        "write a message…",
        "type a message",
        "type a message...",
        "send a message",
        "发送消息",
        "傳送訊息",
        "写消息",
        "輸入訊息",
    )

    fun isPlaceholder(raw: String?): Boolean {
        val t = raw?.trim().orEmpty()
        if (t.isEmpty()) return true
        if (t.length > 48) return false
        val lower = t.lowercase()
        if (lower in exact) return true
        // "پیام...." / "Message....." with variable dots
        if (lower.matches(Regex("""^(پیام|message|msg)\.*$"""))) return true
        if (lower.matches(Regex("""^(write|type|send)\s+a\s+message\.+$"""))) return true
        return false
    }

    fun realTextOrEmpty(raw: String?): String {
        val t = raw?.trim().orEmpty()
        return if (isPlaceholder(t)) "" else t
    }
}
