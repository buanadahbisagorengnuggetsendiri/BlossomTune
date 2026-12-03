// WrapperSlideBentos.kt
//
// The bento of one Wrapper slide, drawn the same way on screen and on the
// share card: the story page fills the screen with it, the export renders
// it into a 360x640 dp frame. One composable, two hosts, so the card can
// never drift from the slide.
//
// Covers arrive as plain Bitmaps, fetched up front (PillLook pattern): the
// offscreen frame has no network clock to wait on, so AsyncImage would draw
// the fallback there. On screen the same bitmaps are fetched once when the
// story opens. When a cover can't be fetched the sakura mark takes its
// place, never a blank hole.

package dev.meowlabs.blossomtune.ui.screens.recap

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import dev.meowlabs.blossomtune.R
import dev.meowlabs.blossomtune.ui.theme.BlossomColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Pre-fetched hero art for the slides that carry a picture. Null = fallback mark. */
data class WrapperCovers(val songCover: Bitmap?, val artistImage: Bitmap?)

/**
 * Fetch the covers the story needs (top song + top artist), best effort.
 * Pass a slide to fetch only what that slide shows; null fetches both,
 * for the on-screen story, which pages through all of them.
 */
suspend fun fetchWrapperCovers(
    context: Context,
    summary: WrapperSummary,
    slide: WrapperSlide? = null,
): WrapperCovers = withContext(Dispatchers.IO) {
    suspend fun fetch(url: String?): Bitmap? {
        if (url == null) return null
        return runCatching {
            val request = ImageRequest.Builder(context)
                .data(url)
                .size(540)
                .allowHardware(false)
                .build()
            context.imageLoader.execute(request).image?.toBitmap()
        }.getOrNull()
    }
    val wantSong = slide == null ||
        slide == WrapperSlide.TopSongs || slide == WrapperSlide.Closing
    val wantArtist = slide == null || slide == WrapperSlide.TopArtists
    WrapperCovers(
        songCover = if (wantSong) fetch(summary.topSong?.thumbnailUrl) else null,
        artistImage = if (wantArtist) fetch(summary.topArtist?.thumbnailUrl) else null,
    )
}

/**
 * One slide's bento, at whatever size the host gives it: the story page
 * fills the screen, the share card is a fixed 360x640 dp frame. Same tiles,
 * same order, same palette, same numbers.
 */
@Composable
fun WrapperSlideBento(
    slide: WrapperSlide,
    summary: WrapperSummary,
    covers: WrapperCovers,
    modifier: Modifier = Modifier,
    // on screen the page is short: tiles size to their content (see
    // bentoWeight) and the Column scrolls when the bento is taller than
    // the page. The export keeps the weighted fill in its fixed 360x640
    // dp frame, where the content already fits.
    scrollable: Boolean = false,
) {
    val palette = slide.palette
    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .background(palette.background)
            .then(if (scrollable) Modifier.verticalScroll(scrollState) else Modifier)
            .padding(20.dp),
    ) {
        when (slide) {
            WrapperSlide.Minutes -> MinutesBento(summary, palette, scrollable)
            WrapperSlide.TopSongs -> TopSongsBento(summary, covers, palette, scrollable)
            WrapperSlide.TopArtists -> TopArtistsBento(summary, covers, palette, scrollable)
            WrapperSlide.Genre -> GenreBento(summary, palette, scrollable)
            WrapperSlide.Closing -> ClosingBento(summary, palette, scrollable)
        }
    }
}

/**
 * A tile's share of the Column height. On screen the page is short and the
 * Column scrolls, so a tile must size to its content: measured, a scrollable
 * Column does NOT disregard weights here (the same hero tile is ~330 dp in
 * the 640 dp export frame and ~175 dp on the 370 dp page), so a weight caps
 * the tile below its content and clips the last rows. In the export frame
 * the tiles keep their weights, so the card still fills the 9:16 frame.
 */
private fun ColumnScope.bentoWeight(weight: Float, scrollable: Boolean): Modifier =
    if (scrollable) Modifier else Modifier.weight(weight)

@Composable
private fun BentoEyebrow(text: String, palette: WrapperSlidePalette) {
    Text(
        text = text.uppercase(),
        color = palette.subInk,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 2.sp,
    )
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    palette: WrapperSlidePalette,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(palette.tile)
            .padding(16.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = value,
            color = palette.tileInk,
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
        Text(
            text = label,
            color = palette.tileSubInk,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
        )
    }
}

@Composable
private fun CoverArt(
    bitmap: Bitmap?,
    palette: WrapperSlidePalette,
    size: Int,
    circle: Boolean,
) {
    val shape = if (circle) CircleShape else RoundedCornerShape(16.dp)
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size.dp)
                .clip(shape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(shape)
                .background(palette.tileSubInk.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_blossomtune_mark),
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(56.dp),
            )
        }
    }
}

