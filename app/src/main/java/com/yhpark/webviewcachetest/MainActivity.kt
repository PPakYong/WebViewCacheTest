package com.yhpark.webviewcachetest

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.os.Bundle
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.yhpark.webviewcachetest.ui.theme.WebViewCacheTestTheme
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.Cache
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private lateinit var client: ImageCachingClientMultiHost

    @OptIn(ExperimentalMaterial3Api::class)
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        WebView.setWebContentsDebuggingEnabled(true)

        setContent {
            WebViewCacheTestTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    topBar = {
                        TopAppBar(
                            modifier = Modifier.height(80.dp),
                            title = {},
                            actions = {
                                Button(onClick = {
                                    clearImageCacheOnly()
                                    webView.clearCache(true)
                                }) {
                                    Text("clearCache()")
                                }
                                Button(onClick = {
                                    webView.loadUrl("about:blank")

                                    MainScope().launch {
                                        delay(2000)
                                        // 테스트 페이지 로드
                                        webView.loadDataWithBaseURL(
                                            /* baseUrl = */ "https://example.test/",
                                            /* data    = */ buildHeavyImageHtml(),
                                            /* mime    = */ "text/html",
                                            /* encoding= */ "UTF-8",
                                            /* history = */ null
                                        )
                                    }
                                }) {
                                    Text("refresh")
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    AndroidView(
                        modifier = Modifier
                            .padding(innerPadding)
                            .fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
//                                webViewClient = ImageCachingClientMultiHost(
//                                    context,
//                                    imageHosts = setOf("upload.wikimedia.org", "images.pexels.com")
//                                ).apply { client = this }
                                settings.javaScriptEnabled = true
                                // 네트워크 정책: 서버 캐시 정책을 따르는 기본 모드
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                // (이미 true) DOM Storage
                                settings.domStorageEnabled = true
                                // 이미지 자동 로드 켜기
                                settings.loadsImagesAutomatically = true
                            }.apply {
                                webView = this
                                // 테스트 페이지 로드
                                loadDataWithBaseURL(
                                    /* baseUrl = */ "https://example.test/",
                                    /* data    = */ buildHeavyImageHtml(),
                                    /* mime    = */ "text/html",
                                    /* encoding= */ "UTF-8",
                                    /* history = */ null
                                )
                            }
                        }
                    )
                }
            }
        }
        // This callback is only called when MyFragment is at least started
        onBackPressedDispatcher.addCallback(this) {
            // Handle the back button event
            if (webView.canGoBack()) {
                webView.goBack()
                return@addCallback
            }

            finish()
        }
    }

    private fun buildHeavyImageHtml(): String {
        // 대용량/고해상도 이미지 URL 목록
        val bigImages = listOf(
            "https://images.pexels.com/photos/378570/pexels-photo-378570.jpeg",
            "https://images.pexels.com/photos/372490/pexels-photo-372490.jpeg",
            "https://images.pexels.com/photos/145939/pexels-photo-145939.jpeg",
            "https://images.pexels.com/photos/3739327/pexels-photo-3739327.jpeg",
            "https://images.pexels.com/photos/3052361/pexels-photo-3052361.jpeg",
        )
//        "https://upload.wikimedia.org/wikipedia/commons/7/7d/%22_The_Calutron_Girls%22_Y-12_Oak_Ridge_1944_Large_Format_%2832093954911%29_%282%29.jpg",
//        "https://upload.wikimedia.org/wikipedia/commons/3/3f/Fronalpstock_big.jpg",
//        "https://upload.wikimedia.org/wikipedia/commons/8/85/%22_Shot_From_The_Sky%22_Army_Show_1945_Oak_Ridge_%2824971013612%29.jpg"

        // 같은 이미지를 여러 번 반복해 다운로드량을 크게 만듦
        val repeated = buildList {
            repeat(3) { addAll(bigImages) } // 총 5*3 = 15
        }

        val imgs = repeated.joinToString("\n") { url ->
            """
        <figure style="margin:16px 0;">
          <img src="$url" style="max-width:100%;height:auto;"/>
        </figure>
        """.trimIndent()
        }

        return """
    <!doctype html>
    <html>
    <head>
      <meta charset="utf-8">
      <meta name="viewport" content="width=device-width, initial-scale=1.0">
      <title>Heavy Image Cache Test</title>
      <style>
        body{font:16px/1.5 system-ui, -apple-system, Roboto, sans-serif; padding:16px;}
        h1{font-size:20px;}
        .hint{color:#555;}
      </style>
    </head>
    <body>
      <h1>Heavy Image Cache Test</h1>
      <p class="hint">
        1) 첫 로드 후 앱을 다시 열거나, 동일 페이지를 재방문해보세요.<br>
        2) 네트워크를 끄고(비행기 모드) 다시 열어 캐시가 쓰이는지도 확인해보세요.
      </p>
      $imgs
    </body>
    </html>
    """.trimIndent()
    }

    // 필요 시 “이미지 캐시만” 비우기 버튼에서 호출
    private fun clearImageCacheOnly() {
        client.clearImageCache()
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(
        text = "Hello $name!",
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    WebViewCacheTestTheme {
        Greeting("Android")
    }
}

class ImageCachingClientMultiHost(
    context: Context,
    private val imageHosts: Set<String>
) : WebViewClient() {

    private val appContext = context.applicationContext
    private val cacheDir = File(context.filesDir, "okhttp_web_img_cache").apply { mkdirs() }
    private val cache = Cache(cacheDir, 200L * 1024 * 1024)

    // 2) 온라인 시 원본 Cache-Control과 Pragma를 제거하고, 우리 정책을 강제 주입
    private val forceCacheInterceptor = Interceptor { chain ->
        val resp = chain.proceed(chain.request())
        resp.newBuilder()
            .removeHeader("Cache-Control")
            .removeHeader("Pragma")
            .header("Cache-Control", "public, max-age=31536000, immutable") // 1년 + 재검증 불필요
            .build()
    }

    // 오프라인: 네트워크/DFS 시도 금지, 캐시만 사용
    private val offlineInterceptor = Interceptor { chain ->
        var req = chain.request()
        if (!isNetworkAvailable(appContext)) {
            req = req.newBuilder()
                .header("Cache-Control", "public, only-if-cached, max-stale=604800")
                .build()
        }
        chain.proceed(req)
    }

    private val okHttp = OkHttpClient.Builder()
        .cache(cache)
        .addInterceptor(offlineInterceptor)       // ★ 먼저
        .addNetworkInterceptor(forceCacheInterceptor) // 온라인 때만 의미
        .retryOnConnectionFailure(true)
        .build()

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest
    ): WebResourceResponse? {
        val url = request.url
        val host = url.host ?: return super.shouldInterceptRequest(view, request)

        // ① 대상 호스트만 개입
        if (!imageHosts.contains(host)) return super.shouldInterceptRequest(view, request)

        // ② 확장자가 없어도 "이미지 가능성이 높은 경로" 허용 (picsum 대응)
        if (!looksLikeImagePath(url.path)) return super.shouldInterceptRequest(view, request)

        return runCatching {
            val resp = okHttp.newCall(Request.Builder().url(url.toString()).build()).execute()

            val from = when {
                resp.cacheResponse != null && resp.networkResponse == null -> "HIT"
                resp.cacheResponse != null && resp.networkResponse != null -> "REVALIDATED"
                else -> "MISS"
            }
            Log.d("IMG_CACHE", "$url -> $from")

            val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()
                ?: guessImageMime(url.path ?: "")
            val headers = resp.headers.toMultimap().mapValues { it.value.joinToString(",") }

//            // ---- (A) 응답 바디를 미러 파일에 저장 (tee) ----
            val outFile = mirrorFileFor(url.toString(), mime)
            resp.body.byteStream().use { inS ->
                java.io.FileOutputStream(outFile).use { outS ->
                    val copied = inS.copyTo(outS)
                    Log.d("IMG_CACHE", "Mirror SAVE ${outFile.name} size=${copied}B path=${outFile.absolutePath}")
                }
            }

            // ---- (B) 파일로부터 다시 열어 WebView에 전달 ----
            val bodyStream = if (outFile.exists()) {
                java.io.FileInputStream(outFile)
            } else {
                // 파일이 없으면(예: 304) OkHttp 바디 스트림 재사용 시 이미 소비됐을 수 있으니 안전하게 빈 스트림
                java.io.ByteArrayInputStream(ByteArray(0))
            }

            WebResourceResponse(
                mime,
                resp.header("content-charset") ?: "utf-8",
                resp.code,
                resp.message,
                headers,
                resp.body.byteStream()
            )
        }.getOrElse { e ->
            // ③ OkHttp가 504 또는 DNS/네트워크 실패 등으로 못 가져오면,
            //    우리 미러 파일이 있으면 그걸로 서빙
            val mimeGuess = guessImageMime(url.path ?: "")
            val outFile = mirrorFileFor(url.toString(), mimeGuess)
            if (outFile.exists()) {
                Log.d("IMG_CACHE", "Mirror HIT -> $url")
                return WebResourceResponse(
                    mimeGuess,
                    "utf-8",
                    java.io.FileInputStream(outFile)
                ).apply { setStatusCodeAndReasonPhrase(200, "OK") }
            }

            // 없으면 WebView 기본 스택으로 폴백
            Log.w("IMG_CACHE", "Intercept fail & no mirror -> fallback: $url", e)
            null
        }
    }

    private val mirrorDir = File(appContext.filesDir, "img_mirror").apply { mkdirs() }

    // URL → 안전한 파일명(sha256) 생성
    private fun mirrorFileFor(url: String, extFromMime: String?): File {
        val key = java.security.MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        val ext = when (extFromMime?.lowercase()) {
            "image/avif" -> ".avif"
            "image/webp" -> ".webp"
            "image/png"  -> ".png"
            else         -> ".jpg"
        }
        return File(mirrorDir, "$key$ext")
    }

    fun clearImageCache() {
        try {
            cache.evictAll()
        } catch (_: Exception) {
        }
    }

    // 확장자 없더라도 '이미지 가능성' 허용: /id/123/4000/3000 같은 경로
    private fun looksLikeImagePath(path: String?): Boolean {
        if (path == null) return false
        val p = path.lowercase()
        return p.endsWith(".jpg") || p.endsWith(".jpeg") || p.endsWith(".png") ||
                p.endsWith(".webp") || p.endsWith(".avif") ||
                // picsum 스타일: 숫자/폭/높이 패턴 대략 허용
                Regex("""^/.*?/(?:\d+/){2,}\d+$""").matches(p)
    }

    private fun guessImageMime(path: String): String = when {
        path.endsWith(".avif", true) -> "image/avif"
        path.endsWith(".webp", true) -> "image/webp"
        path.endsWith(".png", true) -> "image/png"
        else -> "image/jpeg"
    }
}

@SuppressLint("ServiceCast")
private fun isNetworkAvailable(ctx: Context): Boolean {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    return cm.activeNetworkInfo?.isConnected == true
}
