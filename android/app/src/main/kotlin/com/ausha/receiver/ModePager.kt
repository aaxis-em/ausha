package com.ausha.receiver

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ModePager(
    callMode: Boolean,
    callModeAvailable: Boolean = true,
    onShowStreamer: () -> Unit,
    onShowPhone: () -> Unit,
    streamer: @Composable () -> Unit,
    phone: @Composable () -> Unit,
) {
    val pageCount = if (callModeAvailable) 2 else 1
    val pagerState = rememberPagerState(
        initialPage = if (callMode && callModeAvailable) 1 else 0,
        pageCount = { pageCount },
    )
    val latestCallMode by rememberUpdatedState(callMode)
    val latestShowStreamer by rememberUpdatedState(onShowStreamer)
    val latestShowPhone by rememberUpdatedState(onShowPhone)
    var applyingMode by remember { mutableStateOf(false) }

    LaunchedEffect(callMode, callModeAvailable) {
        val page = if (callMode && callModeAvailable) 1 else 0
        if (pagerState.currentPage != page || pagerState.settledPage != page) {
            applyingMode = true
            pagerState.animateScrollToPage(page)
            applyingMode = false
        }
    }

    LaunchedEffect(pagerState, callModeAvailable) {
        if (!callModeAvailable) return@LaunchedEffect
        var seenFirstSettle = false
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                if (!seenFirstSettle) {
                    seenFirstSettle = true
                    return@collect
                }
                if (applyingMode) return@collect
                if (page == 1 && !latestCallMode) latestShowPhone()
                if (page == 0 && latestCallMode) latestShowStreamer()
            }
    }

    Column(Modifier.fillMaxSize()) {
        ModePagerHeader(page = pagerState.currentPage, callModeAvailable = callModeAvailable)
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = callModeAvailable,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            if (page == 0) streamer() else phone()
        }
    }
}

@Composable
private fun ModePagerHeader(page: Int, callModeAvailable: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(
                if (callModeAvailable) R.string.mode_swipe_hint
                else R.string.mode_speaker_only_hint,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (callModeAvailable) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeDot(selected = page == 0)
                ModeDot(selected = page == 1)
            }
        }
    }
}

@Composable
private fun ModeDot(selected: Boolean) {
    Box(
        Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.onBackground
                else MaterialTheme.colorScheme.outline,
            ),
    )
}
