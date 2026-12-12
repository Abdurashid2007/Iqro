package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CoverPalette

private data class PalettePair(
    val start: Color,
    val end: Color,
    val accent: Color
)

private fun paletteColors(palette: CoverPalette): PalettePair = when (palette) {
    CoverPalette.ORANGE -> PalettePair(Color(0xFFE05308), Color(0xFF8C2D00), Color(0xFFFFE4D3))
    CoverPalette.EVERGREEN -> PalettePair(Color(0xFF1A4D3E), Color(0xFF0C261E), Color(0xFFF3CA74))
    CoverPalette.EMERALD -> PalettePair(Color(0xFF155D43), Color(0xFF0B3224), Color(0xFFE6BE6B))
    CoverPalette.SAFFRON -> PalettePair(Color(0xFFC5821C), Color(0xFF814E08), Color(0xFFFFF3DC))
    CoverPalette.TERRACOTTA -> PalettePair(Color(0xFFA04332), Color(0xFF5D2116), Color(0xFFFADBC8))
    CoverPalette.NAVY -> PalettePair(Color(0xFF1C3E66), Color(0xFF0E213A), Color(0xFFE3C98C))
    CoverPalette.PLUM -> PalettePair(Color(0xFF58335E), Color(0xFF2F1834), Color(0xFFE9CFA2))
    CoverPalette.WALNUT -> PalettePair(Color(0xFF5D4332), Color(0xFF332218), Color(0xFFE5C185))
}

@Composable
fun BookCoverArt(
    title: String,
    author: String,
    palette: CoverPalette,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val colors = paletteColors(palette)
    Box(
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp))
            .clip(RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(colors.start, colors.end)
                )
            )
    ) {
        // Subtle editorial spine + gold foil geometric border
        Canvas(modifier = Modifier.fillMaxSize()) {
            val spineX = size.width * 0.085f
            drawLine(
                color = Color.Black.copy(alpha = 0.28f),
                start = Offset(spineX, 0f),
                end = Offset(spineX, size.height),
                strokeWidth = 3f
            )
            drawLine(
                color = Color.White.copy(alpha = 0.14f),
                start = Offset(spineX + 3f, 0f),
                end = Offset(spineX + 3f, size.height),
                strokeWidth = 2f
            )
            val inset = size.width * 0.12f
            drawRect(
                color = colors.accent.copy(alpha = 0.35f),
                topLeft = Offset(spineX + inset * 0.45f, size.height * 0.07f),
                size = androidx.compose.ui.geometry.Size(
                    width = size.width - spineX - inset * 0.9f,
                    height = size.height * 0.86f
                ),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (compact) 12.dp else 18.dp,
                    end = if (compact) 8.dp else 14.dp,
                    top = if (compact) 10.dp else 16.dp,
                    bottom = if (compact) 10.dp else 16.dp
                ),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (!compact) {
                Surface(
                    color = colors.accent.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "IQRO NASHRI",
                        color = colors.accent,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else {
                Spacer(Modifier.height(2.dp))
            }

            Column {
                Text(
                    text = title,
                    color = Color(0xFFFAF7F2),
                    style = if (compact) {
                        MaterialTheme.typography.labelMedium
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = if (compact) 2 else 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (!compact) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = author,
                        color = colors.accent,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!compact) {
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(2.dp)
                        .background(colors.accent.copy(alpha = 0.7f))
                )
            }
        }
    }
}
