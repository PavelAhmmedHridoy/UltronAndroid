package com.ultron.app;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Lets the agent RUN what it builds: opens a web page in a real (hidden) browser engine, optionally runs the
 * agent's own JavaScript (click buttons, read results) and reports console errors, failed loads, blank pages.
 */

final class PageTester extends PageTesterP1 {
    static Report test(Context ctx, final File page, final String script) {
        final Context app = ctx.getApplicationContext();
        final List<String> console = Collections.synchronizedList(new ArrayList<String>());
        final List<String> failed = Collections.synchronizedList(new ArrayList<String>());
        final String[] scriptResult = {""};
        final String[] inspect = {""};
        final WebView[] holder = new WebView[1];
        final CountDownLatch latch = new CountDownLatch(1);
        final Handler main = new Handler(Looper.getMainLooper());

        main.post(new Runnable() {
            @Override
            public void run() {
                try {
                    final WebView wv = new WebView(app);
                    holder[0] = wv;
                    WebSettings s = wv.getSettings();
                    s.setJavaScriptEnabled(true);
                    s.setDomStorageEnabled(true);
                    s.setAllowFileAccess(true);
                    s.setAllowFileAccessFromFileURLs(true);
                    s.setMediaPlaybackRequiresUserGesture(false);
                    wv.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY));
                    wv.layout(0, 0, 1080, 1920);

                    final Runnable finish = new Runnable() {
                        @Override
                        public void run() {
                            wv.evaluateJavascript(INSPECT, new ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String v) {
                                    inspect[0] = unquote(v);
                                    latch.countDown();
                                }
                            });
                        }
                    };
                    final Runnable chain = new Runnable() {
                        @Override
                        public void run() {
                            if (script == null || script.trim().isEmpty()) {
                                finish.run();
                                return;
                            }
                            String w = "(function(){try{var __f=function(){" + script + "\n};var __r=__f();"
                                + "if(__r===undefined)return 'undefined';"
                                + "return typeof __r==='string'?__r:JSON.stringify(__r);}"
                                + "catch(e){return 'SCRIPT ERROR: '+(e&&e.message?e.message:e);}})()";
                            wv.evaluateJavascript(w, new ValueCallback<String>() {
                                @Override
                                public void onReceiveValue(String v) {
                                    scriptResult[0] = unquote(v);
                                    main.postDelayed(finish, 800);
                                }
                            });
                        }
                    };

                    wv.setWebChromeClient(new WebChromeClient() {
                        @Override
                        public boolean onConsoleMessage(ConsoleMessage m) {
                            ConsoleMessage.MessageLevel lv = m.messageLevel();
                            String tag = lv == ConsoleMessage.MessageLevel.ERROR ? "ERROR"
                                : (lv == ConsoleMessage.MessageLevel.WARNING ? "warn" : "log");
                            if (console.size() < 40) {
                                console.add("[" + tag + "] " + m.message() + " (" + shortName(m.sourceId()) + ":" + m.lineNumber() + ")");
                            }
                            return true;
                        }

                        @Override
                        public boolean onJsAlert(WebView v, String url, String message, JsResult r) {
                            console.add("[alert] " + message);
                            r.confirm();
                            return true;
                        }

                        @Override
                        public boolean onJsConfirm(WebView v, String url, String message, JsResult r) {
                            console.add("[confirm] " + message);
                            r.confirm();
                            return true;
                        }

                        @Override
                        public boolean onJsPrompt(WebView v, String url, String message, String def, JsPromptResult r) {
                            console.add("[prompt] " + message);
                            r.confirm(def == null ? "" : def);
                            return true;
                        }
                    });
                    wv.setWebViewClient(new WebViewClient() {
                        private boolean started = false;

                        @Override
                        public void onPageFinished(WebView v, String url) {
                            if (started) return;
                            started = true;
                            main.postDelayed(chain, 1200);
                        }

                        @Override
                        public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                            String u = r.getUrl().toString();
                            if (u.endsWith("favicon.ico")) return;
                            failed.add(shortName(u) + " (" + e.getDescription() + ")");
                        }
                    });
                    wv.loadUrl(Uri.fromFile(page).toString());
                } catch (Throwable t) {
                    failed.add("could not start the browser engine: " + t);
                    latch.countDown();
                }
            }
        });

        boolean finished;
        try {
            finished = latch.await(25, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            finished = false;
        }
        main.post(new Runnable() {
            @Override
            public void run() {
                try {
                    if (holder[0] != null) holder[0].destroy();
                } catch (Throwable t) {
                    // ignore
                }
            }
        });
        return report(page.getName(), finished, inspect[0], scriptResult[0], script != null && !script.trim().isEmpty(),
            new ArrayList<String>(console), new ArrayList<String>(failed));
    }

    PageTester() {
    }
}
