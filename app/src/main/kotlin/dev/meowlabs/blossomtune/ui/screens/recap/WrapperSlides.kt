// WrapperSlides.kt
//
// Blossom Wrapper as a story: one slide per idea, swiped like a Wrapped
// story, each slide a bento of tiles. The list is pure data, so it stays
// testable on the JVM: which slides exist depends only on what the year's
// history actually holds. A slide with no data behind it does not exist;
// it is never shown empty.
//
// Slide backgrounds are fixed per slide (they never follow the system
// theme, so the on-screen slide and its share card are the same picture):
// Minutes and Closing on Deep Rose, Top songs on Petal, Top artists on
// Night, Genre on Blush. Every text pair is locked by PaletteContrastTest:
// Petal on Deep Rose 6.2:1, Ink on Petal 15:1, Petal on Night 16.6:1,
// Ink on Blush 11.1:1. Rose #C84870 is NOT used as a text background:
// Theme.kt flags it as failing AA (Petal on Rose is 3.9:1).

package dev.meowlabs.blossomtune.ui.screens.recap

import androidx.compose.ui.graphics.Color
import dev.meowlabs.blossomtune.ui.theme.BlossomColors

/** One page of the Wrapper story. */
sealed interface WrapperSlide {
    /** Stable key: the slide's share-file suffix and pager key. */
    val key: String

    object Minutes : WrapperSlide {
        override val key = "minutes"
    }

    object TopSongs : WrapperSlide {
        override val key = "songs"
    }

    object TopArtists : WrapperSlide {
        override val key = "artists"
    }

    object Genre : WrapperSlide {
        override val key = "genre"
    }

    object Closing : WrapperSlide {
        override val key = "closing"
    }
}

/** The fixed palette a slide paints with: background, main text, tile fill, tile text. */
data class WrapperSlidePalette(
    val background: Color,
    val ink: Color,
    val subInk: Color,
    val tile: Color,
    val tileInk: Color,
    val tileSubInk: Color,
    val accent: Color,
)

/** Every slide's palette. */
val WrapperSlide.palette: WrapperSlidePalette
    get() = when (this) {
        WrapperSlide.Minutes -> WrapperSlidePalette(
            background = BlossomColors.DeepRose,
            ink = BlossomColors.Petal,
            subInk = BlossomColors.Petal.copy(alpha = 0.85f),
            tile = BlossomColors.BlossomContainer,
            tileInk = BlossomColors.Petal,
            tileSubInk = BlossomColors.Petal.copy(alpha = 0.7f),
            accent = BlossomColors.Blossom,
        )
        WrapperSlide.TopSongs -> WrapperSlidePalette(
            background = BlossomColors.Petal,
            ink = BlossomColors.Ink,
            subInk = BlossomColors.Ink.copy(alpha = 0.65f),
            tile = BlossomColors.White,
            tileInk = BlossomColors.Ink,
            tileSubInk = BlossomColors.Ink.copy(alpha = 0.65f),
            accent = BlossomColors.DeepRose,
        )
        WrapperSlide.TopArtists -> WrapperSlidePalette(
            background = BlossomColors.Night,
            ink = BlossomColors.Petal,
            subInk = BlossomColors.Petal.copy(alpha = 0.85f),
            tile = BlossomColors.NightCard,
            tileInk = BlossomColors.OnNightCard,
            tileSubInk = BlossomColors.OnNightCard.copy(alpha = 0.7f),
            accent = BlossomColors.Blossom,
        )
        WrapperSlide.Genre -> WrapperSlidePalette(
            background = BlossomColors.Blush,
            ink = BlossomColors.Ink,
            subInk = BlossomColors.Ink.copy(alpha = 0.65f),
            tile = BlossomColors.White,
            tileInk = BlossomColors.Ink,
            tileSubInk = BlossomColors.Ink.copy(alpha = 0.65f),
            accent = BlossomColors.DeepRose,
        )
        WrapperSlide.Closing -> WrapperSlidePalette(
            background = BlossomColors.DeepRose,
            ink = BlossomColors.Petal,
            subInk = BlossomColors.Petal.copy(alpha = 0.85f),
            tile = BlossomColors.BlossomContainer,
            tileInk = BlossomColors.Petal,
            tileSubInk = BlossomColors.Petal.copy(alpha = 0.7f),
            accent = BlossomColors.Blossom,
        )
    }

/**
 * The story's page list, in order. Minutes first, Closing last; a middle
 * slide only exists when its data exists: no top songs, no songs slide;
 * no nameable genre, no genre slide. Never an empty slide.
 */
fun buildWrapperSlides(summary: WrapperSummary): List<WrapperSlide> = buildList {
    add(WrapperSlide.Minutes)
    if (summary.topSongs.isNotEmpty()) add(WrapperSlide.TopSongs)
    if (summary.topArtists.isNotEmpty()) add(WrapperSlide.TopArtists)
    if (summary.topGenre != null) add(WrapperSlide.Genre)
    add(WrapperSlide.Closing)
}
