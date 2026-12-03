// WrapperScreen.kt
//
// Blossom Wrapper: the year's listening as one screen. Minutes first, then
// the top song, the top artists, the top genre, then the Share button. Every
// number comes from RecapRepository.load for the year, the same aggregation
// the Stats screen shows, so the screen and the share card can never
// disagree: the card is rendered from this same WrapperSummary.
//
// The screen follows the app theme (BlossomSurface/BlossomInk, readable in
// both modes per PR #13); only the share card is fixed Deep Rose.

package dev.meowlabs.blossomtune.ui.screens.recap

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import dev.meowlabs.blossomtune.LocalDatabase
import dev.meowlabs.blossomtune.R
import dev.meowlabs.blossomtune.ui.theme.BlossomColors
import dev.meowlabs.blossomtune.ui.theme.BlossomInk
import dev.meowlabs.blossomtune.ui.theme.BlossomSurface
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

private enum class WrapperShareState { Idle, Exporting, Ready, Saving, Saved, Failed }

@Composable
fun WrapperScreen(navController: NavController) {
    val database = LocalDatabase.current
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    val year = today.year
    val scope = rememberCoroutineScope()

    var stats by remember { mutableStateOf<ListeningStats?>(null) }
    var genres by remember { mutableStateOf<List<GenreShare>?>(null) }
    var genresLoaded by remember { mutableStateOf(false) }
    var shareState by remember { mutableStateOf(WrapperShareState.Idle) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var offscreenHost by remember { mutableStateOf<ViewGroup?>(null) }

    LaunchedEffect(year) { stats = RecapRepository.load(database, StatsRange.yearOf(today)) }
    LaunchedEffect(stats) {
        val s = stats ?: return@LaunchedEffect
        genres = RecapGenres.shares(context, s.topArtists)
        genresLoaded = true
    }
    val summary = remember(stats, genres, genresLoaded) {
        stats?.let { buildWrapperSummary(it, genres, today) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BlossomSurface.page),
    ) {
        // invisible host for the offscreen share-card render (SongShare.kt pattern)
        AndroidView(
            factory = { ctx -> FrameLayout(ctx) },
            update = { offscreenHost = it },
            modifier = Modifier.size(1.dp),
        )
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                IconButton(onClick = { navController.navigateUp() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.bw_back),
                        tint = BlossomInk.Primary,
                    )
                }
                Text(
                    text = stringResource(R.string.bw_year_title, year),
                    color = BlossomInk.Primary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            when {
                summary == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = BlossomColors.Blossom)
                    }
                }
                !summary.unlocked -> WrapperEmptyState(summary)
                else -> WrapperContent(
                    summary = summary,
                    shareState = shareState,
                    onShare = {
                        if (shareState == WrapperShareState.Exporting ||
                            shareState == WrapperShareState.Saving
                        ) {
                            return@WrapperContent
                        }
                        shareState = WrapperShareState.Exporting
                        scope.launch {
                            val file = exportedFile
                                ?: offscreenHost?.let { exportWrapperCard(context, it, summary) }
                                    ?.also { exportedFile = it }
                            if (file == null) {
                                shareState = WrapperShareState.Failed
                            } else {
                                shareState = WrapperShareState.Ready
                                shareWrapperCard(context, file, summary)
                            }
                        }
                    },
                    onSave = {
                        if (shareState == WrapperShareState.Exporting ||
                            shareState == WrapperShareState.Saving
                        ) {
                            return@WrapperContent
                        }
                        shareState = WrapperShareState.Saving
                        scope.launch {
                            val file = exportedFile
                                ?: offscreenHost?.let { exportWrapperCard(context, it, summary) }
                                    ?.also { exportedFile = it }
                            val saved = file != null && saveWrapperCardToGallery(context, file)
                            shareState = if (saved) {
                                WrapperShareState.Saved
                            } else {
                                WrapperShareState.Failed
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun WrapperEmptyState(summary: WrapperSummary) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 24.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(BlossomSurface.sheet)
            .padding(20.dp),
    ) {
        Text(
            text = stringResource(R.string.bw_empty_title),
            color = BlossomInk.Primary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.bw_empty_hint, summary.songsNeeded, summary.year),
            color = BlossomInk.Muted,
            fontSize = 15.sp,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(
                R.string.bw_empty_progress,
                summary.songCount,
                WrapperMinSongs,
            ),
            color = BlossomInk.Muted,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun WrapperSectionTitle(text: String) {
    Text(
        text = text,
        color = BlossomInk.Primary,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 22.dp, bottom = 10.dp),
    )
}

@Composable
private fun WrapperContent(
    summary: WrapperSummary,
    shareState: WrapperShareState,
    onShare: () -> Unit,
    onSave: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    ) {
        item(key = "hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(BlossomColors.DeepRose)
                    .padding(20.dp),
            ) {
                Text(
                    text = stringResource(R.string.bw_year_title, summary.year),
                    color = BlossomColors.Petal.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = formatHoursMinutes(summary.totalMinutes * 60_000L),
                    color = BlossomColors.Petal,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = stringResource(
                        R.string.bw_minutes_sub,
                        summary.plays,
                        summary.songCount,
                    ),
                    color = BlossomColors.Petal.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(BlossomColors.Petal.copy(alpha = 0.25f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(summary.yearProgressPercent / 100f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(BlossomColors.Blossom),
                    )
                }
                Text(
                    text = stringResource(
                        R.string.bw_year_progress,
                        summary.yearProgressPercent,
                        summary.year,
                    ),
                    color = BlossomColors.Petal.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        item(key = "songs") {
            WrapperSectionTitle(stringResource(R.string.bw_top_songs))
            Column {
                summary.topSongs.forEachIndexed { index, song ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 6.dp),
                    ) {
                        Text(
                            text = "${index + 1}",
                            color = BlossomInk.Muted,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(24.dp),
                        )
                        AsyncImage(
                            model = song.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(BlossomSurface.row),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                color = BlossomInk.Primary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.artistName,
                                color = BlossomInk.Muted,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = stringResource(R.string.bw_plays_count, song.plays),
                            color = BlossomInk.Muted,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        item(key = "artists") {
            WrapperSectionTitle(stringResource(R.string.bw_top_artists))
            Column {
                summary.topArtists.forEach { artist ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(BlossomSurface.row),
                            contentAlignment = Alignment.Center,
                        ) {
                            val url = artist.thumbnailUrl
                            if (url != null) {
                                AsyncImage(
                                    model = url,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_blossomtune_mark),
                                    contentDescription = null,
                                    tint = BlossomInk.Muted,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artist.name,
                                color = BlossomInk.Primary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatHoursMinutes(artist.playTimeMs),
                                color = BlossomInk.Muted,
                                fontSize = 13.sp,
                            )
                        }
                        Text(
                            text = stringResource(R.string.bw_plays_count, artist.plays),
                            color = BlossomInk.Muted,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        summary.topGenre?.let { genre ->
            item(key = "genre") {
                WrapperSectionTitle(stringResource(R.string.bw_top_genre))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = genre.name,
                        color = BlossomInk.Primary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            R.string.bw_genre_share,
                            (genre.fraction * 100f).roundToInt(),
                        ),
                        color = BlossomInk.Muted,
                        fontSize = 13.sp,
                    )
                }
            }
        }
        item(key = "share") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
            ) {
                Button(
                    onClick = onShare,
                    enabled = shareState != WrapperShareState.Exporting &&
                        shareState != WrapperShareState.Saving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BlossomColors.DeepRose,
                        contentColor = BlossomColors.Petal,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                ) {
                    Text(
                        text = stringResource(R.string.bw_share),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onSave,
                    enabled = shareState != WrapperShareState.Exporting &&
                        shareState != WrapperShareState.Saving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                ) {
                    Text(
                        text = stringResource(R.string.bw_save_gallery),
                        color = BlossomInk.Primary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val status = when (shareState) {
                    WrapperShareState.Saved -> stringResource(R.string.bw_saved_gallery)
                    WrapperShareState.Failed -> stringResource(R.string.bw_share_failed)
                    WrapperShareState.Exporting,
                    WrapperShareState.Saving,
                    -> stringResource(R.string.bw_exporting)
                    else -> null
                }
                if (status != null) {
                    Text(
                        text = status,
                        color = BlossomInk.Muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
    }
}

/** Profile entry: the Wrapper card below ListeningTimeCard. */
@Composable
internal fun WrapperEntryCard(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(BlossomSurface.sheet)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_blossomtune_mark),
            contentDescription = null,
            tint = BlossomInk.Primary,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.bw_title),
                color = BlossomInk.Primary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.bw_entry_hint),
                color = BlossomInk.Muted,
                fontSize = 13.sp,
            )
        }
        Text(
            text = ">",
            color = BlossomInk.Muted,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
