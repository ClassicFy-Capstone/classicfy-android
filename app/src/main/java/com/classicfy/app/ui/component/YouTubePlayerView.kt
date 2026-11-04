package com.classicfy.app.ui.component

import android.graphics.Color
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Commands and state for a visible YouTube IFrame player. Keep one controller per player. */
class YouTubePlayerController {
    var status by mutableStateOf("플레이어 준비 중")
        private set

    private var webView: WebView? = null
    var isReady by mutableStateOf(false)
        private set

    internal fun attach(view: WebView) {
        webView = view
        isReady = false
        status = "플레이어 준비 중"
    }

    fun playSegment(startSeconds: Int, endSeconds: Int) {
        if (startSeconds < 0 || endSeconds <= startSeconds) {
            status = "종료 지점은 시작 지점보다 커야 합니다."
            return
        }
        if (!isReady) {
            status = "플레이어가 아직 준비되지 않았습니다."
            return
        }
        webView?.evaluateJavascript(
            "window.classicfyPlaySegment($startSeconds, $endSeconds);", null
        )
    }

    fun stop() {
        webView?.evaluateJavascript(
            "if (window.classicfyStop) window.classicfyStop();", null
        )
    }

    fun pause() {
        if (isReady) webView?.evaluateJavascript("window.classicfyPause();", null)
    }

    fun resume() {
        if (isReady) webView?.evaluateJavascript("window.classicfyResume();", null)
    }

    internal fun onPlayerEvent(event: String) {
        when (event) {
            "ready" -> {
                isReady = true
                status = "준비 완료 · 재생 버튼을 누르세요."
            }
            "state:1" -> status = "재생 중"
            "state:2" -> status = "일시정지"
            "state:0" -> status = "재생 종료"
            "state:3" -> status = "버퍼링 중"
            "segment_end" -> status = "구간 재생 종료"
            "error:2" -> status = "영상 ID 또는 재생 구간이 올바르지 않습니다. (2)"
            "error:5" -> status = "이 기기에서 영상을 재생할 수 없습니다. (5)"
            "error:100" -> status = "영상을 찾을 수 없거나 비공개 상태입니다. (100)"
            "error:101", "error:150" -> status = "이 영상은 임베드 재생을 허용하지 않습니다. (${
                event.substringAfter(':')
            })"
            "error:153" -> status = "앱 식별용 HTTP Referer가 전달되지 않았습니다. (153)"
            "error:api_timeout" -> status = "YouTube API를 불러오지 못했습니다. 네트워크를 확인하세요."
        }
    }

    internal fun onLoadError() {
        isReady = false
        status = "플레이어를 불러오지 못했습니다. 네트워크를 확인하세요."
    }

    internal fun detach(view: WebView) {
        if (webView === view) {
            isReady = false
            webView = null
        }
        view.evaluateJavascript("window.classicfyStop();", null)
        view.stopLoading()
        view.loadUrl("about:blank")
        view.destroy()
    }
}

/** Uses the official IFrame API in an Android WebView, without changing YouTube's video UI. */
@Composable
fun YouTubePlayerView(
    videoId: String,
    controller: YouTubePlayerController,
    modifier: Modifier = Modifier
) {
    require(Regex("[A-Za-z0-9_-]{11}").matches(videoId)) { "Invalid YouTube video ID" }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = remember(context, videoId, controller) {
        WebView(context).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    val text = message.message()
                    if (text.startsWith("CLASSICFY_YT:")) {
                        controller.onPlayerEvent(text.removePrefix("CLASSICFY_YT:"))
                    }
                    return false
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    if (request.isForMainFrame) controller.onLoadError()
                }
            }
            controller.attach(this)
            // YouTube's WebView guidance uses loadDataWithBaseURL to provide an
            // HTTPS app-ID Referer. The same origin is passed to the IFrame API.
            loadDataWithBaseURL(
                "https://com.classicfy.app/",
                playerHtml(videoId),
                "text/html",
                "UTF-8",
                null
            )
        }
    }
    DisposableEffect(view, lifecycleOwner) {
        val layoutListener = View.OnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            if (right > left && bottom > top) {
                view.evaluateJavascript(
                    "if (window.classicfySizePlayer) window.classicfySizePlayer();", null
                )
            }
        }
        view.addOnLayoutChangeListener(layoutListener)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    controller.pause()
                    view.onPause()
                }
                Lifecycle.Event.ON_START -> view.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            view.removeOnLayoutChangeListener(layoutListener)
            controller.detach(view)
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Keep the WebView at YouTube's 200px minimum on narrow recommendation cards.
        val playerHeight = maxOf(200.dp, maxWidth * (9f / 16f))
        AndroidView(
            factory = { view },
            modifier = Modifier.fillMaxWidth().height(playerHeight)
        )
    }
}

