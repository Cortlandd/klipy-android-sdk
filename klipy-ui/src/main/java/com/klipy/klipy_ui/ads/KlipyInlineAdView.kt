package com.klipy.klipy_ui.ads

import android.content.Context
import android.graphics.Color
import android.os.Looper
import android.view.ViewGroup
import android.widget.FrameLayout
import co.kikliko.android.ads_sdk.GIFWebView
import co.kikliko.android.ads_sdk.KlipyContent

/**
 * Retains one ad document across host updates. Width and height are in dp.
 *
 * Inline markup and HTTPS source URLs use the renderer's distinct loading paths.
 * Source validation, intentional activation and navigation belong to ads-android.
 * Call [release] when disposing/recycling; it revokes the old renderer's input.
 */
class KlipyInlineAdView(context: Context) : FrameLayout(context) {
    private var renderer: GIFWebView? = null
    private var source: String? = null

    init { clipChildren = true; clipToPadding = true }

    fun bind(content: String?, widthDp: Int, heightDp: Int) {
        check(Looper.myLooper() == Looper.getMainLooper())
        val value = content.orEmpty()
        val ad = renderer ?: GIFWebView(context).also {
            it.setBackgroundColor(Color.TRANSPARENT)
            renderer = it
            addView(it, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        if (source != value) {
            source = value
            ad.loadContent(KlipyContent(
                isWebView = value.trimStart().startsWith("<"),
                content = value,
                width = widthDp.coerceAtLeast(1),
                height = heightDp.coerceAtLeast(1)
            ))
        }
        // The host already owns the measured viewport. Do not multiply RecyclerView
        // pixel sizes by density a second time or reload solely to resize the slot.
        val params = ad.layoutParams
        if (params == null || params.width != LayoutParams.MATCH_PARENT || params.height != LayoutParams.MATCH_PARENT) {
            ad.layoutParams = (params ?: LayoutParams(-1, -1)).apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.MATCH_PARENT
            }
        }
    }

    fun release() {
        check(Looper.myLooper() == Looper.getMainLooper())
        val old = renderer
        renderer = null
        source = null
        if (old != null) {
            removeView(old)
            old.destroy()
        }
    }
}
