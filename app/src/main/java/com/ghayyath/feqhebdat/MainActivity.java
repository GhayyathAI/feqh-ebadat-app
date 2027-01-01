package com.ghayyath.feqhebdat;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {

    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean ttsFailed = false;
    private final List<Voice> arabicVoices = new ArrayList<>();
    private float currentPitch = 1.0f;
    private String pendingUtteranceText = null;
    private float pendingUtteranceRate = 1.0f;
    private String pendingUtteranceId = null;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        webView.setKeepScreenOn(true);
        webView.setBackgroundColor(0xFF061412);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setTextZoom(100);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri != null && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))) {
                    openExternalUrl(uri.toString());
                    return true;
                }
                return false;
            }
        });

        webView.addJavascriptInterface(new TtsBridge(), "TTS");
        initTts();

        webView.loadUrl("file:///android_asset/index.html");
    }

    private void initTts() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                Locale arLocale = new Locale("ar");
                int langRes = tts.setLanguage(arLocale);
                ttsReady = (langRes != TextToSpeech.LANG_MISSING_DATA && langRes != TextToSpeech.LANG_NOT_SUPPORTED);
                ttsFailed = !ttsReady;
                loadArabicVoices();
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String utteranceId) {}

                    @Override
                    public void onDone(String utteranceId) {
                        if ("preview".equals(utteranceId) || "keep".equals(utteranceId)) return;
                        runOnUiThread(() -> webView.evaluateJavascript(
                                "window.ttsDone && window.ttsDone(" + quoteJs(utteranceId) + ")", null));
                    }

                    @Override
                    public void onError(String utteranceId) {
                        if ("preview".equals(utteranceId) || "keep".equals(utteranceId)) return;
                        runOnUiThread(() -> webView.evaluateJavascript(
                                "window.ttsDone && window.ttsDone(" + quoteJs(utteranceId) + ")", null));
                    }
                });
                runOnUiThread(() -> webView.evaluateJavascript("window.voicesReady && window.voicesReady()", null));

                if (ttsReady && pendingUtteranceText != null) {
                    speakNow(pendingUtteranceText, pendingUtteranceRate, pendingUtteranceId);
                    pendingUtteranceText = null;
                }
            } else {
                ttsReady = false;
                ttsFailed = true;
            }
        });
    }

    private void loadArabicVoices() {
        arabicVoices.clear();
        if (tts == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return;
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices == null) return;
            for (Voice v : voices) {
                if (v != null && v.getLocale() != null && "ar".equalsIgnoreCase(v.getLocale().getLanguage())) {
                    arabicVoices.add(v);
                }
            }
            arabicVoices.sort(Comparator.comparing(Voice::isNetworkConnectionRequired)
                    .thenComparing(Voice::getName));
        } catch (Exception ignored) {}
    }

    private void speakNow(String text, float rate, String id) {
        if (tts == null) return;
        tts.setSpeechRate(Math.max(0.5f, Math.min(2.0f, rate)));
        tts.setPitch(Math.max(0.5f, Math.min(1.5f, currentPitch)));
        Bundle params = new Bundle();
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, id);
    }

    private void openExternalUrl(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("whatsapp", "967778480055"));
            }
            Toast.makeText(this, "تم نسخ الرقم: 967778480055", Toast.LENGTH_LONG).show();
        }
    }

    private static String quoteJs(String s) {
        if (s == null) return "\"\"";
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    private class TtsBridge {
        @JavascriptInterface
        public int voices() {
            return arabicVoices.size();
        }

        @JavascriptInterface
        public boolean online(int idx) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && idx >= 0 && idx < arabicVoices.size()) {
                return arabicVoices.get(idx).isNetworkConnectionRequired();
            }
            return false;
        }

        @JavascriptInterface
        public void voice(int idx) {
            if (tts != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && idx >= 0 && idx < arabicVoices.size()) {
                try {
                    tts.setVoice(arabicVoices.get(idx));
                } catch (Exception ignored) {}
            }
        }

        @JavascriptInterface
        public void pitch(float p) {
            currentPitch = Math.max(0.5f, Math.min(1.5f, p));
            if (tts != null) tts.setPitch(currentPitch);
        }

        @JavascriptInterface
        public void speak(String text, float rate, String id) {
            if (text == null) return;
            if (ttsFailed) {
                runOnUiThread(() -> webView.evaluateJavascript("window.ttsFail && window.ttsFail()", null));
                return;
            }
            if (!ttsReady) {
                pendingUtteranceText = text;
                pendingUtteranceRate = rate;
                pendingUtteranceId = id;
                return;
            }
            speakNow(text, rate, id == null ? "utt" : id);
        }

        @JavascriptInterface
        public void stop() {
            pendingUtteranceText = null;
            if (tts != null) tts.stop();
        }

        @JavascriptInterface
        public void settings() {
            try {
                Intent i = new Intent("com.android.settings.TTS_SETTINGS");
                i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this,
                        "افتح إعدادات الهاتف > تحويل النص إلى كلام", Toast.LENGTH_LONG).show());
            }
        }

        @JavascriptInterface
        public void share(String text) {
            if (text == null) return;
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(send, "مشاركة عبر"));
        }

        @JavascriptInterface
        public void openUrl(String url) {
            if (url == null) return;
            runOnUiThread(() -> openExternalUrl(url));
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null) {
            webView.evaluateJavascript("document.title", value -> {
                if ("\"1\"".equals(value)) {
                    webView.evaluateJavascript("window.appBack && window.appBack()", null);
                } else {
                    MainActivity.super.onBackPressed();
                }
            });
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
