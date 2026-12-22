package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay

private val SplashBg = Color(0xFFF8FAFC)
private val SplashEmerald = Color(0xFF059669)
private val SplashCharcoal = Color(0xFF262626)
private val SplashSlate900 = Color(0xFF0F172A)
private val SplashSlate500 = Color(0xFF64748B)

object HsseSplashMeta {
    const val BRAND_NAME = "HSSE.Tech"
    const val COPYRIGHT = "© 2025 HSSE.Tech"
    const val VERSION_LABEL = "Version 1.1"
}

private object HsseLogoPaths {
    const val LEFT_DOME = "M 35 190 C 35 125 65 75 112 52 L 101 190 Z"
    const val CENTER_DOME = "M 119 190 L 136 32 Q 138 20 150 20 L 250 20 Q 262 20 264 32 L 281 190 Z"
    const val RIGHT_DOME = "M 365 190 C 365 125 335 75 288 52 L 299 190 Z"
    const val BRIM = "M34,202 H366 A16,16 0 0,1 382,218 A16,16 0 0,1 366,234 H34 A16,16 0 0,1 18,218 A16,16 0 0,1 34,202 Z"
    const val SINGLE_TOOTH = "M 168 386 L 176 432 L 224 432 L 232 386 Z"

    fun parse(pathData: String): Path = PathParser().parsePathString(pathData).toPath()

    fun createGearRingPath(): Path = Path().apply {
        fillType = PathFillType.EvenOdd
        addOval(Rect(200f - 134f, 260f - 134f, 200f + 134f, 260f + 134f))
        addOval(Rect(200f - 84f, 260f - 84f, 200f + 84f, 260f + 84f))
    }
}

@Composable
fun HsseSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        delay(1900L)
        onFinished()
    }

    val infinite = rememberInfiniteTransition(label = "hsseGearSpin")
    val gearAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spinGear"
    )

    val leftDomePath = remember { HsseLogoPaths.parse(HsseLogoPaths.LEFT_DOME) }
    val centerDomePath = remember { HsseLogoPaths.parse(HsseLogoPaths.CENTER_DOME) }
    val rightDomePath = remember { HsseLogoPaths.parse(HsseLogoPaths.RIGHT_DOME) }
    val brimPath = remember { HsseLogoPaths.parse(HsseLogoPaths.BRIM) }
    val singleToothPath = remember { HsseLogoPaths.parse(HsseLogoPaths.SINGLE_TOOTH) }
    val gearRingPath = remember { HsseLogoPaths.createGearRingPath() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SplashBg)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp)
    ) {
        // Center: Static Green Helmet + 360° Smooth Spinning Bottom Half-Gear + HSSE.Tech
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(modifier = Modifier.size(width = 180.dp, height = 207.dp)) {
                val scaleFactor = minOf(size.width / 400f, size.height / 460f)
                val offsetX = (size.width - 400f * scaleFactor) / 2f
                val offsetY = (size.height - 460f * scaleFactor) / 2f

                withTransform({
                    translate(left = offsetX, top = offsetY)
                    scale(scaleX = scaleFactor, scaleY = scaleFactor, pivot = Offset.Zero)
                }) {
                    // 1. Static HSE Green Helmet (#059669)
                    drawPath(leftDomePath, color = SplashEmerald)
                    drawPath(centerDomePath, color = SplashEmerald)
                    drawPath(rightDomePath, color = SplashEmerald)
                    drawPath(brimPath, color = SplashEmerald)

                    // 2. Bottom Half-Clipped 8-Tooth Charcoal Gear (#262626) spinning 360° smoothly
                    clipRect(left = 0f, top = 260f, right = 400f, bottom = 460f) {
                        withTransform({
                            rotate(degrees = gearAngle, pivot = Offset(200f, 260f))
                        }) {
                            drawPath(gearRingPath, color = SplashCharcoal)
                            for (i in 0 until 8) {
                                withTransform({
                                    rotate(degrees = i * 45f, pivot = Offset(200f, 260f))
                                }) {
                                    drawPath(singleToothPath, color = SplashCharcoal)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = SplashSlate900, fontWeight = FontWeight.ExtraBold)) {
                        append("HSSE")
                    }
                    withStyle(SpanStyle(color = SplashEmerald, fontWeight = FontWeight.ExtraBold)) {
                        append(".Tech")
                    }
                },
                fontSize = 28.sp,
                letterSpacing = 0.4.sp,
                textAlign = TextAlign.Center
            )
        }

        // Bottom Footer: Small Copyright 2025 & Version 1.1
        Text(
            text = "${HsseSplashMeta.COPYRIGHT}  •  ${HsseSplashMeta.VERSION_LABEL}",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = SplashSlate500,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun HsseSplashScreenPreview() {
    MyApplicationTheme {
        HsseSplashScreen(onFinished = {})
    }
}