private fun playerHtml(videoId: String) = """
    <!doctype html>
    <html><head>
      <meta name="viewport" content="width=device-width, initial-scale=1">
      <meta name="referrer" content="strict-origin-when-cross-origin">
      <style>
        html,body { width:100%; margin:0; overflow:hidden; background:#000; }
        #player { display:block; width:100%; border:0; }
      </style>
    </head><body>
      <div id="player"></div>
      <script>
        var player = null;
        var ready = false;
        function report(value) { console.log('CLASSICFY_YT:' + value); }
        window.classicfySizePlayer = function() {
          if (!ready) return;
          // This WebView can keep percentage/vh heights at 0 after its viewport is measured.
          var width = window.innerWidth;
          var height = window.innerHeight;
          if (width <= 0 || height <= 0) return;
          document.documentElement.style.height = height + 'px';
          document.body.style.height = height + 'px';
          var iframe = player.getIframe();
          iframe.style.width = width + 'px';
          iframe.style.height = height + 'px';
        };
        window.addEventListener('resize', window.classicfySizePlayer);
        var apiTimer = setTimeout(function() { if (!ready) report('error:api_timeout'); }, 15000);
        function onYouTubeIframeAPIReady() {
          player = new YT.Player('player', {
            videoId: '$videoId',
            width: '100%', height: '100%',
            playerVars: { playsinline: 1, origin: 'https://com.classicfy.app' },
            events: {
              onReady: function(event) {
                clearTimeout(apiTimer);
                ready = true;
                window.classicfySizePlayer();
                event.target.cueVideoById({videoId: '$videoId', startSeconds: 0});
                report('ready');
              },
              onStateChange: function(event) {
                report(event.data === YT.PlayerState.PAUSED && segmentEnded
                  ? 'segment_end' : 'state:' + event.data);
              },
              onError: function(event) { report('error:' + event.data); }
            }
          });
        }
        window.classicfyPlaySegment = function(start, end) {
          if (ready) {
            segmentEnd = end;
            segmentEnded = false;
            // Loading a new range also moves a previously paused player to its new start.
            // Avoid endSeconds: it enters YouTube's ended screen before another range loads.
            player.loadVideoById({videoId: '$videoId', startSeconds: start});
          }
        };
        window.classicfyPause = function() { if (ready) player.pauseVideo(); };
        window.classicfyResume = function() {
          if (ready && !segmentEnded) player.playVideo();
        };
        window.classicfyStop = function() { if (ready) player.stopVideo(); };
        var segmentEnd = null;
        var segmentEnded = false;
        setInterval(function() {
          if (ready && segmentEnd !== null && player.getPlayerState() === YT.PlayerState.PLAYING &&
              player.getCurrentTime() >= segmentEnd) {
            segmentEnd = null;
            segmentEnded = true;
            player.pauseVideo();
            report('segment_end');
          }
        }, 250);
        var tag = document.createElement('script');
        tag.src = 'https://www.youtube.com/iframe_api';
        document.head.appendChild(tag);
      </script>
    </body></html>
""".trimIndent()
