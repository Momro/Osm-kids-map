package com.momro.weltentdecker.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.momro.weltentdecker.R
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val GLOBE_SIZE = 512

@Composable
fun GlobeOverlay(texture: Bitmap, onTap: () -> Unit = {}, alpha: Float = 1f, modifier: Modifier = Modifier) {
    var yaw by remember { mutableStateOf(0f) }
    var pitch by remember { mutableStateOf(0f) }

    val key = ((yaw * 32).toInt() shl 16) xor (pitch * 32).toInt()
    val globe = remember(texture, key) { renderGlobeBitmap(texture, yaw, pitch) }

    val stars = remember {
        val rnd = Random(42)
        List(240) { Offset(rnd.nextFloat(), rnd.nextFloat()) to rnd.nextFloat() }
    }

    Box(modifier = modifier.fillMaxSize().alpha(alpha).background(Color(0xFF0A1230))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF16296B), Color(0xFF070D24))))
            val small = stars.filter { it.second < 0.8f }
                .map { Offset(it.first.x * size.width, it.first.y * size.height) }
            val big = stars.filter { it.second >= 0.8f }
                .map { Offset(it.first.x * size.width, it.first.y * size.height) }
            if (small.isNotEmpty()) drawPoints(small, PointMode.Points, color = Color.White.copy(alpha = 0.55f), strokeWidth = 1.5f)
            if (big.isNotEmpty()) drawPoints(big, PointMode.Points, color = Color(0xFFBFD4FF), strokeWidth = 3f)
        }
        Image(
            bitmap = globe.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = 1f + (1f - alpha) * 0.8f
                    scaleX = s
                    scaleY = s
                }
                .pointerInput(texture) {
                    detectDragGestures { _, drag ->
                        val d = minOf(size.width, size.height).toFloat()
                        yaw -= drag.x / d * PI.toFloat()
                        pitch = (pitch - drag.y / d * (PI.toFloat() / 2f)).coerceIn(-1.45f, 1.45f)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onTap() })
                }
        )
        Text(
            text = stringResource(R.string.globe_hint),
            color = Color.White,
            fontSize = 20.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 120.dp)
        )
    }
}

private fun renderGlobeBitmap(texture: Bitmap, yaw: Float, pitch: Float, outSize: Int = GLOBE_SIZE): Bitmap {
    val texW = texture.width
    val texH = texture.height
    val texPixels = IntArray(texW * texH)
    texture.getPixels(texPixels, 0, texW, 0, 0, texW, texH)

    val pixels = IntArray(outSize * outSize)
    val r = outSize / 2f
    val cosY = cos(yaw.toDouble())
    val sinY = sin(yaw.toDouble())
    val cosP = cos(pitch.toDouble())
    val sinP = sin(pitch.toDouble())
    for (j in 0 until outSize) {
        val v = (j + 0.5f - r) / r
        val y0 = (-v).toDouble()
        val row = j * outSize
        for (i in 0 until outSize) {
            val u = ((i + 0.5f - r) / r).toDouble()
            val w2 = u * u + v * v
            if (w2 >= 1.0) continue
            val w = sqrt(1.0 - w2)
            val x1 = u * cosY - w * sinY
            val z1 = u * sinY + w * cosY
            val y2 = y0 * cosP + z1 * sinP
            val z2 = -y0 * sinP + z1 * cosP
            val lat = asin(y2.coerceIn(-1.0, 1.0))
            val lon = atan2(x1, z2)
            var tx = (((lon + PI) / (2.0 * PI)) * texW).toInt()
            tx = ((tx % texW) + texW) % texW
            val ty = (((PI / 2.0 - lat) / PI) * texH).toInt().coerceIn(0, texH - 1)
            pixels[row + i] = texPixels[ty * texW + tx]
        }
    }

    val out = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(out)
    val glowPaint = Paint().apply {
        shader = RadialGradient(
            r, r, r * 1.15f,
            AndroidColor.argb(80, 90, 150, 255),
            AndroidColor.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawCircle(r, r, r * 1.15f, glowPaint)
    canvas.drawBitmap(Bitmap.createBitmap(pixels, outSize, outSize, Bitmap.Config.ARGB_8888), 0f, 0f, null)
    val shadePaint = Paint().apply {
        shader = RadialGradient(
            r, r, r,
            AndroidColor.TRANSPARENT,
            AndroidColor.argb(55, 0, 0, 20),
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawCircle(r, r, r, shadePaint)
    val highlightPaint = Paint().apply {
        shader = RadialGradient(
            r * 0.7f, r * 0.65f, r * 0.8f,
            AndroidColor.argb(100, 255, 255, 255),
            AndroidColor.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawCircle(r, r, r, highlightPaint)
    val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = outSize / 128f
        color = AndroidColor.argb(110, 130, 190, 255)
    }
    canvas.drawCircle(r, r, r - ringPaint.strokeWidth / 2, ringPaint)
    return out
}
