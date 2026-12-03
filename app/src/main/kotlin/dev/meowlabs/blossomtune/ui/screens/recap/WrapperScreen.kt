// WrapperScreen.kt
//
// Blossom Wrapper: the year's listening as a story. The route loads the
// year's stats once, shows an honest empty state below ten different
// songs, and otherwise opens the story dialog: one bento slide per idea,
// swiped or tapped. Every number comes from RecapRepository.load for the
// year, the same aggregation the Stats screen shows, so the story and the
// share cards can never disagree.
//
// The route itself follows the app theme (BlossomSurface/BlossomInk,
// readable in both modes per PR #13); the story slides are fixed palettes,
// like the share card.

package dev.meowlabs.blossomtune.ui.screens.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import dev.meowlabs.blossomtune.LocalDatabase
import dev.meowlabs.blossomtune.R
import dev.meowlabs.blossomtune.ui.theme.BlossomColors
import dev.meowlabs.blossomtune.ui.theme.BlossomInk
import dev.meowlabs.blossomtune.ui.theme.BlossomSurface
import java.time.LocalDate

@Composable
fun WrapperScreen(navController: NavController) {
    val database = LocalDatabase.current
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    val year = today.year

    var stats by remember { mutableStateOf<ListeningStats?>(null) }
    var genres by remember { mutableStateOf<List<GenreShare>?>(null) }
    var genresLoaded by remember { mutableStateOf(false) }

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
                else -> Unit
            }
        }
        if (summary?.unlocked == true) {
            WrapperStoryDialog(summary = summary, onClose = { navController.navigateUp() })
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
