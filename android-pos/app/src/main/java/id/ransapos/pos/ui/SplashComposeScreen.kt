package id.ransapos.pos.ui

import android.app.Activity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import id.ransapos.pos.R

/** Sama dengan --bg-0 di halaman login web; dipakai juga oleh `splash_background`. */
private val SplashBackground = Color(0xFF05080E)
private val AuraGold = Color(0xFFF5C64A)

/** Layar pembuka: logo Ganxie dengan aura berputar, meniru `.logo-wrap` di login web. */
@Composable
fun SplashComposeScreen(label: String) {
    MatchSystemBars()

    Box(
        modifier = Modifier.fillMaxSize().background(SplashBackground),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            GanxieAuraLogo()
            Spacer(Modifier.height(20.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = PosColors.OnNavy.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun GanxieAuraLogo() {
    val motion = rememberInfiniteTransition(label = "aura")
    val spin by motion.animateFloat(
        0f, 360f, infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "putaran"
    )
    val breath by motion.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2_750, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "napas"
    )
    val glint by motion.animateFloat(
        0f, 1f, infiniteRepeatable(tween(3_000, easing = FastOutSlowInEasing)), label = "kilau"
    )

    Box(modifier = Modifier.size(280.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val ring = 220.dp.toPx() / 2f
            val glow = size.minDimension / 2f * (0.92f + 0.08f * breath)
            drawCircle(
                brush = Brush.radialGradient(
                    0f to AuraGold.copy(alpha = 0.24f),
                    0.45f to Color(0xFF1F6BA8).copy(alpha = 0.16f),
                    1f to Color.Transparent,
                    center = center,
                    radius = glow
                ),
                radius = glow,
                alpha = 0.5f + 0.5f * breath
            )
            rotate(spin) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        0f to Color.Transparent,
                        0.5f to Color.Transparent,
                        0.9f to AuraGold.copy(alpha = 0.6f),
                        1f to Color.Transparent,
                        center = center
                    ),
                    radius = ring * 0.905f,
                    style = Stroke(width = ring * 0.13f)
                )
            }
        }
        Image(
            painter = painterResource(R.drawable.ganxie_logo),
            contentDescription = "Ganxie",
            modifier = Modifier
                .size(158.dp)
                // Lapisan sendiri supaya kilau hanya mengenai gambar logonya.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val band = size.width * 0.35f
                    onDrawWithContent {
                        drawContent()
                        val x = -band + (size.width + band * 2) * glint
                        drawRect(
                            brush = Brush.linearGradient(
                                listOf(Color.Transparent, Color(0xD9FFF9E4), Color.Transparent),
                                start = Offset(x - band / 2, 0f),
                                end = Offset(x + band / 2, band * 0.33f)
                            ),
                            blendMode = BlendMode.SrcAtop
                        )
                    }
                }
        )
    }
}

/** Warna bilah sistem ikut layar pembuka, lalu kembali seperti semula. */
@Suppress("DEPRECATION")
@Composable
private fun MatchSystemBars() {
    val window = (LocalContext.current as? Activity)?.window ?: return
    DisposableEffect(window) {
        val status = window.statusBarColor
        val navigation = window.navigationBarColor
        window.statusBarColor = SplashBackground.toArgb()
        window.navigationBarColor = SplashBackground.toArgb()
        onDispose {
            window.statusBarColor = status
            window.navigationBarColor = navigation
        }
    }
}