@Composable
private fun ColumnScope.MinutesBento(
    summary: WrapperSummary,
    palette: WrapperSlidePalette,
    scrollable: Boolean,
) {
    BentoEyebrow(stringResource(R.string.bw_your_year_in_music, summary.year), palette)
    Spacer(Modifier.height(12.dp))
    Column(
        modifier = bentoWeight(1.3f, scrollable)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(palette.tile)
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = formatGrouped(summary.totalMinutes),
            color = palette.tileInk,
            fontSize = 64.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 64.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(R.string.bw_card_minutes).uppercase(),
            color = palette.tileSubInk,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
        )
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(palette.tileInk.copy(alpha = 0.25f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((summary.yearProgressPercent / 100f).coerceIn(0f, 1f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.bw_year_progress, summary.yearProgressPercent, summary.year),
            color = palette.tileSubInk,
            fontSize = 13.sp,
        )
    }
    Spacer(Modifier.height(12.dp))
    Row(
        modifier = bentoWeight(0.9f, scrollable)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatTile(
            value = formatGrouped(summary.plays.toLong()),
            label = stringResource(R.string.bw_bento_plays),
            palette = palette,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile(
            value = formatGrouped(summary.songCount.toLong()),
            label = stringResource(R.string.bw_bento_songs),
            palette = palette,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile(
            value = formatGrouped(summary.artistCount.toLong()),
            label = stringResource(R.string.bw_bento_artists),
            palette = palette,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun ColumnScope.TopSongsBento(
    summary: WrapperSummary,
    covers: WrapperCovers,
    palette: WrapperSlidePalette,
    scrollable: Boolean,
) {
    BentoEyebrow(stringResource(R.string.bw_top_songs), palette)
    Spacer(Modifier.height(12.dp))
    val top = summary.topSong
    if (top != null) {
        Row(
            modifier = bentoWeight(1.3f, scrollable)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.tile)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(bitmap = covers.songCover, palette = palette, size = 120, circle = false)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "#1",
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                )
                Text(
                    text = top.title,
                    color = palette.tileInk,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = top.artistName,
                    color = palette.tileSubInk,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.bw_plays_count, top.plays),
                    color = palette.tileSubInk,
                    fontSize = 13.sp,
                )
            }
        }
    }
    if (summary.topSongs.size > 1) {
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = bentoWeight(1f, scrollable)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.tile)
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            summary.topSongs.drop(1).forEachIndexed { index, song ->
                if (index > 0) Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${index + 2}",
                        color = palette.accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            color = palette.tileInk,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = song.artistName,
                            color = palette.tileSubInk,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = stringResource(R.string.bw_plays_count, song.plays),
                        color = palette.tileSubInk,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.TopArtistsBento(
    summary: WrapperSummary,
    covers: WrapperCovers,
    palette: WrapperSlidePalette,
    scrollable: Boolean,
) {
    BentoEyebrow(stringResource(R.string.bw_top_artists), palette)
    Spacer(Modifier.height(12.dp))
    val top = summary.topArtist
    if (top != null) {
        Row(
            modifier = bentoWeight(1.3f, scrollable)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.tile)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(bitmap = covers.artistImage, palette = palette, size = 120, circle = true)
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "#1",
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                )
                Text(
                    text = top.name,
                    color = palette.tileInk,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatHoursMinutes(top.playTimeMs),
                    color = palette.tileSubInk,
                    fontSize = 15.sp,
                )
                Text(
                    text = stringResource(R.string.bw_plays_count, top.plays),
                    color = palette.tileSubInk,
                    fontSize = 13.sp,
                )
            }
        }
    }
    if (summary.topArtists.size > 1) {
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = bentoWeight(1f, scrollable)
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.tile)
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            summary.topArtists.drop(1).forEachIndexed { index, artist ->
                if (index > 0) Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${index + 2}",
                        color = palette.accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artist.name,
                            color = palette.tileInk,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formatHoursMinutes(artist.playTimeMs),
                            color = palette.tileSubInk,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = stringResource(R.string.bw_plays_count, artist.plays),
                        color = palette.tileSubInk,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.GenreBento(summary: WrapperSummary, palette: WrapperSlidePalette, scrollable: Boolean) {
    val genre = summary.topGenre ?: return
    BentoEyebrow(stringResource(R.string.bw_top_genre), palette)
    Spacer(Modifier.height(12.dp))
    val sharePct = (genre.fraction * 100f).roundToInt()
    Column(
        modifier = bentoWeight(1.3f, scrollable)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(palette.tile)
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = genre.name,
            color = palette.tileInk,
            fontSize = 40.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 40.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.bw_genre_share, sharePct),
            color = palette.tileSubInk,
            fontSize = 15.sp,
        )
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(palette.tileInk.copy(alpha = 0.25f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(genre.fraction.coerceIn(0f, 1f))
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(palette.accent),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(
        modifier = bentoWeight(0.9f, scrollable)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(22.dp))
                .background(palette.tile)
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = formatHoursMinutes(genre.playTimeMs),
                color = palette.tileInk,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.bw_bento_time),
                color = palette.tileSubInk,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
        }
        summary.topGenres.drop(1).forEach { other ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.tile)
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = other.name,
                    color = palette.tileInk,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.bw_genre_share,
                        (other.fraction * 100f).roundToInt(),
                    ),
                    color = palette.tileSubInk,
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.ClosingBento(summary: WrapperSummary, palette: WrapperSlidePalette, scrollable: Boolean) {
    BentoEyebrow(stringResource(R.string.bw_year_title, summary.year), palette)
    Spacer(Modifier.height(12.dp))
    Column(
        modifier = bentoWeight(1.5f, scrollable)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(palette.tile)
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(R.string.bw_bento_thanks),
            color = palette.tileInk,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 32.sp,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "${formatGrouped(summary.totalMinutes)} " +
                stringResource(R.string.bw_card_minutes),
            color = palette.tileInk,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        summary.topSong?.let { top ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.bw_card_top_song),
                color = palette.tileSubInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
            Text(
                text = "${top.title} · ${top.artistName}",
                color = palette.tileInk,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        summary.topArtist?.let { top ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.bw_card_top_artist),
                color = palette.tileSubInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
            Text(
                text = "${top.name} · ${formatHoursMinutes(top.playTimeMs)}",
                color = palette.tileInk,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(
        modifier = bentoWeight(0.6f, scrollable)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(palette.tile)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_blossomtune_mark),
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.bw_card_footer),
            color = palette.tileInk,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = "${summary.year}",
            color = palette.tileSubInk,
            fontSize = 14.sp,
        )
    }
}
