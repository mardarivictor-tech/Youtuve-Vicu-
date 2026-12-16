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

/**
 * Custom WebView engineered for uninterrupted background YouTube audio playback,
 * smooth embedded scrolling, clean compact framing, and native HTML5 fullscreen support.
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
    private var compactMode: Boolean = true

    @Volatile
    private var isDestroyedInternal: Boolean = false

    private var customFullscreenView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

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
                listener.onLoadingChanged(true, url.orEmpty())
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                listener.onLoadingChanged(false, url.orEmpty())
                injectControllerScript()
                syncLoopStateToJs()
                syncLayoutModeToJs()
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                syncLoopStateToJs()
                syncLayoutModeToJs()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent?): Boolean {
        // Prevent parent Compose verticalScroll from hijacking scrolling inside YouTube results
        if (event?.action == MotionEvent.ACTION_DOWN || event?.action == MotionEvent.ACTION_MOVE) {
            parent?.requestDisallowInterceptTouchEvent(true)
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
        if (currentParent === container) return
        currentParent?.removeView(this)
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        container.addView(this)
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

    fun setCompactMode(compact: Boolean) {
        compactMode = compact
        syncLayoutModeToJs()
    }

    fun navigateBackIfPossible(): Boolean {
        if (isDestroyedInternal) return false
        if (canGoBack()) {
            goBack()
            return true
        }
        return false
    }

    fun loadYouTubeInput(input: String) {
        val resolved = YouTubeUrlParser.resolveInput(input)
        runOnMain {
            if (!isDestroyedInternal) {
                loadUrl(resolved)
            }
        }
    }

    fun togglePlayPause() = evalJs("window.__smc && window.__smc.togglePlayPause();")

    fun playVideo() = evalJs("window.__smc && window.__smc.play();")

    fun pauseVideo() = evalJs("window.__smc && window.__smc.pause();")

    fun seekBySeconds(deltaSeconds: Int) =
        evalJs("window.__smc && window.__smc.seekBy($deltaSeconds);")

    fun stopVideo() = evalJs("window.__smc && window.__smc.stop();")

    fun requestVideoFullscreen() =
        evalJs("window.__smc && window.__smc.enterVideoFullscreen();")

    fun setLoopEnabled(enabled: Boolean) {
        loopEnabled = enabled
        syncLoopStateToJs()
    }

    fun destroySafely() {
        isDestroyedInternal = true
        keepPlayingInBackground = false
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

    private fun syncLoopStateToJs() {
        evalJs("window.__smc && window.__smc.setLoop($loopEnabled);")
    }

    private fun syncLayoutModeToJs() {
        evalJs("window.__smc && window.__smc.setCompactMode($compactMode);")
    }

    private fun injectControllerScript() {
        evalJs(buildControllerScript(loopEnabled, compactMode))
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
            listener.onPlaybackStateChanged(
                isPlaying = isPlaying,
                hasVideo = hasVideo,
                title = title?.trim().orEmpty(),
                url = url?.trim().orEmpty(),
            )
        }
    }

    companion object {
        private const val JS_BRIDGE_NAME = "SmartMediaBridge"
        private const val MOBILE_CHROME_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"

        private fun buildControllerScript(initialLoop: Boolean, initialCompact: Boolean): String = """
            (function() {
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
                    e.stopImmediatePropagation();
                  }, true);
                  document.addEventListener(evt, function(e) {
                    e.stopImmediatePropagation();
                  }, true);
                });
              }

              function applyCleanCss(isCompact) {
                var styleId = 'smc-clean-youtube-style';
                var styleEl = document.getElementById(styleId);
                if (!styleEl) {
                  styleEl = document.createElement('style');
                  styleEl.id = styleId;
                  (document.head || document.documentElement).appendChild(styleEl);
                }
                var isWatch = (window.location.pathname || '').indexOf('/watch') === 0;
                var css = 'ytm-pivot-bar-renderer { display: none !important; } ' +
                          'body { padding-bottom: 0 !important; } ';
                if (isCompact && isWatch) {
                  css += 'ytm-mobile-topbar-renderer, .mobile-topbar-header { display: none !important; } ' +
                         '#player-container-id, .player-container { top: 0 !important; margin-top: 0 !important; } ' +
                         'ytm-watch { padding-top: 0 !important; } ';
                }
                styleEl.textContent = css;
              }

              if (window.__smc) {
                window.__smc.setLoop($initialLoop);
                window.__smc.setCompactMode($initialCompact);
                window.__smc.report(true);
                return;
              }

              var loopState = $initialLoop;
              var compactState = $initialCompact;
              var boundVideo = null;
              var lastSignature = '';

              function getVideo() {
                return document.querySelector('video');
              }

              function getCleanTitle() {
                var titleEl = document.querySelector('h2.slim-video-information-title, .slim-video-metadata-header h2, ytm-slim-video-metadata-section-renderer h2, h1.title');
                var domTitle = titleEl ? (titleEl.innerText || titleEl.textContent || '').trim() : '';
                if (domTitle) return domTitle;
                var docTitle = (document.title || '').replace(/\s*-\s*YouTube\s*$/i, '').trim();
                if (!docTitle || docTitle.toLowerCase() === 'youtube') return '';
                return docTitle;
              }

              function report(force) {
                var v = getVideo();
                var hasVideo = !!v && (v.readyState > 0 || !!v.src || v.duration > 0);
                var playing = !!v && !v.paused && !v.ended && v.readyState > 1;
                var title = getCleanTitle();
                var href = window.location.href || '';
                var sig = playing + '|' + hasVideo + '|' + title + '|' + href;
                if (!force && sig === lastSignature) return;
                lastSignature = sig;
                if (window.$JS_BRIDGE_NAME && window.$JS_BRIDGE_NAME.onPlaybackUpdate) {
                  window.$JS_BRIDGE_NAME.onPlaybackUpdate(playing, hasVideo, title, href);
                }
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
                applyCleanCss(compactState);
                var v = getVideo();
                if (v && v !== boundVideo) {
                  boundVideo = v;
                  v.loop = loopState;
                  v.addEventListener('play', function() { report(false); });
                  v.addEventListener('pause', function() { report(false); });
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
                setCompactMode: function(isCompact) {
                  compactState = !!isCompact;
                  applyCleanCss(compactState);
                  if (compactState && (window.location.pathname || '').indexOf('/watch') === 0) {
                    window.scrollTo(0, 0);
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
                  var v = getVideo();
                  if (v) {
                    var p = v.play();
                    if (p && p.catch) p.catch(function(){});
                  } else {
                    var btn = document.querySelector('.ytp-large-play-button, button[aria-label*="Play"], button[aria-label*="Redă"]');
                    if (btn) btn.click();
                  }
                  setTimeout(function() { report(true); }, 180);
                },
                pause: function() {
                  var v = getVideo();
                  if (v) v.pause();
                  setTimeout(function() { report(true); }, 180);
                },
                togglePlayPause: function() {
                  var v = getVideo();
                  if (!v) {
                    var btn = document.querySelector('.ytp-large-play-button, button[aria-label*="Play"], button[aria-label*="Redă"]');
                    if (btn) btn.click();
                    return;
                  }
                  if (v.paused || v.ended) {
                    var p = v.play();
                    if (p && p.catch) p.catch(function(){});
                  } else {
                    v.pause();
                  }
                  setTimeout(function() { report(true); }, 180);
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
                  var v = getVideo();
                  if (v) {
                    v.pause();
                    v.currentTime = 0;
                  }
                  setTimeout(function() { report(true); }, 180);
                },
                report: report
              };

              bindVideoIfNeeded();
              setInterval(bindVideoIfNeeded, 2000);
            })();
        """.trimIndent()
    }
}
