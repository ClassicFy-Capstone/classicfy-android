package com.classicfy.app.ui.component

import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.lang.ref.WeakReference

/** Commands and state for a visible YouTube IFrame player. Keep one controller per player. */
class YouTubePlayerController {
    var status by mutableStateOf("플레이어 준비 중")
        private set

    private var webView: WebView? = null
    private var releasedView: WeakReference<WebView>? = null
    private var releaseCleanup: (() -> Unit)? = null
    private var videoId = ""
    private var debugLogging = false
    private fun debugEvent(event: String) {
        if (debugLogging) Log.d("ClassicFyYouTube", "video=$videoId $event")
    }
    var isReady by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var rendererGone by mutableStateOf(false)
        private set
    var currentTimeSeconds by mutableStateOf(0f)
        private set
    var durationSeconds by mutableStateOf(0f)
        private set
    var segmentEnded by mutableStateOf(false)
        private set
    var autoplayBlocked by mutableStateOf(false)
        private set
    var failureMessage by mutableStateOf<String?>(null)
        private set

    internal fun attach(view: WebView, videoId: String) {
        webView = view
        this.videoId = videoId
        debugLogging = view.context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        isReady = false
        isPlaying = false
        rendererGone = false
        currentTimeSeconds = 0f
        durationSeconds = 0f
        segmentEnded = false
        autoplayBlocked = false
        failureMessage = null
        status = "플레이어 준비 중"
        debugEvent("webview_attached")
    }

    internal fun onPageFinished() = debugEvent("webview_page_finished")

    fun onHighlightButtonClick() = debugEvent("highlight_button_clicked ready=$isReady playing=$isPlaying")

    internal fun isCurrent(view: WebView) = webView === view

    internal fun setReleaseCleanup(view: WebView, cleanup: () -> Unit) {
        if (isCurrent(view)) releaseCleanup = cleanup
    }

    internal fun clearReleaseCleanup(cleanup: () -> Unit) {
        if (releaseCleanup === cleanup) releaseCleanup = null
    }

    fun playSegment(startSeconds: Double, endSeconds: Double) {
        if (!startSeconds.isFinite() || !endSeconds.isFinite() ||
            startSeconds < 0.0 || endSeconds <= startSeconds) {
            status = "종료 지점은 시작 지점보다 커야 합니다."
            return
        }
        if (!isReady) {
            status = "플레이어가 아직 준비되지 않았습니다."
            debugEvent("highlight_request_before_ready")
            return
        }
        debugEvent("highlight_play_requested start=$startSeconds end=$endSeconds")
        webView?.evaluateJavascript(
            "window.classicfyPlaySegment($startSeconds, $endSeconds);", null
        )
        segmentEnded = false
        currentTimeSeconds = startSeconds.toFloat()
    }

    /** The IFrame API seeks to keyframes; the reported position remains authoritative. */
    fun seekTo(seconds: Float, startSeconds: Double, endSeconds: Double) {
        if (!isReady || !seconds.isFinite() || !startSeconds.isFinite() || !endSeconds.isFinite() ||
            startSeconds < 0.0 || endSeconds <= startSeconds) return
        segmentEnded = false
        debugEvent("seek_requested target=$seconds start=$startSeconds end=$endSeconds")
        webView?.evaluateJavascript(
            "window.classicfySeekTo($startSeconds, $endSeconds, $seconds);", null
        )
    }

