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
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
            evalJs("window.__smc && window.__smc.playOrOpenFirst();")
        }
    }

    init {
        setBackgroundColor(Color.parseColor("#0B1117"))
        isVerticalScrollBarEnabled = true
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER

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
            userAgentString = MOBILE_CHROME_USER_AGENT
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

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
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
                val targetUrl = request?.url?.toString() ?: return false
                if (YouTubeUrlParser.isAllowedInWebView(targetUrl)) {
                    return false
                }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!url.isNullOrBlank()) lastKnownUrl = url
                listener.onLoadingChanged(true, url.orEmpty())
                injectControllerScript()
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                super.onPageCommitVisible(view, url)
                if (!url.isNullOrBlank()) lastKnownUrl = url
                injectControllerScript()
                syncLoopStateToJs()
                syncLayoutModeToJs()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!url.isNullOrBlank()) lastKnownUrl = url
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
                injectControllerScript()
                syncLoopStateToJs()
                syncLayoutModeToJs()
                if (pendingAutoPlay) {
                    scheduleAutoPlayTrigger()
                }
            }
        }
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
        displayMode = mode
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
        runOnMain {
            if (!isDestroyedInternal) {
                onResume()
                resumeTimers()
                evalJs("window.__smc && window.__smc.prepareNavigation();")
                loadUrl(resolved)
            }
        }
    }

    fun togglePlayPause() {
        runOnMain {
            if (isDestroyedInternal) return@runOnMain
            onResume()
            resumeTimers()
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
            evalJs("window.__smc && window.__smc.playOrOpenFirst();")
        }
    }

    fun pauseVideo() {
        runOnMain {
            pendingAutoPlay = false
            mainHandler.removeCallbacks(autoPlayRetryRunnable)
            evalJs("window.__smc && window.__smc.pause();")
        }
    }

    fun seekBySeconds(deltaSeconds: Int) =
        evalJs("window.__smc && window.__smc.seekBy($deltaSeconds);")

    fun stopVideo() {
        runOnMain {
            pendingAutoPlay = false
            mainHandler.removeCallbacks(autoPlayRetryRunnable)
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
        mainHandler.postDelayed(autoPlayRetryRunnable, 350L)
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
            pendingAutoPlay = true
            mainHandler.post { scheduleAutoPlayTrigger() }
        }
    }

    companion object {
        private const val JS_BRIDGE_NAME = "SmartMediaBridge"
        private const val MOBILE_CHROME_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"

        private fun buildControllerScript(initialLoop: Boolean, initialMode: String): String = """
            (function() {
              try {
                Object.defineProperty(document, 'hidden', { configurable: true, get: function() { return false; } });
                Object.defineProperty(document, 'visibilityState', { configurable: true, get: function() { return 'visible'; } });
                Object.defineProperty(document, 'webkitHidden', { configurable: true, get: function() { return false; } });
                Object.defineProperty(document, 'webkitVisibilityState', { configurable: true, get: function() { return 'visible'; } });
                document.hasFocus = function() { return true; };
              } catch (e) {}

              if (!window.__smcVisibilityGuarded) {
                window.__smcVisibilityGuarded = true;
                ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze', 'blur'].forEach(function(evt) {
                  window.addEventListener(evt, function(e) {
                    e.stopImmediatePropagation();
                  }, true);
                  document.addEventListener(evt, function(e) {
                    e.stopImmediatePropagation();
                  }, true);
                });
              }

              // Track ONLY real human finger touches inside WebView synchronously in capture phase
              if (!window.__smcTouchGuarded) {
                window.__smcTouchGuarded = true;
                window.__smcLastTouchMs = 0;
                ['touchstart', 'pointerdown', 'click'].forEach(function(evt) {
                  document.addEventListener(evt, function(e) {
                    if (e && e.isTrusted) {
                      window.__smcLastTouchMs = Date.now();
                    }
                  }, true);
                });
              }

              // Block YouTube JS from spontaneously calling video.pause() on resize / compact mode / background
              if (typeof HTMLMediaElement !== 'undefined' && !HTMLMediaElement.prototype.__smcNativePause) {
                HTMLMediaElement.prototype.__smcNativePause = HTMLMediaElement.prototype.pause;
                HTMLMediaElement.prototype.pause = function() {
                  var now = Date.now();
                  var inModeTransition = now < (window.__smcModeTransitionUntil || 0);
                  var recentTrustedTouch = !inModeTransition && (now - (window.__smcLastTouchMs || 0) < 900);
                  if (
                    window.__smcAllowPause ||
                    window.__smcUserPaused ||
                    !window.__smcWantPlaying ||
                    recentTrustedTouch ||
                    this.ended ||
                    this.readyState === 0
                  ) {
                    return HTMLMediaElement.prototype.__smcNativePause.apply(this, arguments);
                  }
                  // Swallow spontaneous YouTube auto-pause!
                  return undefined;
                };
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
                  // Hide ONLY header & below-player clutter so YouTube's OWN responsive 16:9 video fills our 16:9 box naturally (zero black-screen risk)
                  css += 'html, body { background: #0B1117 !important; overflow: hidden !important; margin: 0 !important; padding: 0 !important; } ' +
                         'ytm-mobile-topbar-renderer, .mobile-topbar-header, ytm-header-bar, ' +
                         'ytm-watch-below-the-player, ytm-single-column-watch-next-results-renderer, ' +
                         'ytm-playlist-panel-renderer, ytm-playlist-panel-header-renderer, .playlist-entrypoint-background { display: none !important; } ' +
                         'ytm-app, .page-container { padding-top: 0 !important; margin-top: 0 !important; } ' +
                         '#player-container-id { top: 0 !important; margin-top: 0 !important; } ';
                } else if (mode === 'FULLSCREEN' && isStandardWatchPage() && document.querySelector('#player-container-id video')) {
                  // Use strictly viewport units (vw/vh) — NEVER percentage heights that can collapse to 0px!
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
              var lastResumeAttemptMs = 0;
              var lastObservedHref = window.location.href || '';
              window.__smcUserPaused = false;
              window.__smcWantPlaying = false;
              window.__smcAllowPause = false;
              window.__smcModeTransitionUntil = 0;

              function getVideo() {
                return document.querySelector('video');
              }

              function getMoviePlayer() {
                return document.getElementById('movie_player');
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

              function clickNonToggleStartOverlay() {
                var selectors = [
                  '.ytp-large-play-button',
                  '.ytp-cued-thumbnail-overlay'
                ];
                for (var i = 0; i < selectors.length; i++) {
                  var btn = document.querySelector(selectors[i]);
                  if (btn && btn.offsetParent !== null) {
                    try { btn.click(); } catch (_) {}
                    return true;
                  }
                }
                return false;
              }

              function unmuteAndPlay() {
                window.__smcUserPaused = false;
                window.__smcWantPlaying = true;
                window.__smcAllowPause = false;

                var mp = getMoviePlayer();
                if (mp) {
                  try {
                    if (typeof mp.unMute === 'function') mp.unMute();
                    if (typeof mp.setVolume === 'function') mp.setVolume(100);
                    if (typeof mp.playVideo === 'function') mp.playVideo();
                  } catch (_) {}
                }
                var unmuteBtn = document.querySelector('.ytp-unmute, button[aria-label*="Unmute" i], button[aria-label*="Sunet" i]');
                if (unmuteBtn && unmuteBtn.offsetParent !== null) {
                  try { unmuteBtn.click(); } catch (_) {}
                }
                var v = getVideo();
                if (v) {
                  try {
                    v.muted = false;
                    v.volume = 1.0;
                    if (v.paused || v.ended) {
                      var p = v.play();
                      if (p && p.catch) {
                        p.catch(function() {
                          if (v.paused && v.currentTime === 0) {
                            clickNonToggleStartOverlay();
                          }
                        });
                      }
                    }
                  } catch (_) {}
                } else {
                  clickNonToggleStartOverlay();
                }
                setTimeout(function() { report(true); }, 200);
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

              function handlePause(e) {
                var v = e.target || getVideo();
                var now = Date.now();
                var inModeTransition = now < (window.__smcModeTransitionUntil || 0);
                var recentTrustedTouch = !inModeTransition && (now - (window.__smcLastTouchMs || 0) < 900);

                if (window.__smcAllowPause || window.__smcUserPaused) {
                  report(false);
                  return;
                }
                if (recentTrustedTouch) {
                  window.__smcUserPaused = true;
                  window.__smcWantPlaying = false;
                  report(false);
                  return;
                }
                // Counteract any Chromium-level or unexpected pause while user wants playback active
                if (window.__smcWantPlaying && v && !v.ended && isWatchPage()) {
                  if (now - lastResumeAttemptMs >= 300) {
                    lastResumeAttemptMs = now;
                    setTimeout(function() {
                      if (window.__smcWantPlaying && !window.__smcUserPaused && v && v.paused && !v.ended) {
                        try {
                          var p = v.play();
                          if (p && p.catch) p.catch(function(){});
                        } catch (_) {}
                      }
                    }, 120);
                  }
                  return;
                }
                report(false);
              }

              function handleEnded(e) {
                var v = e.target || getVideo();
                if (!v) return;
                if (loopState) {
                  try {
                    e.stopImmediatePropagation();
                  } catch (_) {}
                  v.currentTime = 0;
                  var p = v.play();
                  if (p && p.catch) p.catch(function(){});
                } else {
                  window.__smcWantPlaying = false;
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
                var currentHref = window.location.href || '';
                if (currentHref !== lastObservedHref) {
                  lastObservedHref = currentHref;
                  if (isWatchPage()) {
                    window.__smcUserPaused = false;
                  }
                }

                applyCleanCss(displayMode);
                var v = getVideo();
                if (v && v !== boundVideo) {
                  boundVideo = v;
                  v.loop = loopState;
                  v.addEventListener('play', function() {
                    window.__smcUserPaused = false;
                    window.__smcWantPlaying = true;
                    window.__smcAllowPause = false;
                    report(false);
                  });
                  v.addEventListener('playing', function() {
                    window.__smcUserPaused = false;
                    window.__smcWantPlaying = true;
                    report(false);
                  });
                  v.addEventListener('pause', handlePause);
                  v.addEventListener('loadedmetadata', function() { report(false); });
                  v.addEventListener('ended', handleEnded, true);
                  v.addEventListener('timeupdate', handleTimeUpdate);
                  report(false);
                } else if (v) {
                  if (v.loop !== loopState) v.loop = loopState;
                  // Gentle watchdog if playback was interrupted externally while user still wants playback
                  if (window.__smcWantPlaying && !window.__smcUserPaused && isWatchPage() && v.paused && !v.ended && v.readyState >= 2) {
                    var now = Date.now();
                    if (now - lastResumeAttemptMs >= 800) {
                      lastResumeAttemptMs = now;
                      try {
                        var p = v.play();
                        if (p && p.catch) p.catch(function(){});
                      } catch (_) {}
                    }
                  }
                  report(false);
                } else {
                  report(false);
                }
              }

              window.__smc = {
                prepareNavigation: function() {
                  window.__smcAllowPause = true;
                  window.__smcWantPlaying = false;
                  setTimeout(function() { window.__smcAllowPause = false; }, 600);
                },
                setLoop: function(enabled) {
                  loopState = !!enabled;
                  var v = getVideo();
                  if (v) v.loop = loopState;
                },
                setDisplayMode: function(mode) {
                  var prevMode = displayMode;
                  displayMode = mode || 'COMPACT';
                  if (prevMode !== displayMode) {
                    // Prevent a prior tap in Expanded/Compact from being misclassified as a manual pause during resize
                    window.__smcLastTouchMs = 0;
                    window.__smcModeTransitionUntil = Date.now() + 2500;
                    var v = getVideo();
                    if (v && !v.paused && !v.ended) {
                      window.__smcWantPlaying = true;
                      window.__smcUserPaused = false;
                    }
                  }
                  applyCleanCss(displayMode);
                  if (displayMode !== 'EXPANDED' && isStandardWatchPage()) {
                    window.scrollTo(0, 0);
                  }
                  if (window.__smcWantPlaying && !window.__smcUserPaused && isWatchPage()) {
                    setTimeout(function() {
                      var vid = getVideo();
                      if (vid && vid.paused && !vid.ended && window.__smcWantPlaying && !window.__smcUserPaused) {
                        unmuteAndPlay();
                      }
                    }, 220);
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
                  unmuteAndPlay();
                },
                playOrOpenFirst: function() {
                  if (isWatchPage()) {
                    unmuteAndPlay();
                  } else {
                    if (!openFirstVideoResult()) {
                      unmuteAndPlay();
                    }
                  }
                },
                pause: function() {
                  window.__smcUserPaused = true;
                  window.__smcWantPlaying = false;
                  window.__smcAllowPause = true;
                  var mp = getMoviePlayer();
                  if (mp && typeof mp.pauseVideo === 'function') {
                    try { mp.pauseVideo(); } catch (_) {}
                  }
                  var v = getVideo();
                  if (v) {
                    if (HTMLMediaElement.prototype.__smcNativePause) {
                      HTMLMediaElement.prototype.__smcNativePause.call(v);
                    } else {
                      v.pause();
                    }
                  }
                  setTimeout(function() {
                    window.__smcAllowPause = false;
                    report(true);
                  }, 250);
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
                  window.__smcUserPaused = true;
                  window.__smcWantPlaying = false;
                  window.__smcAllowPause = true;
                  var mp = getMoviePlayer();
                  if (mp && typeof mp.pauseVideo === 'function') {
                    try { mp.pauseVideo(); } catch (_) {}
                  }
                  var v = getVideo();
                  if (v) {
                    if (HTMLMediaElement.prototype.__smcNativePause) {
                      HTMLMediaElement.prototype.__smcNativePause.call(v);
                    } else {
                      v.pause();
                    }
                    v.currentTime = 0;
                  }
                  setTimeout(function() {
                    window.__smcAllowPause = false;
                    report(true);
                  }, 250);
                },
                report: report
              };

              bindVideoIfNeeded();
              setInterval(bindVideoIfNeeded, 1500);
            })();
        """.trimIndent()
    }
}
