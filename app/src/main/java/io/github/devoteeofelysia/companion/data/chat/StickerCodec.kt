package io.github.devoteeofelysia.companion.data.chat

/**
 * 把一条助手消息的内容拆成"气泡级"的片段，并支持删掉其中一片后重建。
 * 内容格式：文本片段之间用 <msg> 分隔，表情包写成 <sticker:id>。
 */
object StickerCodec {

    private val REGEX = Regex("<sticker:(\\w+)>")

    data class Piece(
        val text: String? = null,
        val stickerId: String? = null,
    )

    fun parse(raw: String): List<Piece> {
        val result = mutableListOf<Piece>()
        var last = 0
        REGEX.findAll(raw).forEach { match ->
            val before = raw.substring(last, match.range.first).trim()
            if (before.isNotEmpty()) result += Piece(text = before)
            result += Piece(stickerId = match.groupValues[1])
            last = match.range.last + 1
        }
        val tail = raw.substring(last).trim()
        if (tail.isNotEmpty()) result += Piece(text = tail)
        return result
    }

    fun rebuild(pieces: List<Piece>): String = pieces.joinToString("\n") { piece ->
        piece.text ?: "<sticker:${piece.stickerId}>"
    }
}
