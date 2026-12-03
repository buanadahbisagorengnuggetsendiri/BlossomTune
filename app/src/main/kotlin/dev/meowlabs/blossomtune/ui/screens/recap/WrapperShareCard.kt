// WrapperShareCard.kt
//
// The Blossom Wrapper share card: one fixed-palette 360x640 dp card, rendered
// offscreen to a 1080x1920 PNG with the same OffscreenFrames the song share
// cards use. The palette never follows the system theme, so the card looks
// the same wherever it is shared, and every text pair is locked by contrast
// tests: Petal on Deep Rose 6.2:1, White on Deep Rose 7.2:1, Blossom on
// Deep Rose 3.1:1 for the giant minutes only.
//
// The top-song cover is fetched up front through coil (the PillLook pattern)
// and drawn as a plain bitmap: the offscreen frame has no network clock to
// wait on, so AsyncImage would draw the fallback there. When the cover can't
// be fetched the sakura mark takes its place, never a blank hole.
//
// Instagram story direct share is NOT wired: meta_app_id is empty in this
// FOSS build, and without it the story intent falls back to a plain share
// (ShareTargets.kt). The Android chooser is the share path, Instagram
// included, and saving to the gallery always works.

package dev.meowlabs.blossomtune.ui.screens.recap

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import dev.meowlabs.blossomtune.R
import dev.meowlabs.blossomtune.ui.player.share.song.export.OffscreenFrames
import dev.meowlabs.blossomtune.ui.theme.BlossomColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private const val WrapperCardWidthDp = 360
private const val WrapperCardHeightDp = 640
private const val WrapperExportWidthPx = 1080
private const val WrapperExportHeightPx = 1920
private const val WrapperWarmUpFrames = 3

/** The way Wrapped cards print a number: 18.720, not 18720. */
internal fun formatGrouped(value: Long): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID")).format(value)

@Composable
internal fun WrapperShareCard(
    summary: WrapperSummary,
    coverArt: Bitmap?,
) {
    val petal = BlossomColors.Petal
    val petalDim = petal.copy(alpha = 0.85f)
    val petalFaint = petal.copy(alpha = 0.7f)
    Column(
        modifier = Modifier
            .size(WrapperCardWidthDp.dp, WrapperCardHeightDp.dp)
            .background(BlossomColors.DeepRose)
            .padding(horizontal = 28.dp, vertical = 32.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_blossomtune_mark),
                contentDescription = null,
                tint = petal,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.bw_year_title, summary.year),
                color = petalDim,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
        }
        Spacer(Modifier.height(26.dp))
        Text(
            text = formatGrouped(summary.totalMinutes),
            color = BlossomColors.Blossom,
            fontSize = 88.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 88.sp,
        )
        Text(
            text = stringResource(R.string.bw_card_minutes),
            color = petal,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(
                R.string.bw_card_counts,
                summary.plays,
                summary.songCount,
                summary.artistCount,
            ),
            color = petalDim,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(26.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(petal.copy(alpha = 0.25f)),
        )
        Spacer(Modifier.height(22.dp))
        summary.topSong?.let { top ->
            Text(
                text = stringResource(R.string.bw_card_top_song),
                color = petalFaint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (coverArt != null) {
                    Image(
                        bitmap = coverArt.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(petal.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_blossomtune_mark),
                            contentDescription = null,
                            tint = petal,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = top.title,
                        color = petal,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = top.artistName,
                        color = petalDim,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.bw_plays_count, top.plays),
                        color = petalFaint,
                        fontSize = 13.sp,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        summary.topArtist?.let { top ->
            Text(
                text = stringResource(R.string.bw_card_top_artist),
                color = petalFaint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = top.name,
                color = petal,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatHoursMinutes(top.playTimeMs),
                color = petalDim,
                fontSize = 15.sp,
            )
            Spacer(Modifier.height(20.dp))
        }
        summary.topGenre?.let { genre ->
            Text(
                text = stringResource(R.string.bw_card_top_genre),
                color = petalFaint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = genre.name,
                color = petal,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.bw_genre_share,
                    (genre.fraction * 100f).roundToInt(),
                ),
                color = petalDim,
                fontSize = 15.sp,
            )
            Spacer(Modifier.height(20.dp))
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.bw_card_footer),
                color = petal,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "${summary.year}",
                color = petalDim,
                fontSize = 14.sp,
            )
        }
    }
}

/** Open the Android share sheet for the exported card. */
internal fun shareWrapperCard(context: Context, file: File, summary: WrapperSummary) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
    val caption = context.getString(
        R.string.bw_caption,
        summary.year,
        summary.totalMinutes,
        summary.topSong?.title.orEmpty(),
    )
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, caption)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.bw_share_chooser))
    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
}

/** Save the card to Pictures/BlossomTune; false below Android 10 or on failure. */
internal suspend fun saveWrapperCardToGallery(context: Context, file: File): Boolean =
    withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext false
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/BlossomTune",
                )
            }
            val uri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values,
            ) ?: return@runCatching false
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } != null
        }.getOrDefault(false)
    }

/** The slide's share card: the same bento the story page shows, in a 360x640 dp frame. */
@Composable
internal fun WrapperSlideCard(
    slide: WrapperSlide,
    summary: WrapperSummary,
    covers: WrapperCovers,
) {
    Box(
        modifier = Modifier.size(WrapperCardWidthDp.dp, WrapperCardHeightDp.dp),
    ) {
        WrapperSlideBento(
            slide = slide,
            summary = summary,
            covers = covers,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Render one slide's card to a 1080x1920 PNG in the cache dir, ready to
 * share. Null when it fails. The closing slide's card is the summary card
 * from round one, same file name as before.
 */
internal suspend fun exportWrapperSlideCard(
    context: Context,
    host: ViewGroup,
    summary: WrapperSummary,
    slide: WrapperSlide,
): File? = withContext(Dispatchers.Main) {
    val covers = withContext(Dispatchers.IO) { fetchWrapperCovers(context, summary, slide) }
    val name = if (slide == WrapperSlide.Closing) {
        "blossom-wrapper-${summary.year}.png"
    } else {
        "blossom-wrapper-${summary.year}-${slide.key}.png"
    }
    val file = File(File(context.cacheDir, "wrapper_share"), name)
    val frames = OffscreenFrames(host, WrapperExportWidthPx, WrapperExportHeightPx) {
        CompositionLocalProvider(LocalDensity provides Density(3f, fontScale = 1f)) {
            if (slide == WrapperSlide.Closing) {
                WrapperShareCard(summary = summary, coverArt = covers.songCover)
            } else {
                WrapperSlideCard(slide = slide, summary = summary, covers = covers)
            }
        }
    }
    try {
        frames.warmUp(WrapperWarmUpFrames)
        val frame = frames.capture()
        val bitmap = Bitmap.createBitmap(frame.bitmap, 0, 0, frame.width, frame.height)
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (frame.bitmap !== bitmap) frame.bitmap.recycle()
            bitmap.recycle()
        }
        file
    } catch (_: Exception) {
        null
    } finally {
        frames.release()
    }
}
