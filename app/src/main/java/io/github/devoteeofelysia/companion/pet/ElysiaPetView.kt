package io.github.devoteeofelysia.companion.pet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import io.github.devoteeofelysia.companion.R
import kotlin.math.abs
import kotlin.math.sin

/**
 * 爱莉希雅悬浮桌宠原生 60fps 渲染视图：
 * - 使用精修高清透明 PNG（秋千常驻态 & 吹喇叭庆祝态）；
 * - 底边锚定挤压与弹性回弹（scaleX / scaleY / rotation）；
 * - 支持抚摸粉爱心粒子与深夜困倦 Zzz 飘浮装饰。
 */
class ElysiaPetView(context: Context) : View(context) {

    private val swingBmp: Bitmap = BitmapFactory.decodeResource(resources, R.drawable.elysia_pet_swing)
    private val trumpetBmp: Bitmap = BitmapFactory.decodeResource(resources, R.drawable.elysia_pet_trumpet)

    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val heartPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 255, 126, 178)
        style = Paint.Style.FILL
    }
    private val zzzPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 186, 214, 255)
        textSize = 14f * resources.displayMetrics.density
        isFakeBoldText = true
    }

    var pose: String = PetState.POSE_SWING
    var animScaleX: Float = 1f
    var animScaleY: Float = 1f
    var animRotationDeg: Float = 0f
    var animOffsetY: Float = 0f
    var spriteAlpha: Float = 0.95f
    var sleepyMode: Boolean = false
    var heartEffectProgress: Float = -1f // 0..1 时播放飘心
    var zzzPhase: Float = 0f

    private val dstRect = RectF()
    private val heartPath = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = if (pose == PetState.POSE_TRUMPET) trumpetBmp else swingBmp
        val pad = width * 0.12f
        val availW = (width - pad * 2f).coerceAtLeast(1f)
        val availH = (height - pad * 2f).coerceAtLeast(1f)
        val ratio = minOf(availW / bmp.width, availH / bmp.height)
        val drawW = bmp.width * ratio
        val drawH = bmp.height * ratio
        val left = (width - drawW) * 0.5f
        val bottom = height - pad * 0.7f
        val top = bottom - drawH

        bmpPaint.alpha = (spriteAlpha.coerceIn(0.25f, 1f) * 255).toInt()

        canvas.save()
        // 底边中心锚定：落地挤压、过冲回弹和摆动都自然贴合底面
        val pivotX = width * 0.5f
        val pivotY = bottom
        canvas.translate(0f, animOffsetY)
        canvas.scale(animScaleX, animScaleY, pivotX, pivotY)
        canvas.rotate(animRotationDeg, pivotX, top + drawH * 0.22f)
        dstRect.set(left, top, left + drawW, bottom)
        canvas.drawBitmap(bmp, null, dstRect, bmpPaint)
        canvas.restore()

        // 抚摸/开心飘心特效
        if (heartEffectProgress in 0f..1f) {
            val p = heartEffectProgress
            val fade = ((1f - p) * 240).toInt().coerceIn(0, 240)
            heartPaint.alpha = fade
            val r = width * 0.048f
            drawHeart(canvas, width * 0.30f + sin(p * 6f) * 8f, top + drawH * 0.25f - p * 36f, r)
            drawHeart(canvas, width * 0.72f - sin(p * 5f) * 8f, top + drawH * 0.18f - p * 44f, r * 0.85f)
        }

        // 深夜困倦 Zzz
        if (sleepyMode) {
            val t = (zzzPhase % 1f)
            zzzPaint.alpha = ((1f - abs(t - 0.5f) * 1.6f) * 220).toInt().coerceIn(40, 220)
            val zx = width * 0.72f + sin(t * 6.28f) * 5f
            val zy = top + drawH * 0.22f - t * 24f
            canvas.drawText("Zzz", zx, zy, zzzPaint)
        }
    }

    private fun drawHeart(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        heartPath.reset()
        heartPath.moveTo(cx, cy + r * 0.9f)
        heartPath.cubicTo(cx - r * 1.6f, cy - r * 0.2f, cx - r * 0.8f, cy - r * 1.3f, cx, cy - r * 0.4f)
        heartPath.cubicTo(cx + r * 0.8f, cy - r * 1.3f, cx + r * 1.6f, cy - r * 0.2f, cx, cy + r * 0.9f)
        heartPath.close()
        canvas.drawPath(heartPath, heartPaint)
    }
}
