package com.ayf.androidvideodown;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.ayf.androidvideodown.service.HttpUtil;
import com.ayf.androidvideodown.service.VideoSaver;
import com.ayf.androidvideodown.ui.SaveDoneView;
import com.ayf.androidvideodown.ui.Ui;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChannelsActivity extends Activity {

    public static final String EXTRA_CHANNELS_LINK = "channelsLink";

    private static final String TAG = "ChannelsPage";
    private static final String YUANBAO_HOME = "https://yuanbao.tencent.com/";
    private static final String YUANBAO_REFERER = "https://yuanbao.tencent.com/";
    private static final int TICK_MS = 800;
    private static final int MAX_TICKS = 90;
    private static final int FILL_TIMEOUT_TICKS = 15;
    private static final int SEND_TIMEOUT_TICKS = 10;
    private static final int POLL_TIMEOUT_TICKS = 50;
    private static final int VIDEO_NO_PLAY_TICKS = 30;
    private static final int REAL_NO_URL_TICKS = 10;
    private static final int STALE_ACCEPT_TICKS = 2;
    private static final int REQ_STORAGE = 2001;

    private static class PollSnapshot {
        List<String> urls = new ArrayList<>();
        List<String> srcs = new ArrayList<>();
        boolean hasVideo = false;
        boolean real = false;
        boolean playing = false;
        int readyState = 0;
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService saveExecutor = Executors.newSingleThreadExecutor();
    private final List<String> netUrls = new ArrayList<>();
    private final Object netLock = new Object();

    private String statusText = "粘贴一次短链，点「一键自动」：自动填入元宝→发送→播放→抓取→保存";
    private boolean busy = false;
    private boolean saving = false;
    private int savePercent = 0;
    private boolean ready = false;
    private boolean savedFx = false;
    private String shareLink = "";

    private WebView webView;
    private String docStartScript = "";
    private String fillTemplate = "";
    private String sendScript = "";
    private String pollScript = "";

    private String videoUrl = "";
    private String videoTitle = "视频号视频";
    private boolean autoRequested = false;
    private boolean pendingAuto = false;
    private volatile boolean autoActive = false;
    private boolean autoFilled = false;
    private boolean autoSent = false;
    private int autoTicks = 0;
    private int pollCount = 0;
    private String autoUrl = "";
    private List<String> autoSeen = new ArrayList<>();
    private int noEditorTicks = 0;
    private int pollTicks = 0;
    private int noVideoTicks = 0;
    private int hasVideoTicks = 0;
    private int realTicks = 0;
    private int noUrlTicks = 0;
    private int autoGen = 0;
    private int jsSeq = 0;
    private int jsPendingSeq = 0;
    private boolean pendingSaveAfterPermission = false;

    private FrameLayout root;
    private EditText shareEdit;
    private TextView statusView;
    private ProgressBar saveProgressBar;
    private LinearLayout autoButton;
    private ProgressBar autoProgress;
    private TextView autoLabel;
    private TextView saveButton;
    private FrameLayout savedOverlay;
    private SaveDoneView saveDoneView;

    private interface JsCallback {
        void onResult(String data);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        docStartScript = readAsset("vd_docstart.js");
        fillTemplate = readAsset("vd_fill.js");
        sendScript = readAsset("vd_send.js");
        pollScript = readAsset("vd_poll.js");

        buildUi();
        setContentView(root);
        setupWebView();
        refreshBottomBar();

        Intent intent = getIntent();
        String pending = intent == null ? null : intent.getStringExtra(EXTRA_CHANNELS_LINK);
        if (pending != null && pending.length() > 0) {
            shareLink = pending;
            shareEdit.setText(pending);
            autoRequested = true;
        }
    }

    @Override
    protected void onDestroy() {
        autoActive = false;
        autoGen++;
        jsPendingSeq = 0;
        try {
            CookieManager.getInstance().flush();
        } catch (Exception ignored) {
        }
        try {
            if (webView != null) {
                webView.destroy();
            }
        } catch (Exception ignored) {
        }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        saveExecutor.shutdownNow();
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private String readAsset(String name) {
        try {
            InputStream is = getAssets().open(name);
            return HttpUtil.readAll(is);
        } catch (Exception e) {
            Log.w(TAG, "read asset failed: " + name);
            return "";
        }
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.page_bg));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundColor(Ui.color(this, R.color.page_bg));
        root.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        column.addView(Ui.topBar(this, "视频号抓取", "元宝登录态持久化 · 自动播放并抓取直链",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        finish();
                    }
                }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        column.addView(buildLinkBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        webView = new WebView(this);
        column.addView(webView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        column.addView(buildBottomBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        savedOverlay = new FrameLayout(this);
        savedOverlay.setBackgroundColor(0x9E000000);
        savedOverlay.setVisibility(View.GONE);
        savedOverlay.setClickable(true);
        savedOverlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (saveDoneView != null) {
                    saveDoneView.dismiss();
                }
            }
        });
        saveDoneView = new SaveDoneView(this, "视频保存完毕", "已存入手机相册，可在相册中查看");
        int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.82f);
        savedOverlay.addView(saveDoneView, new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        root.addView(savedOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private LinearLayout buildLinkBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 6));

        shareEdit = new EditText(this);
        shareEdit.setHint("粘贴视频号短链 https://weixin.qq.com/sph/…");
        Ui.styleInput(shareEdit, this, false);
        shareEdit.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        shareEdit.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        shareEdit.setBackground(Ui.rounded(this, R.color.card_bg_soft, 10));
        shareEdit.setSingleLine(false);
        shareEdit.setMaxLines(2);
        shareEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                shareLink = s.toString();
            }
        });
        row.addView(shareEdit, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f));

        TextView pasteBtn = Ui.text(this, "粘贴", 12, R.color.brand, false);
        pasteBtn.setGravity(Gravity.CENTER);
        pasteBtn.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        pasteBtn.setBackground(Ui.rounded(this, R.color.brand_soft, 22));
        pasteBtn.setClickable(true);
        pasteBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareLink = "";
                shareEdit.setText("");
                readClipboard(false);
                if (shareLink.length() > 0 && !busy && !saving) {
                    startAuto();
                }
            }
        });
        LinearLayout.LayoutParams pasteLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                Ui.dp(this, 44));
        pasteLp.leftMargin = Ui.dp(this, 8);
        row.addView(pasteBtn, pasteLp);
        return row;
    }

    private LinearLayout buildBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 12));
        bar.setBackgroundColor(Ui.color(this, R.color.card_bg));

        statusView = Ui.text(this, statusText, 12, R.color.text_secondary, false);
        statusView.setMaxLines(2);
        statusView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(statusView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        saveProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        saveProgressBar.setMax(100);
        saveProgressBar.setProgressTintList(ColorStateList.valueOf(Ui.color(this, R.color.brand)));
        saveProgressBar.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.color(this, R.color.divider)));
        saveProgressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 4));
        progLp.topMargin = Ui.dp(this, 8);
        bar.addView(saveProgressBar, progLp);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsLp.topMargin = Ui.dp(this, 8);
        bar.addView(buttons, buttonsLp);

        autoButton = new LinearLayout(this);
        autoButton.setOrientation(LinearLayout.HORIZONTAL);
        autoButton.setGravity(Gravity.CENTER);
        autoButton.setBackground(Ui.rounded(this, R.color.brand, 14));
        autoButton.setClickable(true);
        autoButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startAuto();
            }
        });
        autoProgress = new ProgressBar(this);
        autoProgress.setIndeterminate(true);
        autoProgress.setIndeterminateTintList(ColorStateList.valueOf(0xFFFFFFFF));
        LinearLayout.LayoutParams apLp = new LinearLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16));
        apLp.rightMargin = Ui.dp(this, 6);
        autoButton.addView(autoProgress, apLp);
        autoLabel = Ui.text(this, "一键自动", 15, R.color.text_primary, false);
        autoLabel.setTextColor(0xFFFFFFFF);
        autoButton.addView(autoLabel);
        buttons.addView(autoButton, new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1f));

        saveButton = Ui.text(this, "保存到相册", 15, R.color.text_primary, false);
        saveButton.setTextColor(0xFFFFFFFF);
        saveButton.setGravity(Gravity.CENTER);
        saveButton.setBackground(Ui.rounded(this, R.color.text_tertiary, 14));
        saveButton.setClickable(true);
        saveButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveVideo();
            }
        });
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, Ui.dp(this, 46), 1f);
        saveLp.leftMargin = Ui.dp(this, 10);
        buttons.addView(saveButton, saveLp);
        return bar;
    }

    private void refreshBottomBar() {
        statusView.setText(statusText);
        statusView.setTextColor(Ui.color(this, ready ? R.color.brand : R.color.text_secondary));
        saveProgressBar.setVisibility(saving ? View.VISIBLE : View.GONE);
        saveProgressBar.setProgress(savePercent);
        autoLabel.setText(busy ? "处理中…" : "一键自动");
        autoProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
        autoButton.setEnabled(!busy && !saving);
        autoButton.setAlpha(busy || saving ? 0.7f : 1f);
        saveButton.setText(saving ? (savePercent + "%") : "保存到相册");
        saveButton.setBackground(Ui.rounded(this, ready ? R.color.brand : R.color.text_tertiary, 14));
        saveButton.setEnabled(ready && !saving);
    }

    private void setupWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                try {
                    if (request != null && request.getUrl() != null) {
                        captureNetUrl(request.getUrl().toString());
                    }
                } catch (Exception ignored) {
                }
                return null;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                if (docStartScript != null && docStartScript.length() > 0) {
                    evalJs(docStartScript, null);
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                handlePageFinished();
            }
        });
        webView.loadUrl(YUANBAO_HOME);
    }

    private void handlePageFinished() {
        if (pendingAuto && shareLink.length() > 0) {
            pendingAuto = false;
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    beginAuto();
                }
            }, 1200);
        } else if (autoRequested && shareLink.length() > 0) {
            autoRequested = false;
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    beginAuto();
                }
            }, 1200);
        }
    }

    private void captureNetUrl(String raw) {
        if (raw == null || raw.length() == 0) {
            return;
        }
        String lower = raw.toLowerCase();
        if (!lower.startsWith("http")) {
            return;
        }
        if (isCover(raw)) {
            return;
        }
        if (!lower.contains("/20302/") && !lower.contains("stodownload")
                && !lower.contains("finder.video.qq.com")
                && !Pattern.compile("\\.(mp4|m4s|mov|m4v|webm)(\\?|#|$)").matcher(lower).find()) {
            return;
        }
        synchronized (netLock) {
            if (!netUrls.contains(raw)) {
                netUrls.add(raw);
                if (netUrls.size() > 40) {
                    netUrls.remove(0);
                }
                Log.i(TAG, "net url len=" + raw.length() + " auto=" + (autoActive ? "1" : "0"));
            }
        }
    }

    private List<String> snapshotNetUrls() {
        synchronized (netLock) {
            return new ArrayList<>(netUrls);
        }
    }

    private void clearNetUrls() {
        synchronized (netLock) {
            netUrls.clear();
        }
    }

    private void evalJs(String script, final JsCallback callback) {
        try {
            webView.evaluateJavascript(script, new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String value) {
                    String data = decodeJsResult(value);
                    if (callback != null) {
                        callback.onResult(data);
                    }
                }
            });
        } catch (Exception e) {
            Log.w(TAG, "evaluateJavascript failed: " + e.getMessage());
            if (callback != null) {
                callback.onResult("");
            }
        }
    }

    private static String decodeJsResult(String value) {
        if (value == null || value.equals("null") || value.equals("undefined")) {
            return "";
        }
        if (value.startsWith("\"")) {
            try {
                Object parsed = new JSONTokener(value).nextValue();
                if (parsed instanceof String) {
                    return (String) parsed;
                }
                return String.valueOf(parsed);
            } catch (Exception e) {
                return value;
            }
        }
        return value;
    }

    private static String jsStringLiteral(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '"' || ch == '\\') {
                out.append('\\').append(ch);
            } else if (ch == '\n') {
                out.append("\\n");
            } else if (ch == '\r') {
                out.append("\\r");
            } else {
                out.append(ch);
            }
        }
        out.append('"');
        return out.toString();
    }

    private String buildFillScript(String url) {
        return fillTemplate.replace("\"__VD_URL_TOKEN__\"", jsStringLiteral(url));
    }

    private void readClipboard(boolean autoStart) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) {
                return;
            }
            if (shareLink.length() > 0 && !autoStart) {
                return;
            }
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return;
            }
            String found = "";
            for (int i = 0; i < clip.getItemCount(); i++) {
                CharSequence cs = clip.getItemAt(i).coerceToText(this);
                if (cs == null || cs.length() == 0) {
                    continue;
                }
                String text = cs.toString();
                Matcher m = Pattern.compile("https?://[^\\s\"'<>，。！？、）)】\\]]+").matcher(text);
                if (m.find()) {
                    found = m.group(0).replaceAll("[.,;:]+$", "");
                } else {
                    found = text.trim();
                }
                break;
            }
            if (found.length() == 0) {
                return;
            }
            if (autoStart) {
                if (!found.startsWith("http")) {
                    return;
                }
                if (!found.contains("weixin.qq.com/sph") && !found.contains("/sph/")
                        && !found.contains("channels.weixin.qq.com")) {
                    return;
                }
                shareLink = found;
                shareEdit.setText(found);
                if (!busy && !saving) {
                    startAuto();
                }
                return;
            }
            shareLink = found;
            shareEdit.setText(found);
        } catch (Exception e) {
            Log.w(TAG, "clipboard read failed");
            if (autoStart) {
                Ui.toast(this, "检测到剪贴板有新内容，点「粘贴」自动抓取并保存");
            }
        }
    }

    private void startAuto() {
        if (busy || saving) {
            return;
        }
        String url = shareLink.trim();
        if (url.length() == 0) {
            Ui.toast(this, "请先在输入框粘贴视频号短链");
            return;
        }
        busy = true;
        ready = false;
        savedFx = false;
        autoActive = false;
        autoGen++;
        jsPendingSeq = 0;
        statusText = "正在重开元宝页面…（保持页面在前台）";
        refreshBottomBar();
        pendingAuto = true;
        try {
            webView.loadUrl(YUANBAO_HOME);
            mainHandler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (pendingAuto) {
                        pendingAuto = false;
                        beginAuto();
                    }
                }
            }, 3000);
        } catch (Exception e) {
            pendingAuto = false;
            beginAuto();
        }
    }

    private void beginAuto() {
        if (saving) {
            return;
        }
        String url = shareLink.trim();
        if (url.length() == 0) {
            busy = false;
            refreshBottomBar();
            return;
        }
        if (!url.startsWith("http")) {
            url = "https://weixin.qq.com/sph/" + url;
        }
        autoUrl = url;
        autoFilled = false;
        autoSent = false;
        autoTicks = 0;
        pollCount = 0;
        noEditorTicks = 0;
        pollTicks = 0;
        noVideoTicks = 0;
        hasVideoTicks = 0;
        realTicks = 0;
        noUrlTicks = 0;
        autoSeen = new ArrayList<>();
        clearNetUrls();
        ready = false;
        savedFx = false;
        busy = true;
        autoActive = true;
        autoGen++;
        jsPendingSeq = 0;
        int gen = autoGen;
        statusText = "正在自动填入元宝并发送…（保持页面在前台）";
        refreshBottomBar();
        Log.i(TAG, "auto begin urlLen=" + url.length() + " gen=" + gen);
        evalJs("try{window.__vdVideo=null;window.__vdRetry=0;window.__vdRealTicks=0;}catch(e){}", null);
        autoTick(gen);
    }

    private void autoTick(final int gen) {
        if (!autoActive || gen != autoGen) {
            return;
        }
        autoTicks++;
        int secs = (int) Math.floor(autoTicks * TICK_MS / 1000.0);
        if (!ready) {
            if (!autoFilled) {
                String loginHint = autoTicks > 15 ? "，若未登录请先在下方页面登录元宝" : "";
                statusText = "正在把短链自动填入元宝…（已等待 " + secs + " 秒" + loginHint + "）";
            } else if (!autoSent) {
                statusText = "已填入短链，正在发送…（" + secs + " 秒）";
            }
            refreshBottomBar();
        }
        if (autoTicks > MAX_TICKS) {
            abortAuto("抓取超时：请确认元宝已登录且视频已出现后重新点「一键自动」");
            return;
        }
        final String phase = !autoFilled ? "fill" : (!autoSent ? "send" : "poll");
        String script;
        if (phase.equals("fill")) {
            script = buildFillScript(autoUrl);
        } else if (phase.equals("send")) {
            script = sendScript;
        } else {
            script = pollScript;
        }
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                autoTick(gen);
            }
        }, TICK_MS);
        if (jsPendingSeq != 0) {
            return;
        }
        final int seq = ++jsSeq;
        jsPendingSeq = seq;
        evalJs(script, new JsCallback() {
            @Override
            public void onResult(String data) {
                if (jsPendingSeq == seq) {
                    jsPendingSeq = 0;
                }
                if (!autoActive || gen != autoGen) {
                    return;
                }
                handleTick(phase, data == null ? "" : data);
            }
        });
    }

    private void abortAuto(String message) {
        autoActive = false;
        autoGen++;
        jsPendingSeq = 0;
        busy = false;
        pendingAuto = false;
        autoRequested = false;
        noEditorTicks = 0;
        statusText = message;
        refreshBottomBar();
        Log.i(TAG, "auto abort: " + message);
        Ui.toast(this, "已停止等待，请查看下方提示");
    }

    private PollSnapshot parseSnapshot(String data) {
        PollSnapshot snap = new PollSnapshot();
        if (data == null || data.length() == 0 || data.indexOf('{') < 0) {
            return snap;
        }
        try {
            JSONObject raw = new JSONObject(data);
            JSONArray urls = raw.optJSONArray("urls");
            if (urls != null) {
                for (int i = 0; i < urls.length(); i++) {
                    snap.urls.add(urls.optString(i, ""));
                }
            }
            JSONArray srcs = raw.optJSONArray("srcs");
            if (srcs != null) {
                for (int i = 0; i < srcs.length(); i++) {
                    snap.srcs.add(srcs.optString(i, ""));
                }
            }
            snap.hasVideo = raw.optBoolean("hasVideo", false);
            snap.real = raw.optBoolean("real", false);
            snap.playing = raw.optBoolean("playing", false);
            snap.readyState = raw.optInt("readyState", 0);
        } catch (Exception e) {
            return new PollSnapshot();
        }
        return snap;
    }

    private void handleTick(String phase, String data) {
        if (phase.equals("fill")) {
            if (data.contains("FILLED")) {
                autoFilled = true;
                noEditorTicks = 0;
                statusText = "已填入短链，正在发送…";
                refreshBottomBar();
            } else {
                noEditorTicks++;
                if (noEditorTicks >= FILL_TIMEOUT_TICKS) {
                    abortAuto("未找到元宝输入框：请确认元宝已登录并正常加载后重试");
                }
            }
            return;
        }
        if (phase.equals("send")) {
            if (data.contains("SENT")) {
                autoSent = true;
                pollCount = 0;
                noEditorTicks = 0;
                clearNetUrls();
                statusText = "已发送，等待视频出现并自动播放…";
                refreshBottomBar();
            } else {
                noEditorTicks++;
                if (noEditorTicks >= SEND_TIMEOUT_TICKS) {
                    abortAuto("短链已填入但发送失败：请在页面中手动发送后重新点「一键自动」");
                }
            }
            return;
        }
        PollSnapshot snap = parseSnapshot(data);
        List<String> combined = new ArrayList<>(snap.urls);
        List<String> netSnapshot = snapshotNetUrls();
        for (String u : netSnapshot) {
            if (!combined.contains(u)) {
                combined.add(u);
            }
        }
        List<String> seenBefore = new ArrayList<>(autoSeen);
        List<String> fresh = new ArrayList<>();
        if (pollCount == 0) {
            pollCount = 1;
            fresh.addAll(netSnapshot);
            autoSeen = new ArrayList<>(combined);
        } else {
            for (String u : combined) {
                if (!seenBefore.contains(u)) {
                    fresh.add(u);
                }
            }
            if (combined.size() > 0) {
                autoSeen = new ArrayList<>(combined);
            }
        }
        pollTicks++;
        if (snap.real) {
            realTicks++;
            hasVideoTicks = 0;
            noVideoTicks = 0;
        } else if (snap.hasVideo) {
            realTicks = 0;
            hasVideoTicks++;
            noVideoTicks = 0;
        } else {
            realTicks = 0;
            hasVideoTicks = 0;
            noVideoTicks++;
        }
        Log.i(TAG, "poll t=" + pollTicks + " hv=" + (snap.hasVideo ? "1" : "0")
                + " real=" + (snap.real ? "1" : "0") + " play=" + (snap.playing ? "1" : "0")
                + " urls=" + snap.urls.size() + " fresh=" + fresh.size() + " srcs=" + snap.srcs.size());

        String picked = "";
        if (fresh.size() > 0) {
            picked = pickVideo(fresh);
        }
        if (picked.length() == 0 && snap.srcs.size() > 0) {
            picked = pickVideo(snap.srcs);
        }
        if (picked.length() == 0 && snap.real && realTicks >= STALE_ACCEPT_TICKS) {
            picked = pickVideo(combined);
        }
        if (picked.length() == 0 && netSnapshot.size() > 0 && realTicks >= STALE_ACCEPT_TICKS) {
            picked = pickVideo(netSnapshot);
        }
        if (picked.length() > 0) {
            Log.i(TAG, "auto picked len=" + picked.length() + " real=" + (snap.real ? "1" : "0"));
            autoActive = false;
            autoGen++;
            jsPendingSeq = 0;
            clearNetUrls();
            busy = false;
            autoRequested = false;
            videoUrl = picked;
            ready = true;
            statusText = "已自动抓到视频，正在保存到相册…";
            refreshBottomBar();
            saveVideo();
            return;
        }

        if (snap.real) {
            noUrlTicks++;
            String mode = snap.playing ? "视频正在播放" : "视频已加载";
            statusText = mode + "，正在提取真实直链…（已等待 " + pollTicks + " 轮）";
            refreshBottomBar();
            if (noUrlTicks >= REAL_NO_URL_TICKS) {
                abortAuto("已检测到视频播放但未捕获到直链：请重新点「一键自动」重试");
            }
        } else if (snap.hasVideo) {
            noUrlTicks = 0;
            statusText = "检测到视频元素，等待画面加载完成…（已等待 " + pollTicks + " 轮）";
            refreshBottomBar();
            if (hasVideoTicks >= VIDEO_NO_PLAY_TICKS) {
                abortAuto("视频未能加载播放，无法获取真实直链：请重新点「一键自动」重试");
            }
        } else {
            noUrlTicks = 0;
            statusText = "已发送，等待视频出现并自动抓取直链…（已等待 " + pollTicks + " 轮）";
            refreshBottomBar();
            if (noVideoTicks >= POLL_TIMEOUT_TICKS) {
                abortAuto("未检测到视频画面：请确认元宝已登录且短链已发送，然后重新点「一键自动」");
            }
        }
    }

    private boolean isCover(String url) {
        String lower = url.toLowerCase();
        return lower.contains("picformat=") || lower.contains("wxampicformat=")
                || lower.contains("/20304/") || lower.contains("/20350/")
                || lower.contains("/20306/") || lower.contains("/20308/");
    }

    private String pickVideo(List<String> urls) {
        String segment = "";
        for (String url : urls) {
            String lower = url.toLowerCase();
            if (lower.startsWith("blob:") || !lower.startsWith("http")) {
                continue;
            }
            if (isCover(url)) {
                continue;
            }
            if (!lower.contains("/20302/")
                    && Pattern.compile("\\.(jpg|jpeg|png|webp|gif|heic|bmp)(\\?|#|$)").matcher(lower).find()) {
                continue;
            }
            if (lower.contains(".mp4") || lower.contains("/20302/")) {
                return url;
            }
            if ((lower.contains(".m4s") || lower.contains("stodownload")) && segment.length() == 0) {
                segment = url;
            }
        }
        return segment;
    }

    private void setScreenAlwaysOn(boolean keepOn) {
        if (keepOn) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void saveVideo() {
        if (saving || videoUrl.length() == 0) {
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingSaveAfterPermission = true;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
            return;
        }
        saving = true;
        savePercent = 0;
        setScreenAlwaysOn(true);
        refreshBottomBar();
        final String url = videoUrl;
        final String title = videoTitle;
        saveExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final boolean saved = VideoSaver.saveVideoToGallery(getApplicationContext(), url, title,
                            YUANBAO_REFERER, new VideoSaver.ProgressListener() {
                                @Override
                                public void onProgress(final int percent) {
                                    mainHandler.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (saving && percent != savePercent) {
                                                savePercent = percent;
                                                refreshBottomBar();
                                            }
                                        }
                                    });
                                }
                            });
                    Log.i(TAG, "save result=" + (saved ? "ok" : "cancel"));
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            setScreenAlwaysOn(false);
                            saving = false;
                            savePercent = 0;
                            refreshBottomBar();
                            if (saved) {
                                savedFx = true;
                                showSavedPanel();
                                Ui.toastLong(ChannelsActivity.this, "视频保存完毕，已存入相册");
                            } else {
                                Ui.toast(ChannelsActivity.this, "已取消保存");
                            }
                        }
                    });
                } catch (final Exception e) {
                    String msg = e.getMessage();
                    final String finalMsg = (msg == null || msg.length() == 0) ? "保存失败，请重试" : msg;
                    Log.e(TAG, "save failed: " + finalMsg);
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            setScreenAlwaysOn(false);
                            saving = false;
                            savePercent = 0;
                            refreshBottomBar();
                            Ui.toast(ChannelsActivity.this, finalMsg);
                        }
                    });
                }
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            pendingSaveAfterPermission = false;
            if (granted) {
                saveVideo();
            } else {
                Ui.toast(this, "已取消保存");
            }
        }
    }

    private void showSavedPanel() {
        savedOverlay.setVisibility(View.VISIBLE);
        saveDoneView.start(new Runnable() {
            @Override
            public void run() {
                savedOverlay.setVisibility(View.GONE);
                savedFx = false;
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (savedOverlay != null && savedOverlay.getVisibility() == View.VISIBLE) {
            saveDoneView.dismiss();
            return;
        }
        super.onBackPressed();
    }
}
