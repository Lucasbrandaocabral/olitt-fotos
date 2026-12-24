package com.olitt.fotos.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.olitt.fotos.R

// Identidade do Olitt Fotos: três cores vivas sobre branco. O azul é a ação, o coral e o
// amarelo são o morro e o sol da marca. As fotos ficam sempre sobre fundo neutro.
val Blue = Color(0xFF2B35F5)
val Coral = Color(0xFFFF5A4F)
val Peach = Color(0xFFFF9A76)
val Sun = Color(0xFFFFC629)
val Navy = Color(0xFF16123F)
val Paper = Color(0xFFFFFFFF)
val Mist = Color(0xFFF1F2FD)
val MistHigh = Color(0xFFE2E4FA)
val Muted = Color(0xFF625F85)

val Gabarito = FontFamily(
    Font(R.font.gabarito_regular, FontWeight.Normal),
    Font(R.font.gabarito_medium, FontWeight.Medium),
    Font(R.font.gabarito_bold, FontWeight.Bold),
    Font(R.font.gabarito_extrabold, FontWeight.ExtraBold),
)

private val colors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = MistHigh,
    onPrimaryContainer = Navy,
    secondary = Coral,
    onSecondary = Color.White,
    secondaryContainer = MistHigh,
    onSecondaryContainer = Navy,
    background = Paper,
    onBackground = Navy,
    surface = Paper,
    onSurface = Navy,
    surfaceVariant = MistHigh,
    onSurfaceVariant = Muted,
    surfaceContainerLowest = Paper,
    surfaceContainerLow = Mist,
    surfaceContainer = Mist,
    surfaceContainerHigh = Mist,
    surfaceContainerHighest = MistHigh,
    outline = Color(0xFF8E8CB4),
    outlineVariant = MistHigh,
    error = Color(0xFFC92A22),
)

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = Gabarito, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp,
)

private val type = Typography(
    displaySmall = style(44, 48, FontWeight.ExtraBold, -0.8),
    headlineLarge = style(34, 38, FontWeight.ExtraBold, -0.5),
    headlineMedium = style(30, 34, FontWeight.ExtraBold, -0.4),
    headlineSmall = style(24, 28, FontWeight.Bold),
    titleLarge = style(21, 26, FontWeight.Bold),
    titleMedium = style(17, 22, FontWeight.Bold),
    titleSmall = style(15, 20, FontWeight.Bold),
    bodyLarge = style(17, 24, FontWeight.Normal),
    bodyMedium = style(15, 21, FontWeight.Normal),
    bodySmall = style(13, 18, FontWeight.Normal),
    labelLarge = style(16, 20, FontWeight.Bold),
    labelMedium = style(13, 16, FontWeight.Medium),
    labelSmall = style(12, 15, FontWeight.Medium),
)

@Composable
fun OlittTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = type, content = content)
}

/**
 * A marca: o "O" de Olitt como moldura de uma foto, com o morro e o sol.
 * Com [progress] menor que 1, o anel se completa conforme as fotos são guardadas.
 */
@Composable
fun OlittMark(
    modifier: Modifier = Modifier,
    ring: Color = Blue,
    track: Color = MistHigh,
    background: Color = Paper,
    progress: Float = 1f,
) {
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), label = "anel")
    Canvas(modifier) {
        val u = size.minDimension / 60f
        val center = Offset(28f * u, 32f * u)
        val outer = 28f * u
        val hole = 17.5f * u
        val width = outer - hole
        val mid = (outer + hole) / 2
        val box = Size(mid * 2, mid * 2)
        val corner = Offset(center.x - mid, center.y - mid)
        if (shown < 1f) drawArc(track, 0f, 360f, false, corner, box, style = Stroke(width))
        if (shown > 0f) {
            drawArc(ring, -30f, 360f * shown, false, corner, box, style = Stroke(width, cap = if (shown < 1f) StrokeCap.Round else StrokeCap.Butt))
        }
        clipPath(Path().apply { addOval(Rect(center, hole)) }) {
            drawCircle(Peach, 17f * u, Offset(20f * u, 52f * u))
            drawCircle(Coral, 16f * u, Offset(40f * u, 52f * u))
        }
        val sun = Offset(46f * u, 14f * u)
        drawCircle(background, 12f * u, sun)
        drawCircle(Sun, 9f * u, sun)
    }
}

/** Tela com rolagem, título grande e espaçamento padrão. */
@Composable
fun Page(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.headlineLarge)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = Muted)
            }
            content()
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun InfoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Mist).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

class NavItem(val label: String, val icon: Int)

/** Barra de abas: a aba atual vira uma pílula azul com o nome. */
@Composable
fun OlittNavBar(items: List<NavItem>, current: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Paper).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        items.forEachIndexed { i, item ->
            val active = i == current
            val tint = if (active) Color.White else Navy
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) Blue else Paper)
                    .clickable(role = Role.Tab, onClickLabel = item.label) { onSelect(i) }
                    .padding(horizontal = 18.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(painterResource(item.icon), contentDescription = null, tint = tint)
                Text(item.label, style = MaterialTheme.typography.labelLarge, color = tint)
            }
        }
    }
}
