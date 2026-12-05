package com.klipy.klipy_ui.ads

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** Inline ad host; recomposition and viewport changes preserve its current document. */
@Composable
fun KlipyInlineAd(content: String?, widthDp: Int, heightDp: Int, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { KlipyInlineAdView(it) },
        update = { it.bind(content, widthDp, heightDp) },
        onRelease = { it.release() }
    )
}
