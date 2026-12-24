package com.mediasaver.app.browser.ui

import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import com.mediasaver.app.R
import com.mediasaver.app.core.packages.PackageBase
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/** Loads page thumbnails with the same request context as the WebView page. */
internal object BrowserThumbnailLoader {
    private val main = Handler(Looper.getMainLooper())
    private val requests = ConcurrentHashMap<ImageView, okhttp3.Call>()

    fun load(view: ImageView, url: String?, headers: Map<String, String>?) {
        requests.remove(view)?.cancel()
        view.setImageResource(R.drawable.ic_camera_alt)
        if (url.isNullOrBlank()) return
        val builder = Request.Builder().url(url)
        headers.orEmpty().forEach { (name, value) ->
            if (name.equals("Cookie", true) || name.equals("Referer", true) || name.equals("User-Agent", true)) {
                builder.header(name, value)
            }
        }
        val call = PackageBase.sharedClient.newCall(builder.build())
        requests[view] = call
        call.enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                requests.remove(view, call)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                val bitmap = response.use {
                    if (!it.isSuccessful) null else it.body?.byteStream()?.use(BitmapFactory::decodeStream)
                }
                main.post {
                    if (requests[view] === call) {
                        requests.remove(view, call)
                        if (bitmap != null) view.setImageBitmap(bitmap)
                        else view.setImageResource(R.drawable.ic_camera_alt)
                    }
                }
            }
        })
    }

    fun cancel(view: ImageView) {
        requests.remove(view)?.cancel()
        view.setImageResource(R.drawable.ic_camera_alt)
    }
}
