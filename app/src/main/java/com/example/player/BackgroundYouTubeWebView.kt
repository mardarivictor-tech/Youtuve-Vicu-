package com.example.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.diagnostics.PlaybackDiagnostics
import com.example.service.PlayerDisplayMode

/**
 * Custom WebView engineered for uninterrupted background YouTube audio playback,
 * reliable playback across compact/expanded/fullscreen resizing, smooth scrolling,
 * and native HTML5 fullscreen support.
 */
@SuppressLint("SetJavaScriptEnabled")
class BackgroundYouTubeWebView(
    context: Context,
    private val listener: PlaybackListener,
) : WebView(context) {

    interface PlaybackListener {
        fun onPlaybackStateChanged(
            isPlaying: Boolean,
            hasVideo: Boolean,
            title: String,
            url: String,
        )

        fun onLoadingChanged(isLoading: Boolean, url: String)

        fun onNativeFullscreenChanged(isFullscreen: Boolean)
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var keepPlayingInBackground: Boolean = true

    @Volatile
    private var loopEnabled: Boolean = false

    @Volatile
    private var displayMode: PlayerDisplayMode = PlayerDisplayMode.COMPACT

    @Volatile
    private var pendingAutoPlay: Boolean = false

    @Volatile
    private var lastKnownPlaying: Boolean = false

    @Volatile
    private var lastKnownUrl: String = ""

    @Volatile
    private var isDestroyedInternal: Boolean = false

    private var customFullscreenView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private val autoPlayRetryRunnable = Runnable {
        if (!isDestroyedInternal && pendingAutoPlay) {
            PlaybackDiagnostics.log("WV", "autoPlayRetryRunnable firing")
            evalJs("window.__smc && window.__smc.playOrOpenFirst();")
        }
    }

    init {
        setBackgroundColor(Color.parseColor("#0B1117"))
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        isVerticalScrollBarEnabled = true
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER

        val cleanUa = buildCleanChromeUserAgent(context)
        PlaybackDiagnostics.log("WV", "init UA=$cleanUa")

        with(settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = cleanUa
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(this@BackgroundYouTubeWebView, true)
        }

        addJavascriptInterface(JsBridge(), JS_BRIDGE_NAME)

        webChromeClient = object : WebChromeClient() {
            override fun getDefaultVideoPoster(): Bitmap {
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(Color.parseColor("#0B1117"))
                }
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                if (consoleMessage != null &&
                    consoleMessage.messageLevel() == ConsoleMessage.MessageLevel.ERROR
                ) {
                    PlaybackDiagnostics.log(
                        "CONSOLE",
                        "ERR ${consoleMessage.message()} (${consoleMessage.lineNumber()})",
                    )
                }
                return super.onConsoleMessage(consoleMessage)
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                PlaybackDiagnostics.log("WV", "onShowCustomView")
                if (view == null) {
                    callback?.onCustomViewHidden()
                    return
                }
                if (customFullscreenView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customFullscreenView = view
                customViewCallback = callback
                listener.onNativeFullscreenChanged(true)
            }

            override fun onHideCustomView() {
                PlaybackDiagnostics.log("WV", "onHideCustomView")
                detachNativeFullscreenView()
                val cb = customViewCallback
                customViewCallback = null
                customFullscreenView = null
                cb?.onCustomViewHidden()
                listener.onNativeFullscreenChanged(false)
            }
        }

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                if (request?.isForMainFrame == false) return false
                val targetUrl = request?.url?.toString() ?: return false
                if (YouTubeUrlParser.isAllowedInWebView(targetUrl)) {
                    return false
                }
                PlaybackDiagnostics.log("WV", "Blocked external URL: $targetUrl")
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!url.isNullOrBlank()) lastKnownUrl = url
                PlaybackDiagnostics.log("WV", "onPageStarted url=$url")
                listener.onLoadingChanged(true, url.orEmpty())
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!url.isNullOrBlank()) lastKnownUrl = url
                PlaybackDiagnostics.log("WV", "onPageFinished url=$url pendingAutoPlay=$pendingAutoPlay")
                listener.onLoadingChanged(false, url.orEmpty())
                injectControllerScript()
                syncLoopStateToJs()
                syncLayoutModeToJs()
                if (pendingAutoPlay) {
                    scheduleAutoPlayTrigger()
                }
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (!url.isNullOrBlank()) lastKnownUrl = url
                PlaybackDiagnostics.log("WV", "doUpdateVisitedHistory url=$url isReload=$isReload")
                injectControllerScript()
                syncLoopStateToJs()
                syncLayoutModeToJs()
                if (pendingAutoPlay) {
                    scheduleAutoPlayTrigger()
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    PlaybackDiagnostics.log(
                        "WV",
                        "onReceivedError code=${error?.errorCode} desc=${error?.description} url=${request.url}",
                    )
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        PlaybackDiagnostics.log("WV", "onAttachedToWindow size=${width}x${height}")
    }

    override fun onDetachedFromWindow() {
        PlaybackDiagnostics.log("WV", "onDetachedFromWindow size=${width}x${height}")
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        PlaybackDiagnostics.log("WV", "onSizeChanged ${ow}x${oh} -> ${w}x${h} (mode=$displayMode)")
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        PlaybackDiagnostics.log("WV", "onWindowFocusChanged hasFocus=$hasWindowFocus")
        super.onWindowFocusChanged(hasWindowFocus)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean {
        when (event?.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        PlaybackDiagnostics.log("WV", "onWindowVisibilityChanged rawVis=$visibility keepBg=$keepPlayingInBackground")
        if (keepPlayingInBackground && !isDestroyedInternal) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        if (keepPlayingInBackground && !isDestroyedInternal) {
            super.onVisibilityChanged(changedView, View.VISIBLE)
        } else {
            super.onVisibilityChanged(changedView, visibility)
        }
    }

    fun attachTo(container: ViewGroup) {
        if (isDestroyedInternal) return
        val currentParent = parent as? ViewGroup
        if (currentParent === container) {
            onResume()
            resumeTimers()
            return
        }
        PlaybackDiagnostics.log("WV", "attachTo moved=${currentParent != null} container=${container.width}x${container.height}")
        currentParent?.removeView(this)
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        container.addView(this)
        onResume()
        resumeTimers()
    }

    fun detachFromParent() {
        val currentParent = parent as? ViewGroup ?: return
        PlaybackDiagnostics.log("WV", "detachFromParent")
        currentParent.removeView(this)
    }

    fun attachNativeFullscreenTo(container: ViewGroup): Boolean {
        val fsView = customFullscreenView ?: return false
        val currentParent = fsView.parent as? ViewGroup
        if (currentParent === container) return true
        currentParent?.removeView(fsView)
        fsView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        container.addView(fsView)
        return true
    }

    fun detachNativeFullscreenView() {
        val fsView = customFullscreenView ?: return
        (fsView.parent as? ViewGroup)?.removeView(fsView)
    }

    fun exitNativeFullscreen() {
        runOnMain {
            if (customFullscreenView != null) {
                detachNativeFullscreenView()
                val cb = customViewCallback
                customViewCallback = null
                customFullscreenView = null
                cb?.onCustomViewHidden()
                listener.onNativeFullscreenChanged(false)
            }
            evalJs("if (document.fullscreenElement && document.exitFullscreen) { document.exitFullscreen().catch(function(){}); }")
        }
    }

    fun setDisplayMode(mode: PlayerDisplayMode) {
        val prev = displayMode
        displayMode = mode
        PlaybackDiagnostics.log("WV", "setDisplayMode $prev -> $mode (wvSize=${width}x${height}, lastPlaying=$lastKnownPlaying)")
        runOnMain {
            if (!isDestroyedInternal) {
                onResume()
                resumeTimers()
                evalJs("window.__smc && window.__smc.setDisplayMode('${mode.name}');")
            }
        }
    }

    fun navigateBackIfPossible(): Boolean {
        if (isDestroyedInternal) return false
        if (canGoBack()) {
            goBack()
            return true
        }
        return false
    }

    fun loadYouTubeInput(input: String, autoPlayOnLoad: Boolean = false) {
        val resolved = YouTubeUrlParser.resolveInput(input)
        pendingAutoPlay = autoPlayOnLoad || isWatchUrl(resolved)
        lastKnownUrl = resolved
        PlaybackDiagnostics.log("WV", "loadYouTubeInput resolved=$resolved autoPlay=$pendingAutoPlay")
        runOnMain {
            if (!isDestroyedInternal) {
                onResume()
                resumeTimers()
                loadUrl(resolved)
            }
        }
    }

    fun togglePlayPause() {
        runOnMain {
            if (isDestroyedInternal) return@runOnMain
            onResume()
            resumeTimers()
            PlaybackDiagnostics.log("WV", "togglePlayPause lastKnownPlaying=$lastKnownPlaying mode=$displayMode")
            if (lastKnownPlaying) {
                pendingAutoPlay = false
                mainHandler.removeCallbacks(autoPlayRetryRunnable)
                evalJs("window.__smc && window.__smc.pause();")
            } else {
                pendingAutoPlay = true
                evalJs("window.__smc && window.__smc.playOrOpenFirst();")
            }
        }
    }

    fun playVideo() {
        runOnMain {
            if (isDestroyedInternal) return@runOnMain
            onResume()
            resumeTimers()
            pendingAutoPlay = true
            PlaybackDiagnostics.log("WV", "playVideo")
            evalJs("window.__smc && window.__smc.playOrOpenFirst();")
        }
    }

    fun pauseVideo() {
        runOnMain {
            pendingAutoPlay = false
            mainHandler.removeCallbacks(autoPlayRetryRunnable)
            PlaybackDiagnostics.log("WV", "pauseVideo")
            evalJs("window.__smc && window.__smc.pause();")
        }
    }

    fun seekBySeconds(deltaSeconds: Int) =
        evalJs("window.__smc && window.__smc.seekBy($deltaSeconds);")

    fun stopVideo() {
        runOnMain {
            pendingAutoPlay = false
            mainHandler.removeCallbacks(autoPlayRetryRunnable)
            PlaybackDiagnostics.log("WV", "stopVideo")
            evalJs("window.__smc && window.__smc.stop();")
        }
    }

    fun requestVideoFullscreen() =
        evalJs("window.__smc && window.__smc.enterVideoFullscreen();")

    fun setLoopEnabled(enabled: Boolean) {
        loopEnabled = enabled
        syncLoopStateToJs()
    }

    fun destroySafely() {
        isDestroyedInternal = true
        keepPlayingInBackground = false
        pendingAutoPlay = false
        mainHandler.removeCallbacks(autoPlayRetryRunnable)
        PlaybackDiagnostics.log("WV", "destroySafely")
        runOnMain {
            exitNativeFullscreen()
            detachFromParent()
            stopLoading()
            loadUrl("about:blank")
            removeJavascriptInterface(JS_BRIDGE_NAME)
            clearHistory()
            destroy()
        }
    }

    private fun scheduleAutoPlayTrigger() {
        mainHandler.removeCallbacks(autoPlayRetryRunnable)
        mainHandler.postDelayed(autoPlayRetryRunnable, 450L)
    }

    private fun isWatchUrl(url: String): Boolean {
        return url.contains("/watch") || url.contains("/shorts/") || url.contains("/live/")
    }

    private fun syncLoopStateToJs() {
        evalJs("window.__smc && window.__smc.setLoop($loopEnabled);")
    }

    private fun syncLayoutModeToJs() {
        evalJs("window.__smc && window.__smc.setDisplayMode('${displayMode.name}');")
    }

    private fun injectControllerScript() {
        evalJs(buildControllerScript(loopEnabled, displayMode.name))
    }

    private fun evalJs(script: String) {
        runOnMain {
            if (!isDestroyedInternal) {
                evaluateJavascript(script, null)
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private inner class JsBridge {
        @JavascriptInterface
        fun onPlaybackUpdate(
            isPlaying: Boolean,
            hasVideo: Boolean,
            title: String?,
            url: String?,
        ) {
            if (lastKnownPlaying != isPlaying) {
                PlaybackDiagnostics.log(
                    "BRIDGE",
                    "playing=$isPlaying hasVideo=$hasVideo mode=$displayMode title=${title?.take(36)}",
                )
            }
            lastKnownPlaying = isPlaying
            if (!url.isNullOrBlank()) lastKnownUrl = url
            if (isPlaying) {
                pendingAutoPlay = false
                mainHandler.removeCallbacks(autoPlayRetryRunnable)
            }
            listener.onPlaybackStateChanged(
                isPlaying = isPlaying,
                hasVideo = hasVideo,
                title = title?.trim().orEmpty(),
                url = url?.trim().orEmpty(),
            )
        }

        @JavascriptInterface
        fun onNavigatingToVideo() {
            PlaybackDiagnostics.log("BRIDGE", "onNavigatingToVideo")
            pendingAutoPlay = true
            mainHandler.post { scheduleAutoPlayTrigger() }
        }

        @JavascriptInterface
        fun onDebugLog(message: String?) {
            if (!message.isNullOrBlank()) {
                PlaybackDiagnostics.log("JS", message)
            }
        }
    }

    companion object {
        private const val JS_BRIDGE_NAME = "SmartMediaBridge"

        private fun buildCleanChromeUserAgent(context: Context): String {
            return try {
                WebSettings.getDefaultUserAgent(context)
                    .replace("; wv)", ")")
                    .replace(Regex("Version/\\d+\\.\\d+\\s+"), "")
            } catch (_: Exception) {
                "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 " +
                    "(KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
            }
        }

        private fun buildControllerScript(initialLoop: Boolean, initialMode: String): String = """
            (function() {
              function dlog(msg) {
                try {
                  if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.onDebugLog) {
                    window.$JS_BRIDGE_NAME.onDebugLog(String(msg));
                  }
                } catch (_) {}
              }

              try {
                Object.defineProperty(document, 'hidden', { configurable: true, get: function() { return false; } });
                Object.defineProperty(document, 'visibilityState', { configurable: true, get: function() { return 'visible'; } });
                Object.defineProperty(document, 'webkitHidden', { configurable: true, get: function() { return false; } });
                Object.defineProperty(document, 'webkitVisibilityState', { configurable: true, get: function() { return 'visible'; } });
              } catch (e) {}

              if (!window.__smcVisibilityGuarded) {
                window.__smcVisibilityGuarded = true;
                ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze'].forEach(function(evt) {
                  window.addEventListener(evt, function(e) {
                    dlog('blocked_evt=' + evt);
                    e.stopImmediatePropagation();
                  }, true);
                  document.addEventListener(evt, function(e) {
                    e.stopImmediatePropagation();
                  }, true);
                });
                window.addEventListener('resize', function() {
                  var v = document.querySelector('video');
                  var r = v ? v.getBoundingClientRect() : null;
                  var rTxt = r ? (Math.round(r.width) + 'x' + Math.round(r.height) + '@' + Math.round(r.top)) : 'no-vid';
                  dlog('win.resize inner=' + window.innerWidth + 'x' + window.innerHeight + ' vidRect=' + rTxt + ' paused=' + (v ? v.paused : 'n/a'));
                });
              }

              function isWatchPage() {
                var p = window.location.pathname || '';
                return p.indexOf('/watch') === 0 || p.indexOf('/shorts') === 0 || p.indexOf('/live') === 0;
              }

              function isStandardWatchPage() {
                var p = window.location.pathname || '';
                return p.indexOf('/watch') === 0 || p.indexOf('/live') === 0;
              }

              var lastAppliedCss = '';
              function applyCleanCss(mode) {
                var styleId = 'smc-clean-youtube-style';
                var styleEl = document.getElementById(styleId);
                if (!styleEl) {
                  styleEl = document.createElement('style');
                  styleEl.id = styleId;
                  (document.head || document.documentElement).appendChild(styleEl);
                }
                var css = 'ytm-pivot-bar-renderer { display: none !important; } ' +
                          'body { padding-bottom: 0 !important; } ';

                if (mode === 'COMPACT' && isStandardWatchPage()) {
                  css += 'html, body { background: #0B1117 !important; overflow: hidden !important; margin: 0 !important; padding: 0 !important; } ' +
                         'ytm-mobile-topbar-renderer, .mobile-topbar-header, ytm-header-bar, ' +
                         'ytm-watch-below-the-player, ytm-single-column-watch-next-results-renderer, ' +
                         'ytm-playlist-panel-renderer, ytm-playlist-panel-header-renderer, .playlist-entrypoint-background { display: none !important; } ' +
                         'ytm-app, .page-container { padding-top: 0 !important; margin-top: 0 !important; } ' +
                         '#player-container-id { top: 0 !important; margin-top: 0 !important; } ';
                } else if (mode === 'FULLSCREEN' && isStandardWatchPage() && document.querySelector('#player-container-id video')) {
                  css += 'html, body { background: #000 !important; overflow: hidden !important; margin: 0 !important; padding: 0 !important; width: 100vw !important; height: 100vh !important; } ' +
                         'ytm-mobile-topbar-renderer, .mobile-topbar-header, ytm-header-bar, ' +
                         'ytm-watch-below-the-player, ytm-single-column-watch-next-results-renderer, ' +
                         'ytm-playlist-panel-renderer, ytm-playlist-panel-header-renderer, ' +
                         'ytm-engagement-panel-section-list-renderer, .watch-below-the-player { display: none !important; } ' +
                         '#player-container-id { position: fixed !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-height: 100vh !important; background: #000 !important; margin: 0 !important; padding: 0 !important; } ' +
                         '#player, #player-api, #movie_player, .html5-video-player, .html5-video-container { width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; top: 0 !important; left: 0 !important; margin: 0 !important; padding: 0 !important; } ' +
                         '#movie_player video, video.html5-main-video { position: fixed !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important; object-fit: contain !important; visibility: visible !important; opacity: 1 !important; } ';
                }

                if (css !== lastAppliedCss) {
                  lastAppliedCss = css;
                  styleEl.textContent = css;
                }
              }

              if (window.__smc) {
                window.__smc.setLoop($initialLoop);
                window.__smc.setDisplayMode('$initialMode');
                window.__smc.report(true);
                return;
              }

              var loopState = $initialLoop;
              var displayMode = '$initialMode';
              var boundVideo = null;
              var lastSignature = '';
              var userPaused = false;

              function getVideo() {
                return document.querySelector('video');
              }

              function getMoviePlayer() {
                return document.getElementById('movie_player');
              }

              function snapVideoInfo(label) {
                var v = getVideo();
                var mp = getMoviePlayer();
                var mpState = 'no-mp';
                if (mp) {
                  mpState = (typeof mp.getPlayerState === 'function') ? String(mp.getPlayerState()) : 'no-api';
                }
                if (!v) return label + ' no-video mp=' + mpState + ' inner=' + window.innerWidth + 'x' + window.innerHeight + ' mode=' + displayMode;
                var r = v.getBoundingClientRect();
                var errTxt = v.error ? ('err=' + v.error.code + ':' + (v.error.message || '')) : 'err=0';
                return label +
                  ' t=' + (v.currentTime ? v.currentTime.toFixed(1) : '0') +
                  ' paused=' + v.paused +
                  ' rs=' + v.readyState +
                  ' ns=' + v.networkState +
                  ' mp=' + mpState +
                  ' ' + errTxt +
                  ' inner=' + window.innerWidth + 'x' + window.innerHeight +
                  ' vid=' + Math.round(r.width) + 'x' + Math.round(r.height) + '@' + Math.round(r.top) +
                  ' mode=' + displayMode +
                  ' userPaused=' + userPaused;
              }

              function getCleanTitle() {
                var titleEl = document.querySelector('h2.slim-video-information-title, .slim-video-metadata-header h2, ytm-slim-video-metadata-section-renderer h2, h1.title');
                var domTitle = titleEl ? (titleEl.innerText || titleEl.textContent || '').trim() : '';
                if (domTitle) return domTitle;
                var docTitle = (document.title || '').replace(/\s*-\s*YouTube\s*$/i, '').trim();
                if (!docTitle || docTitle.toLowerCase() === 'youtube') return '';
                return docTitle;
              }

              function isCurrentlyPlaying() {
                var v = getVideo();
                if (v && !v.paused && !v.ended) return true;
                var mp = getMoviePlayer();
                if (mp && typeof mp.getPlayerState === 'function') {
                  try {
                    var st = mp.getPlayerState();
                    if (st === 1 || st === 3) return true;
                  } catch (_) {}
                }
                return false;
              }

              function report(force) {
                var v = getVideo();
                var hasVideo = !!v && (v.readyState > 0 || !!v.src || v.duration > 0 || isWatchPage());
                var playing = isCurrentlyPlaying();
                var title = getCleanTitle();
                var href = window.location.href || '';
                var sig = playing + '|' + hasVideo + '|' + title + '|' + href;
                if (!force && sig === lastSignature) return;
                lastSignature = sig;
                if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.onPlaybackUpdate) {
                  window.$JS_BRIDGE_NAME.onPlaybackUpdate(playing, hasVideo, title, href);
                }
              }

              function unmuteAndPlay(reason) {
                userPaused = false;
                var mp = getMoviePlayer();
                var hasMpPlay = !!(mp && typeof mp.playVideo === 'function');
                dlog(snapVideoInfo('unmuteAndPlay(' + (reason || 'manual') + ') hasMpPlay=' + hasMpPlay));

                if (hasMpPlay) {
                  try {
                    if (typeof mp.unMute === 'function') mp.unMute();
                    if (typeof mp.setVolume === 'function') mp.setVolume(100);
                    mp.playVideo();
                  } catch (e) {
                    dlog('mp.playVideo threw: ' + e);
                  }
                  setTimeout(function() {
                    if (userPaused) return;
                    var v = getVideo();
                    if (v && v.paused && !v.ended && !v.error) {
                      dlog(snapVideoInfo('fallback_v_play_after_mp'));
                      try {
                        v.muted = false;
                        v.volume = 1.0;
                        var p = v.play();
                        if (p && p.catch) {
                          p.catch(function(err) { dlog('v.play REJECT: ' + err); });
                        }
                      } catch (e) {
                        dlog('v.play threw: ' + e);
                      }
                    }
                    report(true);
                  }, 380);
                  return;
                }

                var v = getVideo();
                if (v && !v.error) {
                  try {
                    v.muted = false;
                    v.volume = 1.0;
                    if (v.paused || v.ended) {
                      var p = v.play();
                      if (p && p.catch) {
                        p.catch(function(err) { dlog('v.play REJECT: ' + err); });
                      }
                    }
                  } catch (e) {
                    dlog('v.play threw: ' + e);
                  }
                }
                setTimeout(function() { report(true); }, 250);
              }

              function openFirstVideoResult() {
                var selectors = [
                  'ytm-video-with-context-renderer a[href*="/watch?v="]',
                  'ytm-compact-video-renderer a[href*="/watch?v="]',
                  'a.media-item-thumbnail-container[href*="/watch?v="]',
                  'a[href*="/watch?v="]'
                ];
                for (var i = 0; i < selectors.length; i++) {
                  var link = document.querySelector(selectors[i]);
                  if (link && link.href) {
                    dlog('openFirstVideoResult -> ' + link.href);
                    if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.onNavigatingToVideo) {
                      window.$JS_BRIDGE_NAME.onNavigatingToVideo();
                    }
                    try {
                      link.click();
                    } catch (_) {
                      window.location.href = link.href;
                    }
                    return true;
                  }
                }
                return false;
              }

              function handleEnded(e) {
                var v = e.target || getVideo();
                if (!v) return;
                dlog(snapVideoInfo('evt.ended loop=' + loopState));
                if (loopState) {
                  try {
                    e.stopImmediatePropagation();
                  } catch (_) {}
                  v.currentTime = 0;
                  var p = v.play();
                  if (p && p.catch) p.catch(function(err){ dlog('loop play REJECT: ' + err); });
                }
                report(true);
              }

              function handleTimeUpdate(e) {
                var v = e.target || getVideo();
                if (!v || !loopState) return;
                if (v.duration && isFinite(v.duration) && v.duration > 1.5 && (v.duration - v.currentTime) <= 0.35) {
                  v.currentTime = 0;
                  var p = v.play();
                  if (p && p.catch) p.catch(function(){});
                }
              }

              function bindVideoIfNeeded() {
                applyCleanCss(displayMode);
                var v = getVideo();
                if (v && v !== boundVideo) {
                  boundVideo = v;
                  v.loop = loopState;
                  dlog(snapVideoInfo('bindVideo'));
                  v.addEventListener('play', function() {
                    userPaused = false;
                    dlog(snapVideoInfo('evt.play'));
                    report(false);
                  });
                  v.addEventListener('playing', function() {
                    dlog(snapVideoInfo('evt.playing'));
                    report(false);
                  });
                  v.addEventListener('pause', function() {
                    dlog(snapVideoInfo('evt.pause'));
                    report(false);
                  });
                  v.addEventListener('waiting', function() {
                    dlog(snapVideoInfo('evt.waiting'));
                  });
                  v.addEventListener('stalled', function() {
                    dlog(snapVideoInfo('evt.stalled'));
                  });
                  v.addEventListener('error', function() {
                    dlog(snapVideoInfo('evt.error'));
                  });
                  v.addEventListener('abort', function() {
                    dlog(snapVideoInfo('evt.abort'));
                  });
                  v.addEventListener('emptied', function() {
                    dlog(snapVideoInfo('evt.emptied'));
                  });
                  v.addEventListener('loadedmetadata', function() { report(false); });
                  v.addEventListener('ended', handleEnded, true);
                  v.addEventListener('timeupdate', handleTimeUpdate);
                  report(false);
                } else if (v) {
                  if (v.loop !== loopState) v.loop = loopState;
                  report(false);
                } else {
                  report(false);
                }
              }

              window.__smc = {
                setLoop: function(enabled) {
                  loopState = !!enabled;
                  var v = getVideo();
                  if (v) v.loop = loopState;
                },
                setDisplayMode: function(mode) {
                  var prevMode = displayMode;
                  var wasPlaying = isCurrentlyPlaying();
                  displayMode = mode || 'COMPACT';
                  if (prevMode !== displayMode) {
                    dlog(snapVideoInfo('setDisplayMode ' + prevMode + '->' + displayMode + ' wasPlaying=' + wasPlaying));
                  }
                  applyCleanCss(displayMode);
                  if (displayMode !== 'EXPANDED' && isStandardWatchPage()) {
                    window.scrollTo(0, 0);
                  }
                  if (prevMode !== displayMode && wasPlaying && !userPaused && isWatchPage()) {
                    setTimeout(function() {
                      var v = getVideo();
                      dlog(snapVideoInfo('postModeCheck_300ms'));
                      if (v && v.paused && !v.ended && !v.error && !userPaused) {
                        unmuteAndPlay('modeChangeResume');
                      }
                    }, 300);
                  }
                },
                enterVideoFullscreen: function() {
                  var fsBtn = document.querySelector('button.fullscreen-icon, button[aria-label*="fullscreen" i], button[aria-label*="ecran complet" i], .ytp-fullscreen-button');
                  if (fsBtn) {
                    fsBtn.click();
                    return;
                  }
                  var v = getVideo();
                  if (v) {
                    if (v.requestFullscreen) v.requestFullscreen().catch(function(){});
                    else if (v.webkitEnterFullscreen) v.webkitEnterFullscreen();
                  }
                },
                play: function() {
                  unmuteAndPlay('play');
                },
                playOrOpenFirst: function() {
                  if (isWatchPage()) {
                    unmuteAndPlay('playOrOpenFirst');
                  } else {
                    if (!openFirstVideoResult()) {
                      unmuteAndPlay('playOrOpenFirst_noLink');
                    }
                  }
                },
                pause: function() {
                  userPaused = true;
                  dlog(snapVideoInfo('cmd.pause'));
                  var mp = getMoviePlayer();
                  if (mp && typeof mp.pauseVideo === 'function') {
                    try { mp.pauseVideo(); } catch (_) {}
                  } else {
                    var v = getVideo();
                    if (v) v.pause();
                  }
                  setTimeout(function() { report(true); }, 200);
                },
                togglePlayPause: function() {
                  if (isCurrentlyPlaying()) {
                    window.__smc.pause();
                  } else {
                    window.__smc.playOrOpenFirst();
                  }
                },
                seekBy: function(delta) {
                  var v = getVideo();
                  if (!v) return;
                  var target = (v.currentTime || 0) + delta;
                  if (target < 0) target = 0;
                  if (v.duration && isFinite(v.duration) && target > v.duration) {
                    target = Math.max(0, v.duration - 0.5);
                  }
                  v.currentTime = target;
                  report(true);
                },
                stop: function() {
                  userPaused = true;
                  dlog(snapVideoInfo('cmd.stop'));
                  var mp = getMoviePlayer();
                  if (mp && typeof mp.pauseVideo === 'function') {
                    try { mp.pauseVideo(); } catch (_) {}
                  }
                  var v = getVideo();
                  if (v) {
                    v.pause();
                    v.currentTime = 0;
                  }
                  setTimeout(function() { report(true); }, 200);
                },
                report: report
              };

              bindVideoIfNeeded();
              setInterval(bindVideoIfNeeded, 2000);
            })();
        """.trimIndent()
    }
}
