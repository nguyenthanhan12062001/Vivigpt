package com.nexo.vivigpt.feature.chat.impl

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import com.nexo.vivigpt.core.common.nextRevealBoundary
import kotlinx.coroutines.flow.first

private const val PACE_WINDOW_MS = 140L
private const val MIN_CHARS_PER_SEC = 95L
private const val REVEAL_STEP_MS = 33L

/**
 * Smooths bursty streaming token chunks into steady word-boundary reveals
 * capped around ~30fps. Respects the system animator scale setting and
 * returns the full text immediately when streaming finishes.
 */
@Composable
internal fun rememberPacedResponseText(
    target: String,
    live: Boolean,
    messageKey: Any = Unit,
): String {
    val context = LocalContext.current
    val animationsOn = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
    }

    val latest = rememberUpdatedState(target)
    val revealed = remember(messageKey) { mutableIntStateOf(if (live) 0 else target.length) }

    LaunchedEffect(messageKey, live, animationsOn) {
        if (!live || !animationsOn) {
            revealed.intValue = latest.value.length
            return@LaunchedEffect
        }
        var lastTick = 0L
        fun hasMore(): Boolean {
            val txt = latest.value
            val cur = revealed.intValue.coerceAtMost(txt.length)
            return nextRevealBoundary(txt, cur, cur + 1) > cur
        }
        while (true) {
            snapshotFlow {
                val txt = latest.value
                val cur = revealed.intValue
                if (cur > txt.length) {
                    revealed.intValue = txt.length
                }
                hasMore()
            }.first { it }
            while (hasMore()) {
                withFrameMillis { frameMs ->
                    val elapsed = frameMs - lastTick
                    if (elapsed < REVEAL_STEP_MS) return@withFrameMillis
                    val dt = if (elapsed > REVEAL_STEP_MS * 4) REVEAL_STEP_MS else elapsed
                    lastTick = frameMs
                    val txt = latest.value
                    val cur = revealed.intValue.coerceAtMost(txt.length)
                    val backlog = (txt.length - cur).coerceAtLeast(0)
                    val delta = maxOf(backlog * dt / PACE_WINDOW_MS, MIN_CHARS_PER_SEC * dt / 1000L, 1L).toInt()
                    revealed.intValue = maxOf(cur, nextRevealBoundary(txt, cur, cur + delta))
                }
            }
        }
    }

    if (!live || !animationsOn) return target

    var end = revealed.intValue.coerceAtMost(target.length)
    if (end in 1 until target.length && Character.isHighSurrogate(target[end - 1])) {
        end++
    }
    return target.substring(0, end)
}

/**
 * Prevents a live streaming assistant card from shrinking briefly while
 * half-written Markdown reflows, avoiding vertical chat jitter.
 */
@Composable
internal fun Modifier.keepLiveAnswerHeight(live: Boolean, textLength: Int): Modifier {
    val state = remember { IntArray(2) } // [maxHeight, lastTextLength]
    if (!live || textLength < state[1]) state[0] = 0
    state[1] = textLength
    return layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val h = if (live) maxOf(placeable.height, state[0]).coerceAtMost(constraints.maxHeight) else placeable.height
        if (live) state[0] = h
        layout(placeable.width, h) {
            placeable.placeRelative(0, 0)
        }
    }
}
