package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ai.BookImageUtils
import com.example.data.CoverPalette
import com.example.ui.theme.IqroCreamBackground
import com.example.ui.theme.IqroGraphiteBlack
import com.example.ui.theme.IqroOrangePrimary
import com.example.ui.theme.IqroOrangeTint

@Composable
fun BookCoverArt(
    title: String,
    author: String,
    palette: CoverPalette,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    imageUrl: String = "",
    publisher: String = "",
    categoryLabel: String = ""
) {
    val coverShape = RoundedCornerShape(
        topStart = 6.dp,
        bottomStart = 6.dp,
        topEnd = 12.dp,
        bottomEnd = 12.dp
    )
    var imageFailed by remember(imageUrl) { mutableStateOf(false) }

    val decodedModel = remember(imageUrl) { BookImageUtils.decodeImageModel(imageUrl) }

    if (decodedModel != null && !imageFailed) {
        Box(
            modifier = modifier
                .shadow(3.dp, coverShape)
                .clip(coverShape)
                .background(IqroCreamBackground)
                .border(BorderStroke(1.dp, Color(0xFFE4E0D5)), coverShape)
        ) {
            AsyncImage(
                model = decodedModel,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    val badgeText = publisher.trim().ifBlank {
        categoryLabel.trim().ifBlank { "Kitob" }
    }

    Box(
        modifier = modifier
            .shadow(3.dp, coverShape)
            .clip(coverShape)
            .background(IqroCreamBackground)
            .border(BorderStroke(1.dp, Color(0xFFE4E0D5)), coverShape)
    ) {
        // Left spine accent bar in brand orange
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(if (compact) 4.dp else 6.dp)
                .fillMaxHeight()
                .background(IqroOrangePrimary)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (compact) 10.dp else 14.dp,
                    end = if (compact) 8.dp else 12.dp,
                    top = if (compact) 8.dp else 12.dp,
                    bottom = if (compact) 8.dp else 12.dp
                ),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (!compact) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = IqroOrangeTint,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MenuBook,
                                contentDescription = null,
                                tint = IqroOrangePrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Surface(
                        color = IqroOrangeTint,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = badgeText,
                            color = IqroOrangePrimary,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            } else {
                Surface(
                    color = IqroOrangeTint,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MenuBook,
                            contentDescription = null,
                            tint = IqroOrangePrimary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    color = IqroGraphiteBlack,
                    style = if (compact) {
                        MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            hyphens = Hyphens.None,
                            lineBreak = LineBreak.Simple
                        )
                    } else {
                        MaterialTheme.typography.titleSmall.copy(
                            fontSize = 13.5.sp,
                            lineHeight = 17.sp,
                            hyphens = Hyphens.None,
                            lineBreak = LineBreak.Simple
                        )
                    },
                    fontWeight = FontWeight.Bold,
                    softWrap = true,
                    maxLines = if (compact) 3 else 4,
                    overflow = TextOverflow.Ellipsis
                )
                if (!compact && author.isNotBlank()) {
                    Text(
                        text = author,
                        color = Color(0xFF5A5854),
                        style = MaterialTheme.typography.labelSmall.copy(
                            hyphens = Hyphens.None,
                            lineBreak = LineBreak.Simple
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!compact) {
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(IqroOrangePrimary.copy(alpha = 0.85f))
                )
            }
        }
    }
}
