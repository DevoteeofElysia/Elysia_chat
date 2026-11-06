package io.github.devoteeofelysia.companion.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChatMessageDto(val role: String, val content: String)

@Serializable
data class ThinkingDto(val type: String)

@Serializable
data class StreamOptionsDto(@SerialName("include_usage") val includeUsage: Boolean = true)

@Serializable
data class ResponseFormatDto(val type: String = "json_object")

@Serializable
data class ChatRequestDto(
    val model: String,
    val messages: List<ChatMessageDto>,
    val stream: Boolean = false,
    val temperature: Double? = null,
    @SerialName("max_tokens") val maxTokens: Int? = null,
    val thinking: ThinkingDto? = null,
    @SerialName("stream_options") val streamOptions: StreamOptionsDto? = null,
    @SerialName("response_format") val responseFormat: ResponseFormatDto? = null,
)

@Serializable
data class DeltaDto(
    val content: String? = null,
    @SerialName("reasoning_content") val reasoningContent: String? = null,
)

@Serializable
data class ChoiceDto(
    val delta: DeltaDto? = null,
    val message: ChatMessageDto? = null,
    @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
data class UsageDto(
    @SerialName("prompt_tokens") val promptTokens: Int = 0,
    @SerialName("completion_tokens") val completionTokens: Int = 0,
    @SerialName("prompt_cache_hit_tokens") val cacheHitTokens: Int = 0,
)

@Serializable
data class ChatChunkDto(
    val choices: List<ChoiceDto> = emptyList(),
    val usage: UsageDto? = null,
)

@Serializable
data class ErrorEnvelope(val error: ErrorBody? = null)

@Serializable
data class ErrorBody(
    val message: String? = null,
    val type: String? = null,
    val code: String? = null,
)

sealed interface StreamEvent {
    data class Delta(val text: String) : StreamEvent
    data class Usage(val prompt: Int, val completion: Int, val cacheHit: Int) : StreamEvent
    data object Done : StreamEvent
    data class Failure(val code: Int, val message: String) : StreamEvent
}
