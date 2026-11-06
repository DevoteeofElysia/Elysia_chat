package io.github.devoteeofelysia.companion.data.remote

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneOffset

/**
 * DeepSeek 官方价目（美元 / 百万 token），按闲时、忙时分别计价。
 * 忙时：UTC 周一至周五 01:00–04:00、06:00–10:00（北京时间 09:00–12:00、14:00–18:00）。
 * 中国法定节假日按闲时处理，本期未单独实现，误差可忽略。
 */
object Pricing {

    private const val USD_TO_CNY = 7.2

    data class Price(
        val cacheHitUsd: Double,
        val cacheMissUsd: Double,
        val outputUsd: Double,
    )

    private val FlashPeak = Price(cacheHitUsd = 0.006, cacheMissUsd = 0.30, outputUsd = 1.20)
    private val FlashOffPeak = Price(cacheHitUsd = 0.003, cacheMissUsd = 0.15, outputUsd = 0.60)
    private val ProPeak = Price(cacheHitUsd = 0.044, cacheMissUsd = 1.32, outputUsd = 3.96)
    private val ProOffPeak = Price(cacheHitUsd = 0.022, cacheMissUsd = 0.66, outputUsd = 1.98)

    fun isPeak(at: Instant): Boolean {
        val utc = at.atZone(ZoneOffset.UTC)
        val day = utc.dayOfWeek
        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) return false
        val hour = utc.hour
        return hour in 1..3 || hour in 6..9
    }

    fun priceFor(model: String, at: Instant): Price {
        val peak = isPeak(at)
        return when {
            model.contains("pro", ignoreCase = true) -> if (peak) ProPeak else ProOffPeak
            else -> if (peak) FlashPeak else FlashOffPeak
        }
    }

    fun costCny(
        model: String,
        promptTokens: Int,
        cachedTokens: Int,
        completionTokens: Int,
        at: Instant = Instant.now(),
    ): Double {
        val price = priceFor(model, at)
        val cached = cachedTokens.coerceIn(0, promptTokens)
        val miss = (promptTokens - cached).coerceAtLeast(0)
        val usd = (miss * price.cacheMissUsd + cached * price.cacheHitUsd + completionTokens * price.outputUsd) / 1_000_000.0
        return usd * USD_TO_CNY
    }
}
