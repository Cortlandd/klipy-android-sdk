package com.klipy.klipy_ui.picker

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import co.kikliko.android.ads_sdk.GIFWebView
import com.cortlandwalker.klipy_ui.databinding.ItemKlipyMediaBinding
import com.klipy.klipy_ui.ads.KlipyInlineAdView
import com.klipy.sdk.model.MediaItem
import com.klipy.sdk.model.MediaType
import com.klipy.sdk.model.MetaData
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AdRenderingTestActivity : Activity() {
    lateinit var root: FrameLayout
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        root = FrameLayout(this)
        setContentView(root)
    }
    override fun onDestroy() {
        fun dispose(view:View) {
            if(view is KlipyInlineAdView) view.release()
            else if(view is ViewGroup) for(i in 0 until view.childCount) dispose(view.getChildAt(i))
        }
        dispose(root)
        super.onDestroy()
    }
}

/** Actual WebView document/viewport tests and the production Recycler binding race. */
@RunWith(AndroidJUnit4::class)
class AdRenderingTest {
    private lateinit var scenario: ActivityScenario<AdRenderingTestActivity>
    private lateinit var host: AdRenderingTestActivity
    private val html = "<!doctype html><html><body>Ad fixture<script>window.marker=17</script></body></html>"
    @Before fun setup() {
        scenario = ActivityScenario.launch(AdRenderingTestActivity::class.java)
        scenario.onActivity { host = it }
    }
    @After fun close() = scenario.close()

    @Test fun identicalBindAndViewportChangesPreserveTheDocumentAndPhysicalBounds() {
        val slot = slot()
        val web = main { slot.getChildAt(0) as GIFWebView }
        await { evaluate(web, "window.marker") == "17" }
        evaluate(web, "window.marker=42")
        main {
            repeat(3) { slot.bind(html, 240, 100) }
            val density = host.resources.displayMetrics.density
            slot.layoutParams = FrameLayout.LayoutParams((240*density).toInt(), (100*density).toInt())
        }
        await(message = { main {
            "Expected resized slot and child to agree: density=${host.resources.displayMetrics.density}, " +
                "slot=${slot.width}x${slot.height}, child=${web.width}x${web.height}, " +
                "root=${host.root.width}x${host.root.height}, childParams=${web.layoutParams.width}x${web.layoutParams.height}"
        } }) { main {
            val density=host.resources.displayMetrics.density
            slot.width==(240*density).toInt() && slot.height==(100*density).toInt() &&
                web.width==slot.width && web.height==slot.height
        } }
        assertSame(web, main { slot.getChildAt(0) })
        assertEquals("42", evaluate(web, "window.marker"))
        main {
            assertEquals(slot.width, web.width)
            assertEquals(slot.height, web.height)
        }
    }

    @Test fun changedSourceLoadsItsNewDocument() {
        val slot=slot();val web=main { slot.getChildAt(0) as GIFWebView }
        await { evaluate(web,"window.marker")=="17" }
        main { slot.bind(html.replace("marker=17","marker=99"),300,120) }
        await { evaluate(web,"window.marker")=="99" }
    }

    @Test fun releaseDetachesRendererAndRebindingUsesAFreshDocument() {
        val slot=slot();val before=main { slot.getChildAt(0) as GIFWebView }
        await { evaluate(before,"window.marker")=="17" }
        main {
            slot.release();slot.release()
            assertEquals(0,slot.childCount);assertNull(before.parent)
            slot.bind(html,300,120)
        }
        val after=main { slot.getChildAt(0) as GIFWebView };assertNotSame(before,after)
        await { evaluate(after,"window.marker")=="17" }
    }

    @Test fun httpsSourceUsesUrlLoadingRatherThanRenderingTheAddressAsHtml() {
        val url="https://example.invalid/creative"
        val slot=slot(url);val web=main { slot.getChildAt(0) as GIFWebView }
        await { main { web.url==url } }
    }

    @Test fun queuedAdCannotCoverANewNormalItemInTheSameCell() = recyclerRace(recycle=false)
    @Test fun recyclingCancelsTheQueuedAdBinding() = recyclerRace(recycle=true)

    private fun recyclerRace(recycle: Boolean) {
        lateinit var binding:ItemKlipyMediaBinding
        main {
            binding=ItemKlipyMediaBinding.inflate(LayoutInflater.from(host),host.root,false)
            host.root.addView(binding.root)
            val binder=KlipyMediaCellBinder(Color.BLUE){}
            val ad=MediaItem("ad",null,null,MetaData(html,300,100),null,MediaType.AD)
            binder.bind(binding,ad,300,100)
            if(recycle) binder.recycle(binding)
            else binder.bind(binding,MediaItem("normal",null,null,null,null,MediaType.GIF))
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        main { assertEquals(0,binding.adContainer.childCount);assertEquals(View.GONE,binding.adContainer.visibility) }
    }
    private fun slot(content:String=html):KlipyInlineAdView = main {
        KlipyInlineAdView(host).also {
            val density=host.resources.displayMetrics.density
            host.root.addView(it,FrameLayout.LayoutParams((300*density).toInt(),(120*density).toInt()))
            it.bind(content,300,120)
        }
    }
    private fun evaluate(web:GIFWebView,script:String):String? {
        val latch=CountDownLatch(1);var result:String?=null
        main { web.evaluateJavascript(script){result=it;latch.countDown()} }
        assertTrue(latch.await(2,TimeUnit.SECONDS));return result
    }
    private fun await(message:()->String = { "WebView fixture did not reach expected state" }, condition:()->Boolean) {
        val until=SystemClock.uptimeMillis()+10_000
        while(!condition()) { assertTrue(message(),SystemClock.uptimeMillis()<until);SystemClock.sleep(50) }
    }
    private fun <T> main(block:()->T):T {
        var result:T?=null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result=block() }
        @Suppress("UNCHECKED_CAST") return result as T
    }
}
