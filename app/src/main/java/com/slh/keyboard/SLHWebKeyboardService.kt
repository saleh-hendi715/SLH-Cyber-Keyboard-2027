package com.slh.keyboard

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout

class SLHWebKeyboardService : InputMethodService() {

    private var imeWebView: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreateInputView(): View {
        val container = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#171C2B"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val density = resources.displayMetrics.density
        val kbHeightPx = (390 * density).toInt()

        val webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                kbHeightPx
            )
            setBackgroundColor(Color.parseColor("#171C2B"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest?) {
                    request?.grant(request.resources)
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val bridgeScript = """
                        (function() {
                            var style = document.createElement('style');
                            style.innerHTML = '.brandbar, .demo, .bottom-line { display: none !important; } body { padding: 0 !important; display: block !important; min-height: auto !important; } .app { border-radius: 0 !important; border: 0 !important; box-shadow: none !important; min-height: auto !important; } .keyboard { padding-top: 6px !important; }';
                            document.head.appendChild(style);
                            var ed = document.getElementById('editor');
                            if (ed && !ed._slhHooked) {
                                ed._slhHooked = true;
                                ed.setRangeText = function(replacement, start, end) {
                                    if (replacement === '') {
                                        window.SLHBridge.deleteChar();
                                    } else {
                                        window.SLHBridge.commitText(replacement);
                                    }
                                };
                            }
                        })();
                    """.trimIndent()
                    view?.evaluateJavascript(bridgeScript, null)
                }
            }
            addJavascriptInterface(ImeBridge(), "SLHBridge")
            loadUrl("file:///android_asset/index.html")
        }

        imeWebView = webView
        container.addView(webView)
        return container
    }

    inner class ImeBridge {
        @JavascriptInterface
        fun commitText(text: String) {
            val ic = currentInputConnection ?: return
            if (text == "\n") {
                val editorAction = currentInputEditorInfo?.imeOptions?.and(android.view.inputmethod.EditorInfo.IME_MASK_ACTION) ?: 0
                if (editorAction != android.view.inputmethod.EditorInfo.IME_ACTION_NONE &&
                    editorAction != android.view.inputmethod.EditorInfo.IME_ACTION_UNSPECIFIED
                ) {
                    ic.performEditorAction(editorAction)
                } else {
                    ic.commitText("\n", 1)
                }
            } else {
                ic.commitText(text, 1)
            }
        }

        @JavascriptInterface
        fun deleteChar() {
            val ic = currentInputConnection ?: return
            val selected = ic.getSelectedText(0)
            if (!selected.isNullOrEmpty()) {
                ic.commitText("", 1)
            } else {
                ic.deleteSurroundingText(1, 0)
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
            }
        }

        @JavascriptInterface
        fun copyText(text: String) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("SLH", text))
        }
    }
}
