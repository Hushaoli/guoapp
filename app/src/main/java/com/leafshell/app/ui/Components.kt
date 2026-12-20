package com.leafshell.app.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.leafshell.app.data.CoverResolver
import com.leafshell.app.data.HistoryItem
import com.leafshell.app.data.VodItem

@Composable
fun PillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (selected) LeafOlive else LeafPillBg
    val fg = if (selected) Color.White else LeafTextPrimary
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .then(
                if (focused) Modifier.border(2.dp, LeafOlive, RoundedCornerShape(999.dp))
                else Modifier
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

/**
 * Clean search bar matching v45 style WITHOUT the right-hand "历史" button.
 */
@Composable
fun CleanSearchBar(
    placeholder: String = "搜索影视 / 剧集 / 综艺",
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(LeafSurface)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) LeafOlive else LeafDivider,
                shape = RoundedCornerShape(999.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = "搜索",
            tint = LeafTextSecondary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = placeholder,
            color = LeafTextSecondary,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Smart poster image supporting:
 * 1. Valid spider URLs (http/https)
 * 2. Embedded data:image/...;base64, icons (e.g. XYCinema config center / netdisk icons)
 * 3. Built-in public Douban / IMDb cover fallback when spider cover is empty or placeholder
 */
@Composable
fun SmartPosterImage(
    title: String,
    picUrl: String,
    enablePublicCover: Boolean,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    var resolvedUrl by remember(title, picUrl, enablePublicCover) { mutableStateOf(picUrl) }

    LaunchedEffect(title, picUrl, enablePublicCover) {
        if (!CoverResolver.isValidDirectCover(picUrl) && enablePublicCover && title.isNotBlank()) {
            val info = CoverResolver.resolve(title, picUrl, true)
            if (info.posterUrl.isNotBlank()) {
                resolvedUrl = info.posterUrl
            }
        } else {
            resolvedUrl = picUrl
        }
    }

    val trimmed = resolvedUrl.trim()
    if (trimmed.startsWith("data:image/", ignoreCase = true)) {
        val bitmap = remember(trimmed) {
            runCatching {
                val base64Part = trimmed.substringAfter("base64,", "")
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = title,
                contentScale = contentScale,
                modifier = modifier
            )
        } else {
            PosterPlaceholder(modifier)
        }
    } else if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        AsyncImage(
            model = trimmed,
            contentDescription = title,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        PosterPlaceholder(modifier)
    }
}

@Composable
private fun PosterPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(LeafPillBg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Movie,
            contentDescription = null,
            tint = LeafTextSecondary.copy(alpha = 0.5f),
            modifier = Modifier.size(30.dp)
        )
    }
}

/**
 * Poster card matching v45 (1000720425.jpg):
 * Rounded poster + bottom-right olive rating badge or top-left remarks badge + title + subtitle.
 */
@Composable
fun PosterCard(
    item: VodItem,
    enablePublicCover: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (focused) Modifier.border(2.dp, LeafOlive, RoundedCornerShape(10.dp))
                else Modifier
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.70f)
                .clip(RoundedCornerShape(10.dp))
                .background(LeafPillBg)
        ) {
            SmartPosterImage(
                title = item.vodName,
                picUrl = item.vodPic,
                enablePublicCover = enablePublicCover,
                modifier = Modifier.fillMaxSize()
            )
            if (item.rating.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(LeafOlive)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = item.rating,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (item.vodRemarks.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xD9FFFFFF))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = item.vodRemarks,
                        color = LeafTextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.vodName,
            color = LeafTextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val sub = item.subtitle.ifBlank { item.siteName }
        if (sub.isNotBlank()) {
            Text(
                text = sub,
                color = LeafTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Horizontal 16:9 watch history card matching 1000720433.jpg:
 * Top-left source tag, top-right episode "1/1", bottom-right "%", thin progress bar at bottom.
 */
@Composable
fun HistoryCard(
    item: HistoryItem,
    enablePublicCover: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .width(176.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (focused) Modifier.border(2.dp, LeafOlive, RoundedCornerShape(10.dp))
                else Modifier
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(LeafPillBg)
        ) {
            SmartPosterImage(
                title = item.vodName,
                picUrl = item.vodPic,
                enablePublicCover = enablePublicCover,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x55000000), Color.Transparent, Color(0x88000000))
                        )
                    )
            )
            if (item.siteName.isNotBlank()) {
                Text(
                    text = item.siteName,
                    color = Color.White,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                )
            }
            Text(
                text = "${item.episodeIndex + 1}/${item.totalEpisodes.coerceAtLeast(1)}",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 7.dp, vertical = 5.dp)
            )
            Text(
                text = "${item.progressPercent}%",
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 7.dp, bottom = 7.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 3.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x55FFFFFF))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(item.progressFraction)
                        .fillMaxHeight()
                        .background(Color.White)
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = item.vodName,
            color = LeafTextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EmptyShellView(
    title: String,
    subtitle: String,
    actionText: String = "前往配置导入",
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(LeafOliveLight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = LeafOlive,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            color = LeafTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = LeafTextSecondary,
            fontSize = 13.sp
        )
        if (onAction != null) {
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LeafOlive)
            ) {
                Text(actionText, color = Color.White, fontSize = 14.sp)
            }
        }
    }
}
