package com.pokemetrics.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ThumbHeight = 44.dp
private val ThumbTouch = 28.dp

/**
 * Una barra para ir rápido por una lista larga: sale al desplazarse (y se va
 * sola al parar); arrastrarla lleva a cualquier punto, y mientras se arrastra,
 * una bombolla dice dónde estás ([label] del elemento de ese punto: la letra,
 * el número o el valor por el que se ordena). Solo la barra recibe toques:
 * escondida, no estorba a la lista.
 */
@Composable
fun FastScroller(
    state: LazyListState,
    count: Int,
    label: (Int) -> String,
    modifier: Modifier = Modifier,
) {
    if (count < 40) return
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val currentLabel by rememberUpdatedState(label)

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var target by remember { mutableIntStateOf(0) }
    val active by remember { derivedStateOf { dragging || state.isScrollInProgress } }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active) {
            shown = true
        } else {
            delay(1500)
            shown = false
        }
    }
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(220), label = "fastScroller")
    val scrollFraction by remember(count) {
        derivedStateOf {
            val visible = state.layoutInfo.visibleItemsInfo.size
            val maxFirst = (count - visible).coerceAtLeast(1)
            (state.firstVisibleItemIndex.toFloat() / maxFirst).coerceIn(0f, 1f)
        }
    }

    BoxWithConstraints(modifier) {
        if (alpha <= 0.01f) return@BoxWithConstraints
        val travel = with(LocalDensity.current) { (maxHeight - ThumbHeight).toPx() }.coerceAtLeast(1f)
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, ((if (dragging) dragFraction else scrollFraction) * travel).roundToInt()) }
                .height(ThumbHeight)
                .alpha(alpha),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (dragging) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        currentLabel(target),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.width(6.dp))
            }
            Box(
                Modifier
                    .size(ThumbTouch, ThumbHeight)
                    .pointerInput(count, travel) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                dragFraction = scrollFraction
                                target = (dragFraction * (count - 1)).roundToInt()
                                dragging = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                        ) { change, dy ->
                            change.consume()
                            dragFraction = (dragFraction + dy / travel).coerceIn(0f, 1f)
                            val index = (dragFraction * (count - 1)).roundToInt()
                            if (index != target) {
                                target = index
                                scope.launch { state.scrollToItem(index) }
                            }
                        }
                    },
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    Modifier
                        .padding(end = 3.dp)
                        .width(if (dragging) 7.dp else 5.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (dragging) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                        ),
                )
            }
        }
    }
}
