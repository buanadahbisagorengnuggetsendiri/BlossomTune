// WrapperStory.kt
//
// Blossom Wrapper as a story: a fullscreen dialog over everything, one
// bento slide per page, swiped or tapped like a Wrapped story. The player
// is deliberately small: HorizontalPager for the swipe, segment bars for
// progress, tap zones for back/forward. The monthly recap's director does
// NOT come along: it drives 2,100 lines of animation off Profile anchors
// (RecapAnchors) and monthly copy, and this route has no anchors. Only the
// window setup (edge-to-edge dialog, no dim, transparent bars) follows the
// RecapStoryHost pattern, and the 350 ms minimum page time before a tap
// moves on.
//
// One share card per slide: the Share/Save buttons always export the slide
// on screen, rendered from the same bento the page shows. The closing
// slide's card is the summary card from round one.

package dev.meowlabs.blossomtune.ui.screens.recap

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.SystemClock
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import dev.meowlabs.blossomtune.LocalPlayerConnection
import dev.meowlabs.blossomtune.R
import dev.meowlabs.blossomtune.ui.theme.BlossomColors
import kotlinx.coroutines.launch
import java.io.File

// A page has been up at least this long before a tap moves the story on
// (same guard as the monthly story's MinPageMillis).
private const val WrapperStoryMinPageMillis = 350L

private enum class WrapperShareState { Idle, Exporting, Ready, Saving, Saved, Failed }

/**
 * The story over everything: a fullscreen dialog, so it covers the nav bar
 * and the mini player like the monthly recap does.
 */
@Composable
fun WrapperStoryDialog(summary: WrapperSummary, onClose: () -> Unit) {
    val playerConnection = LocalPlayerConnection.current
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.run {
                setWindowAnimations(0)
                setDimAmount(0f)
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
                setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
                // without this flag the system paints both bars solid black behind a dialog, whatever
                // their colour is set to; with it (and the translucent flags off) they show the story
                @Suppress("DEPRECATION")
                clearFlags(
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                        WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION,
                )
                addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
                @Suppress("DEPRECATION")
                statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= 28) {
                    attributes = attributes.also {
                        it.layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                if (Build.VERSION.SDK_INT >= 29) isNavigationBarContrastEnforced = false
                // a dialog's window is laid out between the status and navigation bars by default,
                // which left both bars black over the story; this takes it to the screen's edges
                if (Build.VERSION.SDK_INT >= 30) {
                    attributes = attributes.also { it.fitInsetsTypes = 0 }
                } else {
                    addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
                }
                WindowCompat.setDecorFitsSystemWindows(this, false)
                WindowCompat.getInsetsController(this, decorView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }

        // the real queue stops while the story plays, and picks up after
        DisposableEffect(playerConnection) {
            val player = playerConnection?.player
            val wasPlaying = player?.isPlaying == true
            player?.pause()
            onDispose { if (wasPlaying) player?.play() }
        }

        WrapperStoryContent(summary = summary, onClose = onClose)
    }
}

@Composable
private fun WrapperStoryContent(summary: WrapperSummary, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val slides = remember(summary) { buildWrapperSlides(summary) }
    val pagerState = rememberPagerState { slides.size }
    var covers by remember { mutableStateOf(WrapperCovers(null, null)) }
    var shareState by remember { mutableStateOf(WrapperShareState.Idle) }
    var exportedFiles by remember { mutableStateOf(mapOf<WrapperSlide, File>()) }
    var offscreenHost by remember { mutableStateOf<ViewGroup?>(null) }
    var lastNavMillis by remember { mutableLongStateOf(0L) }

    LaunchedEffect(summary) { covers = fetchWrapperCovers(context, summary) }

    val currentSlide = slides[pagerState.currentPage]
    val palette = currentSlide.palette
    val busy = shareState == WrapperShareState.Exporting ||
        shareState == WrapperShareState.Saving

    fun navigateTo(page: Int) {
        if (SystemClock.uptimeMillis() - lastNavMillis < WrapperStoryMinPageMillis) return
        lastNavMillis = SystemClock.uptimeMillis()
        scope.launch { pagerState.animateScrollToPage(page) }
    }

    fun advance() {
        if (pagerState.currentPage < slides.lastIndex) {
            navigateTo(pagerState.currentPage + 1)
        } else {
            onClose()
        }
    }

    fun retreat() {
        if (pagerState.currentPage > 0) navigateTo(pagerState.currentPage - 1)
    }

    suspend fun exportCurrent(): File? {
        val slide = slides[pagerState.currentPage]
        exportedFiles[slide]?.takeIf { it.exists() }?.let { return it }
        val file = offscreenHost?.let { exportWrapperSlideCard(context, it, summary, slide) }
        if (file != null) exportedFiles = exportedFiles + (slide to file)
        return file
    }

    fun onShare() {
        if (busy) return
        shareState = WrapperShareState.Exporting
        scope.launch {
            val file = exportCurrent()
            if (file == null) {
                shareState = WrapperShareState.Failed
            } else {
                shareState = WrapperShareState.Ready
                shareWrapperCard(context, file, summary)
            }
        }
    }

    fun onSave() {
        if (busy) return
        shareState = WrapperShareState.Saving
        scope.launch {
            val file = exportCurrent()
            val saved = file != null && saveWrapperCardToGallery(context, file)
            shareState = if (saved) WrapperShareState.Saved else WrapperShareState.Failed
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BlossomColors.Night),
    ) {
        // invisible host for the offscreen share-card render (SongShare.kt pattern)
        AndroidView(
            factory = { ctx -> FrameLayout(ctx) },
            update = { offscreenHost = it },
            modifier = Modifier.size(1.dp),
        )
        Column(modifier = Modifier.fillMaxSize()) {
            // top bar: segment progress + close, on the current slide's own background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background)
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            ) {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        slides.forEachIndexed { index, _ ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(
                                        if (index <= pagerState.currentPage) palette.ink
                                        else palette.ink.copy(alpha = 0.35f),
                                    ),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.bw_story_close),
                                tint = palette.ink,
                            )
                        }
                    }
                }
            }
            // the story itself: swipe, or tap left to go back, right to go on
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    WrapperSlideBento(
                        slide = slides[page],
                        summary = summary,
                        covers = covers,
                        modifier = Modifier.fillMaxSize(),
                        scrollable = true,
                    )
                }
                // tap zones without killing the swipe: detectTapGestures
                // consumes the down (TapGestureDetector.processTapGesture
                // does awaitFirstDown() then down.consume()), so the pager
                // below never saw a drag start. This waits for the up
                // instead and consumes nothing; waitForUpOrCancellation
                // returns null once another detector (the pager, a vertical
                // scroll) consumes the gesture, so a drag is never mistaken
                // for a tap.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                val up = waitForUpOrCancellation()
                                if (up != null) {
                                    if (up.position.x < size.width * 0.3f) retreat() else advance()
                                }
                            }
                        },
                )
            }
            // this slide's actions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Button(
                    onClick = { onShare() },
                    enabled = !busy,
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
                    onClick = { onSave() },
                    enabled = !busy,
                    border = BorderStroke(1.dp, palette.ink.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.ink),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                ) {
                    Text(
                        text = stringResource(R.string.bw_save_gallery),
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
                        color = palette.ink,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }
    }
}
