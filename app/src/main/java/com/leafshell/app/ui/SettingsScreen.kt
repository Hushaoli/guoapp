package com.leafshell.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leafshell.app.data.*

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdateSettings: (AppSettings) -> Unit,
    onClearWatchHistory: () -> Unit,
    onClearSearchHistory: () -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LeafBg),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "设置",
                color = LeafTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Player kernel & decode preferences
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LeafSurface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("播放器默认设置", color = LeafTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

                SettingOptionRow("默认内核") {
                    PlayerKernel.entries.forEach { k ->
                        PillChip(
                            text = k.label,
                            selected = settings.defaultKernel == k,
                            onClick = { onUpdateSettings(settings.copy(defaultKernel = k)) }
                        )
                    }
                }

                SettingOptionRow("默认解码") {
                    DecodeMode.entries.forEach { d ->
                        PillChip(
                            text = d.label,
                            selected = settings.defaultDecode == d,
                            onClick = { onUpdateSettings(settings.copy(defaultDecode = d)) }
                        )
                    }
                }

                SettingOptionRow("默认画面") {
                    VideoScaleMode.entries.forEach { s ->
                        PillChip(
                            text = s.label,
                            selected = settings.defaultScale == s,
                            onClick = { onUpdateSettings(settings.copy(defaultScale = s)) }
                        )
                    }
                }
            }
        }

        // Cover resolver switch
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LeafSurface)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("内置公用 IMDb / 豆瓣封面补全", color = LeafTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "保留源站有效封面与 Base64 图标，仅在缺失或占位图时自动补全高清海报",
                        color = LeafTextSecondary,
                        fontSize = 12.sp
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = settings.enablePublicCover,
                    onCheckedChange = { onUpdateSettings(settings.copy(enablePublicCover = it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LeafSurface,
                        checkedTrackColor = LeafOlive
                    )
                )
            }
        }

        // Data management
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LeafSurface)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("记录清理", color = LeafTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            onClearWatchHistory()
                            Toast.makeText(context, "已清空观看历史", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("清空观看历史", color = LeafTextPrimary, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onClearSearchHistory()
                            Toast.makeText(context, "已清空搜索记录", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("清空搜索记录", color = LeafTextPrimary, fontSize = 13.sp)
                    }
                }
            }
        }

        // Version info
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(LeafSurface)
                    .padding(14.dp)
            ) {
                Text("关于 影视", color = LeafTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "v1.0.0 · 手机/TV 双端自适应 · ExoPlayer + MPV 双内核 · 兼容 XY / PG / ZX JAR",
                    color = LeafTextSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun SettingOptionRow(
    label: String,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = LeafTextSecondary, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}
