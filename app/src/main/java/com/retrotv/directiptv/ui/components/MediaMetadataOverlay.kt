package com.retrotv.directiptv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.retrotv.directiptv.i18n.LocalAppStrings
import com.retrotv.directiptv.model.MediaTrackMetadata
import com.retrotv.directiptv.ui.theme.RetroColors
import com.retrotv.directiptv.ui.theme.directvRaisedBevel

/**
 * Bottom-left translucent late-90s DIRECTV metadata overlay displaying
 * song title, artist/author, and album for MP3 or other streams carrying metadata.
 */
@Composable
fun MediaMetadataOverlay(
    metadata: MediaTrackMetadata,
    modifier: Modifier = Modifier,
) {
    if (!metadata.hasDisplayableInfo()) return
    val strings = LocalAppStrings.current

    Column(
        modifier = modifier
            .padding(start = 36.dp, bottom = 28.dp)
            .widthIn(min = 320.dp, max = 560.dp)
            .background(RetroColors.BannerSurface)
            .directvRaisedBevel(thickness = 2.dp)
            .padding(3.dp),
    ) {
        // Compact Navy Header Bar
        Row(
            modifier = Modifier
                .background(RetroColors.DirectvNavy)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "♪  ${strings.metadataNowPlayingHeader}",
                color = RetroColors.FocusGoldBright,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (!metadata.title.isNullOrBlank()) {
                MetadataLineRow(
                    label = strings.metadataSongLabel,
                    value = metadata.title,
                    emphasize = true,
                )
            }
            if (!metadata.artist.isNullOrBlank()) {
                if (!metadata.title.isNullOrBlank()) Spacer(modifier = Modifier.height(3.dp))
                MetadataLineRow(
                    label = strings.metadataArtistLabel,
                    value = metadata.artist,
                )
            }
            if (!metadata.album.isNullOrBlank()) {
                if (!metadata.title.isNullOrBlank() || !metadata.artist.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                }
                MetadataLineRow(
                    label = strings.metadataAlbumLabel,
                    value = metadata.album,
                )
            }
        }
    }
}

@Composable
private fun MetadataLineRow(
    label: String,
    value: String,
    emphasize: Boolean = false,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "$label:",
            color = RetroColors.DirectvNavyDark,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = value,
            color = RetroColors.TextBlack,
            fontSize = if (emphasize) 16.sp else 14.sp,
            fontWeight = if (emphasize) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