    /** Seek through the original video without applying highlight boundaries. */
    fun seekToVideo(seconds: Float) {
        if (!isReady || !seconds.isFinite() || durationSeconds <= 0f) return
        debugEvent("full_video_seek_requested target=$seconds duration=$durationSeconds")
        webView?.evaluateJavascript(
            "window.classicfySeekToVideo(${seconds.coerceIn(0f, durationSeconds)});", null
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
        if (event.startsWith("duration:")) {
            event.substringAfter(':').toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { durationSeconds = it }
            return
        }
        if (event.startsWith("time:") || event.startsWith("seeked:") ||
            event.startsWith("started_at:")) {
            if (event.startsWith("started_at:")) debugEvent("iframe_$event")
            event.substringAfter(':').toFloatOrNull()?.takeIf { it.isFinite() }?.let {
                currentTimeSeconds = it
            }
            return
        }
        debugEvent("iframe_$event")
        if (failureMessage != null && event.startsWith("state:") && event != "state:1") return
        when (event) {
            "ready" -> {
                isReady = true
                failureMessage = null
                status = "준비 완료 · 재생 버튼을 누르세요."
            }
            "state:1" -> {
                isReady = true
                isPlaying = true
                autoplayBlocked = false
                failureMessage = null
                status = "재생 중"
            }
            "state:2" -> {
                isPlaying = false
                status = "일시정지"
            }
            "state:0" -> {
                isPlaying = false
                status = "재생 종료"
            }
            "state:3" -> status = "버퍼링 중"
            "segment_end" -> {
                isPlaying = false
                segmentEnded = true
                status = "구간 재생 종료"
            }
            "autoplay_blocked" -> {
                if (!isPlaying) {
                    autoplayBlocked = true
                    status = "영상 안의 재생 버튼을 누르면 하이라이트가 시작됩니다."
                }
            }
            "error:2" -> status = "영상 ID 또는 재생 구간이 올바르지 않습니다. (2)"
            "error:5" -> status = "이 기기에서 영상을 재생할 수 없습니다. (5)"
            "error:100" -> status = "영상을 찾을 수 없거나 비공개 상태입니다. (100)"
            "error:101", "error:150" -> status = "이 영상은 임베드 재생을 허용하지 않습니다. (${
                event.substringAfter(':')
            })"
            "error:153" -> status = "앱 식별용 HTTP Referer가 전달되지 않았습니다. (153)"
            "error:api_timeout" -> status = "YouTube API를 불러오지 못했습니다. 네트워크를 확인하세요."
            "error:cue_timeout" -> status = "영상을 준비하지 못했습니다. 네트워크를 확인하세요."
            else -> if (event.startsWith("error:")) status = "영상을 재생할 수 없습니다. (${event.substringAfter(':')})"
        }
        if (event.startsWith("error:")) {
            isReady = false
            isPlaying = false
            durationSeconds = 0f
            autoplayBlocked = false
            failureMessage = status
        }
    }

    internal fun onLoadError() {
        isReady = false
        isPlaying = false
        durationSeconds = 0f
        status = "플레이어를 불러오지 못했습니다. 네트워크를 확인하세요."
        failureMessage = status
    }

    private fun releaseView(view: WebView): Boolean {
        if (!isCurrent(view)) return false
        releaseCleanup?.invoke()
        releaseCleanup = null
        isReady = false
        isPlaying = false
        durationSeconds = 0f
        webView = null
        releasedView = WeakReference(view)
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
        return true
    }

    internal fun detach(view: WebView) {
        releaseView(view)
    }

    internal fun onRendererGone(view: WebView, didCrash: Boolean): Boolean {
        if (releasedView?.get() === view) return true
        if (!releaseView(view)) return false
        rendererGone = true
        status = "영상 처리 프로세스가 종료되었습니다. 화면을 다시 열어주세요."
        failureMessage = status
        Log.e("ClassicFyYouTube", "WebView renderer exited (didCrash=$didCrash)")
        return true
    }
}

