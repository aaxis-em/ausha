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
    onShowStreamer: () -> Unit,
    onShowPhone: () -> Unit,
    streamer: @Composable () -> Unit,
    phone: @Composable () -> Unit,
) {
    val pagerState = rememberPagerState(
        initialPage = if (callMode) 1 else 0,
        pageCount = { 2 },
    )
    val latestCallMode by rememberUpdatedState(callMode)
    val latestShowStreamer by rememberUpdatedState(onShowStreamer)
    val latestShowPhone by rememberUpdatedState(onShowPhone)
    var applyingMode by remember { mutableStateOf(false) }

    LaunchedEffect(callMode) {
        val page = if (callMode) 1 else 0
        if (pagerState.currentPage != page || pagerState.settledPage != page) {
            applyingMode = true
            pagerState.animateScrollToPage(page)
            applyingMode = false
        }
    }

    LaunchedEffect(pagerState) {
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
        ModePagerHeader(page = pagerState.currentPage)
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            if (page == 0) streamer() else phone()
        }
    }
}

@Composable
private fun ModePagerHeader(page: Int) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(R.string.mode_swipe_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeDot(selected = page == 0)
            ModeDot(selected = page == 1)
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
