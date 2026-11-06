package io.github.devoteeofelysia.companion.data.remote

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class DeepSeekClient(private val apiKeyProvider: () -> String?) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(180, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val mediaType = "application/json".toMediaType()

    fun streamChat(
        model: String,
        messages: List<ChatMessageDto>,
        maxTokens: Int = 800,
    ): Flow<StreamEvent> = callbackFlow {
        val key = apiKeyProvider()?.takeIf { it.isNotBlank() }
        if (key == null) {
            trySend(StreamEvent.Failure(401, "还没有填写 API Key"))
            close()
            return@callbackFlow
        }

        val payload = ChatRequestDto(
            model = model,
            messages = messages,
            stream = true,
            temperature = 1.0,
            maxTokens = maxTokens,
            thinking = ThinkingDto("disabled"),
            streamOptions = StreamOptionsDto(includeUsage = true),
        )
        val request = Request.Builder()
            .url(ENDPOINT)
            .addHeader("Authorization", "Bearer $key")
            .addHeader("Accept", "text/event-stream")
            .post(json.encodeToString(ChatRequestDto.serializer(), payload).toRequestBody(mediaType))
            .build()

        val call = http.newCall(request)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                trySend(StreamEvent.Failure(-1, e.message ?: "网络连接失败"))
                close()
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        val message = parseError(resp.body?.string())
                        trySend(StreamEvent.Failure(resp.code, message))
                        close()
                        return
                    }
                    val source = resp.body?.source()
                    if (source == null) {
                        trySend(StreamEvent.Failure(-2, "响应为空"))
                        close()
                        return
                    }
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty()) continue
                        if (data == "[DONE]") {
                            trySend(StreamEvent.Done)
                            break
                        }
                        try {
                            val chunk = json.decodeFromString(ChatChunkDto.serializer(), data)
                            chunk.choices.firstOrNull()?.delta?.content?.let { piece ->
                                if (piece.isNotEmpty()) trySend(StreamEvent.Delta(piece))
                            }
                            chunk.usage?.let {
                                trySend(StreamEvent.Usage(it.promptTokens, it.completionTokens, it.cacheHitTokens))
                            }
                        } catch (_: Exception) {
                            // 单条坏包跳过，不中断整段流
                        }
                    }
                }
                close()
            }
        })

        awaitClose { call.cancel() }
    }

    /** 非流式 JSON 调用，供摘要、事实抽取、情绪打标使用。 */
    suspend fun completeJson(
        model: String,
        system: String,
        user: String,
        temperature: Double,
        maxTokens: Int = 900,
    ): Result<Pair<String, StreamEvent.Usage>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = apiKeyProvider()?.takeIf { it.isNotBlank() } ?: error("API Key 为空")
            val payload = ChatRequestDto(
                model = model,
                messages = listOf(ChatMessageDto("system", system), ChatMessageDto("user", user)),
                stream = false,
                temperature = temperature,
                maxTokens = maxTokens,
                thinking = ThinkingDto("disabled"),
                responseFormat = ResponseFormatDto("json_object"),
            )
            val request = Request.Builder()
                .url(ENDPOINT)
                .addHeader("Authorization", "Bearer $key")
                .post(json.encodeToString(ChatRequestDto.serializer(), payload).toRequestBody(mediaType))
                .build()

            http.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}：${parseError(body)}")
                val chunk = json.decodeFromString(ChatChunkDto.serializer(), body)
                val text = chunk.choices.firstOrNull()?.message?.content ?: error("空响应")
                val usage = chunk.usage?.let {
                    StreamEvent.Usage(it.promptTokens, it.completionTokens, it.cacheHitTokens)
                } ?: StreamEvent.Usage(0, 0, 0)
                text to usage
            }
        }
    }

    /** 纯文本非流式调用，供通知文案使用。 */
    suspend fun completeText(
        model: String,
        system: String,
        user: String,
        temperature: Double,
        maxTokens: Int = 80,
    ): Result<Pair<String, StreamEvent.Usage>> = withContext(Dispatchers.IO) {
        runCatching {
            val key = apiKeyProvider()?.takeIf { it.isNotBlank() } ?: error("API Key 为空")
            val payload = ChatRequestDto(
                model = model,
                messages = listOf(ChatMessageDto("system", system), ChatMessageDto("user", user)),
                stream = false,
                temperature = temperature,
                maxTokens = maxTokens,
                thinking = ThinkingDto("disabled"),
            )
            val request = Request.Builder()
                .url(ENDPOINT)
                .addHeader("Authorization", "Bearer $key")
                .post(json.encodeToString(ChatRequestDto.serializer(), payload).toRequestBody(mediaType))
                .build()

            http.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}：${parseError(body)}")
                val chunk = json.decodeFromString(ChatChunkDto.serializer(), body)
                val text = chunk.choices.firstOrNull()?.message?.content ?: error("空响应")
                val usage = chunk.usage?.let {
                    StreamEvent.Usage(it.promptTokens, it.completionTokens, it.cacheHitTokens)
                } ?: StreamEvent.Usage(0, 0, 0)
                text to usage
            }
        }
    }

    suspend fun testConnection(model: String): Result<Unit> = withContext(Dispatchers.IO) {        runCatching {
            val key = apiKeyProvider()?.takeIf { it.isNotBlank() } ?: error("API Key 为空")
            val payload = ChatRequestDto(
                model = model,
                messages = listOf(ChatMessageDto("user", "ping")),
                stream = false,
                temperature = 0.0,
                maxTokens = 1,
                thinking = ThinkingDto("disabled"),
            )
            val request = Request.Builder()
                .url(ENDPOINT)
                .addHeader("Authorization", "Bearer $key")
                .post(json.encodeToString(ChatRequestDto.serializer(), payload).toRequestBody(mediaType))
                .build()
            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code}：${parseError(resp.body?.string())}")
                }
                Unit
            }
        }
    }

    private fun parseError(body: String?): String {
        if (body.isNullOrBlank()) return "未知错误"
        return try {
            json.decodeFromString(ErrorEnvelope.serializer(), body).error?.message
                ?: body.take(200)
        } catch (_: Exception) {
            body.take(200)
        }
    }

    companion object {
        private const val ENDPOINT = "https://api.deepseek.com/chat/completions"
    }
}