/** Uses the official IFrame API in an Android WebView, without changing YouTube's video UI. */
@Composable
fun YouTubePlayerView(
    videoId: String,
    controller: YouTubePlayerController,
    modifier: Modifier = Modifier,
    onPlaybackStarted: () -> Unit = {}
) {
    require(Regex("[A-Za-z0-9_-]{11}").matches(videoId)) { "Invalid YouTube video ID" }
    if (controller.rendererGone) return
    val currentOnPlaybackStarted by rememberUpdatedState(onPlaybackStarted)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = remember(context, videoId, controller) {
        WebView(context).apply {
            val currentView = this
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    val text = message.message()
                    if (controller.isCurrent(currentView) && text.startsWith("CLASSICFY_YT:")) {
                        val event = text.removePrefix("CLASSICFY_YT:")
                        controller.onPlayerEvent(event)
                        if (event == "state:1") currentOnPlaybackStarted()
                    }
                    return false
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    if (controller.isCurrent(view)) controller.onPageFinished()
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError
                ) {
                    if (controller.isCurrent(view) && request.isForMainFrame) {
                        controller.onLoadError()
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView,
                    detail: RenderProcessGoneDetail
                ): Boolean = controller.onRendererGone(view, detail.didCrash())
            }
            controller.attach(this, videoId)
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
            if (controller.isCurrent(view) && right > left && bottom > top) {
                view.evaluateJavascript(
                    "if (window.classicfySizePlayer) window.classicfySizePlayer();", null
                )
            }
        }
        view.addOnLayoutChangeListener(layoutListener)
        val observer = LifecycleEventObserver { _, event ->
            if (controller.isCurrent(view)) {
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> controller.pause()
                    Lifecycle.Event.ON_STOP -> view.onPause()
                    Lifecycle.Event.ON_START -> view.onResume()
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        var cleanedUp = false
        val cleanup = {
            if (!cleanedUp) {
                cleanedUp = true
                lifecycleOwner.lifecycle.removeObserver(observer)
                view.removeOnLayoutChangeListener(layoutListener)
            }
        }
        controller.setReleaseCleanup(view, cleanup)
        onDispose {
            cleanup()
            controller.clearReleaseCleanup(cleanup)
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Keep the WebView at YouTube's 200px minimum on narrow recommendation cards.
        val playerHeight = maxOf(200.dp, maxWidth * (9f / 16f))
        AndroidView(
            factory = { view },
            modifier = Modifier.fillMaxWidth().height(playerHeight),
            onRelease = { released -> controller.detach(released) }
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
        var initialCuePending = true;
        var cueTimer = null;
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
                cueTimer = setTimeout(function() {
                  if (initialCuePending) report('error:cue_timeout');
                }, 15000);
                report('api_ready');
              },
              onStateChange: function(event) {
                // Publish the actual seek position before PLAYING. Compose recovery
                // must not interpret a stale pre-cue time as a failed highlight seek.
                if (event.data === YT.PlayerState.PLAYING) {
                  report('started_at:' + player.getCurrentTime());
                }
                report(event.data === YT.PlayerState.PAUSED && segmentEnded
                  ? 'segment_end' : 'state:' + event.data);
                if (initialCuePending && event.data === YT.PlayerState.CUED) {
                  initialCuePending = false;
                  clearTimeout(cueTimer);
                  report('ready');
                }
              },
              onError: function(event) { report('error:' + event.data); },
              onAutoplayBlocked: function() { report('autoplay_blocked'); }
            }
          });
        }
        window.classicfyPlaySegment = function(start, end) {
          if (ready) {
            segmentStart = start;
            segmentEnd = end;
            segmentEnded = false;
            // Loading a new range also moves a previously paused player to its new start.
            // Avoid endSeconds: it enters YouTube's ended screen before another range loads.
            report('seek_play:start=' + start + ',end=' + end);
            player.loadVideoById({videoId: '$videoId', startSeconds: start});
            player.playVideo();
            report('play_command_sent');
          }
        };
        window.classicfyPause = function() { if (ready) player.pauseVideo(); };
        window.classicfyResume = function() {
          if (ready && !segmentEnded) player.playVideo();
        };
        window.classicfySeekTo = function(start, end, seconds) {
          if (!ready || end <= start) return;
          segmentStart = start;
          segmentEnd = end;
          var target = Math.max(segmentStart, Math.min(segmentEnd, seconds));
          segmentEnded = false;
          player.seekTo(target, true);
          setTimeout(function() { report('seeked:' + player.getCurrentTime()); }, 150);
        };
        window.classicfySeekToVideo = function(seconds) {
          if (!ready) return;
          var duration = player.getDuration();
          if (!isFinite(duration) || duration <= 0) return;
          segmentStart = null;
          segmentEnd = null;
          segmentEnded = false;
          player.seekTo(Math.max(0, Math.min(duration, seconds)), true);
          setTimeout(function() { report('seeked:' + player.getCurrentTime()); }, 150);
        };
        window.classicfyStop = function() { if (ready) player.stopVideo(); };
        var segmentStart = null;
        var segmentEnd = null;
        var segmentEnded = false;
        var reportedDuration = 0;
        setInterval(function() {
          if (ready) {
            var duration = player.getDuration();
            if (isFinite(duration) && duration > 0 && duration !== reportedDuration) {
              reportedDuration = duration;
              report('duration:' + duration);
            }
          }
          if (ready) report('time:' + player.getCurrentTime());
          if (ready && segmentEnd !== null && player.getPlayerState() === YT.PlayerState.PLAYING &&
              player.getCurrentTime() >= segmentEnd) {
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
