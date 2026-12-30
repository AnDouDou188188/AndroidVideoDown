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
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.VideoView;

import com.ayf.androidvideodown.model.VideoInfo;
import com.ayf.androidvideodown.service.HttpUtil;
import com.ayf.androidvideodown.service.VideoParser;
import com.ayf.androidvideodown.service.VideoSaver;
import com.ayf.androidvideodown.ui.ProcessingRingView;
import com.ayf.androidvideodown.ui.SaveDoneView;
import com.ayf.androidvideodown.ui.Ui;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int REQ_STORAGE = 1001;
    private static final String MOBILE_UA =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1";

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService parseExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService saveExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService coverExecutor = Executors.newSingleThreadExecutor();

    private String inputText = "";
    private String platform = "";
    private boolean isParsing = false;
    private boolean parsed = false;
    private String errorText = "";
    private String videoTitle = "";
    private String videoAuthor = "";
    private String coverUrl = "";
    private String videoUrl = "";
    private String videoReferer = "";
    private String resolution = "";
    private String durationText = "";
    private boolean isSaving = false;
    private int savePercent = 0;
    private boolean previewFailed = false;
    private boolean savedFx = false;
    private boolean pendingSaveAfterPermission = false;

    private FrameLayout root;
    private ScrollView scrollView;
    private LinearLayout content;
    private LinearLayout footer;

    private EditText inputEdit;
    private LinearLayout platformChip;
    private View platformDot;
    private TextView platformLabelView;
    private TextView clearText;
    private LinearLayout parseButton;
    private ProgressBar parseProgress;
    private TextView parseLabel;

    private LinearLayout errorSection;
    private TextView errorTextView;
    private LinearLayout helperRow;

    private LinearLayout previewCard;
    private RatioFrameLayout videoArea;
    private VideoView videoView;
    private ImageView coverImage;
    private TextView playOverlay;
    private TextView previewFailedText;
    private TextView previewPlatformBadge;
    private TextView previewDurationBadge;
    private TextView previewTitle;
    private TextView previewAuthor;
    private TextView previewResolutionChip;

    private LinearLayout guideCard;
    private LinearLayout bottomBar;
    private LinearLayout saveProgressWrap;
    private ProgressBar saveProgressBar;
    private TextView saveHint;
    private TextView savePercentView;
    private TextView saveButton;
    private TextView copyButton;

    private FrameLayout processingOverlay;
    private FrameLayout savedOverlay;
    private SaveDoneView saveDoneView;
    private FrameLayout bootOverlay;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        setContentView(root);
        updatePlatform(inputText);
        refreshError();
        refreshPreview();
        refreshBottomBar();
        showBootOverlay();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        parseExecutor.shutdownNow();
        saveExecutor.shutdownNow();
        coverExecutor.shutdownNow();
        mainHandler.removeCallbacksAndMessages(null);
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.color(this, R.color.page_bg));

        scrollView = new ScrollView(this);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        scrollView.setFillViewport(false);
        root.addView(scrollView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), Ui.dp(this, 8));
        scrollView.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        content.addView(buildHeader(), wrapWithTopMargin(8));
        content.addView(buildInputCard(), wrapWithTopMargin(16));
        content.addView(buildChannelsEntry(), wrapWithTopMargin(16));

        errorSection = buildErrorSection();
        content.addView(errorSection, wrapWithTopMargin(16));

        previewCard = buildPreviewCard();
        content.addView(previewCard, wrapWithTopMargin(16));

        guideCard = buildGuideCard();
        content.addView(guideCard, wrapWithTopMargin(16));

        footer = buildFooter();
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = Ui.dp(this, 16);
        footerLp.bottomMargin = Ui.dp(this, 28);
        content.addView(footer, footerLp);

        bottomBar = buildBottomBar();
        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        root.addView(bottomBar, bottomLp);

        processingOverlay = buildProcessingOverlay();
        root.addView(processingOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        savedOverlay = buildSavedOverlay();
        root.addView(savedOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        bootOverlay = new FrameLayout(this);
        bootOverlay.setBackgroundColor(Ui.color(this, R.color.page_bg));
        ProcessingRingView bootRing = new ProcessingRingView(this, "启动中", 3, new ProcessingRingView.OnDoneListener() {
            @Override
            public void onDone() {
                bootOverlay.setVisibility(View.GONE);
            }
        });
        FrameLayout.LayoutParams ringLp = new FrameLayout.LayoutParams(Ui.dp(this, 220), Ui.dp(this, 220), Gravity.CENTER);
        bootOverlay.addView(bootRing, ringLp);
        root.addView(bootOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private LinearLayout.LayoutParams wrapWithTopMargin(int marginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, marginDp);
        return lp;
    }

    private void showBootOverlay() {
        if (bootOverlay != null) {
            bootOverlay.setVisibility(View.VISIBLE);
        }
    }

    private LinearLayout buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.app_logo);
        logo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        logo.setBackground(Ui.rounded(this, R.color.card_bg_soft, 14));
        logo.setClipToOutline(true);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
        logoLp.rightMargin = Ui.dp(this, 12);
        row.addView(logo, logoLp);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setGravity(Gravity.START);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = Ui.text(this, "视频备份助手", 20, R.color.text_primary, true);
        titles.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView subtitle = Ui.text(this, "粘贴公开链接，保存原视频备份", 12, R.color.text_secondary, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dp(this, 3);
        titles.addView(subtitle, subLp);
        row.addView(titles);

        TextView localChip = Ui.text(this, "本地解析", 11, R.color.brand, false);
        localChip.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        localChip.setBackground(Ui.rounded(this, R.color.brand_soft, 8));
        row.addView(localChip);
        return row;
    }

    private LinearLayout buildInputCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        card.setBackground(Ui.rounded(this, R.color.card_bg, 20));
        card.setElevation(Ui.dp(this, 3));

        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = Ui.medium(this, "视频链接", 14, R.color.text_primary);
        labelRow.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        platformChip = new LinearLayout(this);
        platformChip.setOrientation(LinearLayout.HORIZONTAL);
        platformChip.setGravity(Gravity.CENTER_VERTICAL);
        platformChip.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        platformChip.setBackground(Ui.rounded(this, R.color.card_bg_soft, 8));
        platformDot = new View(this);
        platformDot.setBackground(Ui.circle(Ui.color(this, R.color.text_tertiary)));
        platformChip.addView(platformDot, new LinearLayout.LayoutParams(Ui.dp(this, 7), Ui.dp(this, 7)));
        platformLabelView = Ui.text(this, "自动识别平台", 12, R.color.text_secondary, false);
        LinearLayout.LayoutParams plLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        plLp.leftMargin = Ui.dp(this, 6);
        platformChip.addView(platformLabelView, plLp);
        labelRow.addView(platformChip);
        card.addView(labelRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        inputEdit = new EditText(this);
        inputEdit.setHint("在这里粘贴公开的视频分享链接");
        Ui.styleInput(inputEdit, this, true);
        inputEdit.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        inputEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                inputText = s.toString();
                updatePlatform(inputText);
                if (errorText.length() > 0) {
                    errorText = "";
                    refreshError();
                }
            }
        });
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 92));
        inputLp.topMargin = Ui.dp(this, 12);
        card.addView(inputEdit, inputLp);

        LinearLayout toolsRow = new LinearLayout(this);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        toolsRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams toolsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        toolsLp.topMargin = Ui.dp(this, 12);
        card.addView(toolsRow, toolsLp);

        TextView pasteBtn = Ui.text(this, "粘贴", 13, R.color.brand, false);
        pasteBtn.setGravity(Gravity.CENTER);
        pasteBtn.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        pasteBtn.setBackground(Ui.rounded(this, R.color.brand_soft, 17));
        pasteBtn.setClickable(true);
        pasteBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                readClipboard();
            }
        });
        toolsRow.addView(pasteBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 34)));

        clearText = Ui.text(this, "清空", 13, R.color.text_secondary, false);
        clearText.setGravity(Gravity.CENTER);
        clearText.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        clearText.setBackground(Ui.rounded(this, R.color.card_bg_soft, 10));
        clearText.setClickable(true);
        clearText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                inputEdit.setText("");
                inputText = "";
                platform = "";
                errorText = "";
                parsed = false;
                previewFailed = false;
                stopPreview();
                refreshPlatform();
                refreshError();
                refreshPreview();
                refreshBottomBar();
                refreshParseButton();
            }
        });
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clearLp.leftMargin = Ui.dp(this, 10);
        toolsRow.addView(clearText, clearLp);

        View spacer = new View(this);
        toolsRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView hint = Ui.text(this, "粘贴后点右侧按钮解析", 11, R.color.text_tertiary, false);
        toolsRow.addView(hint);

        parseButton = new LinearLayout(this);
        parseButton.setOrientation(LinearLayout.HORIZONTAL);
        parseButton.setGravity(Gravity.CENTER);
        parseButton.setBackground(Ui.rounded(this, R.color.brand, 14));
        parseButton.setClickable(true);
        parseButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startParse();
            }
        });
        parseProgress = new ProgressBar(this);
        parseProgress.setIndeterminate(true);
        parseProgress.setIndeterminateTintList(ColorStateList.valueOf(0xFFFFFFFF));
        LinearLayout.LayoutParams ppLp = new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18));
        ppLp.rightMargin = Ui.dp(this, 8);
        parseButton.addView(parseProgress, ppLp);
        parseProgress.setVisibility(View.GONE);

        parseLabel = Ui.medium(this, "解析视频", 16, R.color.text_primary);
        parseLabel.setTextColor(0xFFFFFFFF);
        parseButton.addView(parseLabel);

        LinearLayout.LayoutParams parseLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 50));
        parseLp.topMargin = Ui.dp(this, 12);
        card.addView(parseButton, parseLp);
        return card;
    }

    private LinearLayout buildChannelsEntry() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        row.setBackground(Ui.rounded(this, R.color.card_bg, 16));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openChannels(null);
            }
        });

        TextView badge = Ui.text(this, "微", 13, R.color.text_primary, true);
        badge.setTextColor(0xFFFFFFFF);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.circle(0xFF07C160));
        row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.START);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.leftMargin = Ui.dp(this, 10);
        row.addView(col, colLp);

        col.addView(Ui.medium(this, "视频号短链专用下载", 14, R.color.text_primary),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView sub = Ui.text(this, "weixin.qq.com/sph 短链 → 直链 → 解密保存", 11, R.color.text_secondary, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dp(this, 2);
        col.addView(sub, subLp);

        TextView arrow = Ui.text(this, "›", 20, R.color.text_tertiary, false);
        LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        arrowLp.leftMargin = Ui.dp(this, 10);
        row.addView(arrow, arrowLp);
        return row;
    }

    private LinearLayout buildErrorSection() {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        section.setBackground(Ui.rounded(this, R.color.error_bg, 14));
        section.setVisibility(View.GONE);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView mark = Ui.text(this, "!", 13, R.color.error, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(Ui.circle(Ui.color(this, R.color.error_bg)));
        row.addView(mark, new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20)));

        errorTextView = Ui.text(this, "", 13, R.color.error, false);
        LinearLayout.LayoutParams etLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        etLp.leftMargin = Ui.dp(this, 8);
        row.addView(errorTextView, etLp);
        section.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        helperRow = new LinearLayout(this);
        helperRow.setOrientation(LinearLayout.HORIZONTAL);
        helperRow.setGravity(Gravity.CENTER);
        helperRow.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
        helperRow.setBackground(Ui.rounded(this, R.color.brand_soft, 10));
        helperRow.setClickable(true);
        helperRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openChannels(null);
            }
        });
        TextView helperText = Ui.medium(this, "用「视频号解析」下载短链视频 →", 13, R.color.brand);
        helperRow.addView(helperText);
        LinearLayout.LayoutParams helperLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        helperLp.topMargin = Ui.dp(this, 10);
        section.addView(helperRow, helperLp);
        return section;
    }

    private static class RatioFrameLayout extends FrameLayout {
        RatioFrameLayout(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            int height = Math.round(width * 9f / 16f);
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
    }

    private LinearLayout buildPreviewCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.rounded(this, R.color.card_bg, 20));
        card.setClipToOutline(true);
        card.setElevation(Ui.dp(this, 3));
        card.setVisibility(View.GONE);

        videoArea = new RatioFrameLayout(this);
        videoArea.setBackgroundColor(0xFF000000);
        card.addView(videoArea, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        videoView = new VideoView(this);
        videoView.setBackgroundColor(0xFF000000);
        FrameLayout.LayoutParams vvLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        videoArea.addView(videoView, vvLp);
        videoView.setVisibility(View.GONE);

        coverImage = new ImageView(this);
        coverImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        coverImage.setBackgroundColor(0xFF000000);
        videoArea.addView(coverImage, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        playOverlay = Ui.text(this, "▶", 22, R.color.text_primary, false);
        playOverlay.setTextColor(0xFFFFFFFF);
        playOverlay.setGravity(Gravity.CENTER);
        playOverlay.setBackground(Ui.circle(0x66000000));
        playOverlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startPreview();
            }
        });
        FrameLayout.LayoutParams playLp = new FrameLayout.LayoutParams(Ui.dp(this, 54), Ui.dp(this, 54), Gravity.CENTER);
        videoArea.addView(playOverlay, playLp);

        LinearLayout badges = new LinearLayout(this);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.setGravity(Gravity.CENTER_VERTICAL);
        badges.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        previewPlatformBadge = Ui.text(this, "", 11, R.color.text_primary, false);
        previewPlatformBadge.setTextColor(0xFFFFFFFF);
        previewPlatformBadge.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        previewPlatformBadge.setPadding(Ui.dp(this, 8), Ui.dp(this, 3), Ui.dp(this, 8), Ui.dp(this, 3));
        previewPlatformBadge.setBackground(Ui.roundedColor(0x66000000, Ui.dp(this, 8)));
        badges.addView(previewPlatformBadge);

        View spacer = new View(this);
        badges.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        previewDurationBadge = Ui.text(this, "", 11, R.color.text_primary, false);
        previewDurationBadge.setTextColor(0xFFFFFFFF);
        previewDurationBadge.setPadding(Ui.dp(this, 8), Ui.dp(this, 3), Ui.dp(this, 8), Ui.dp(this, 3));
        previewDurationBadge.setBackground(Ui.roundedColor(0x66000000, Ui.dp(this, 8)));
        badges.addView(previewDurationBadge);
        videoArea.addView(badges, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        previewFailedText = Ui.text(this, "预览加载失败，仍可保存到相册", 12, R.color.text_primary, false);
        previewFailedText.setTextColor(0xFFFFFFFF);
        previewFailedText.setPadding(Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10), Ui.dp(this, 10));
        previewFailedText.setBackground(Ui.roundedColor(0x99000000, Ui.dp(this, 10)));
        previewFailedText.setVisibility(View.GONE);
        videoArea.addView(previewFailedText, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.START);
        info.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        card.addView(info, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        previewTitle = Ui.medium(this, "视频已解析", 16, R.color.text_primary);
        previewTitle.setMaxLines(2);
        previewTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(previewTitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = Ui.dp(this, 10);
        info.addView(metaRow, metaLp);

        previewAuthor = Ui.text(this, "@未知作者", 12, R.color.text_secondary, false);
        previewAuthor.setMaxLines(1);
        previewAuthor.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams authorLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        authorLp.rightMargin = Ui.dp(this, 8);
        metaRow.addView(previewAuthor, authorLp);

        previewResolutionChip = Ui.chip(this, "");
        previewResolutionChip.setVisibility(View.GONE);
        metaRow.addView(previewResolutionChip);
        return card;
    }

    private LinearLayout buildGuideCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18));
        card.setBackground(Ui.rounded(this, R.color.card_bg, 20));
        card.setElevation(Ui.dp(this, 3));

        TextView heading = Ui.medium(this, "使用方法", 15, R.color.text_primary);
        card.addView(heading, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        addGuideStep(card, "1", "复制公开链接", "复制您有权备份的公开视频分享链接");
        addDivider(card);
        addGuideStep(card, "2", "粘贴并解析", "点「粘贴」读取剪贴板，解析视频信息");
        addDivider(card);
        addGuideStep(card, "3", "保存到相册", "预览确认后，保存视频备份到相册");
        addDivider(card);

        TextView supported = Ui.text(this, "适用链接", 12, R.color.text_secondary, false);
        card.addView(supported, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams chipsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        chipsLp.topMargin = Ui.dp(this, 10);
        card.addView(chips, chipsLp);

        String[] labels = new String[]{"公开短视频", "公开网页", "通用直链"};
        for (int i = 0; i < labels.length; i++) {
            TextView chip = Ui.chip(this, labels[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                lp.leftMargin = Ui.dp(this, 8);
            }
            chips.addView(chip, lp);
        }
        return card;
    }

    private void addGuideStep(LinearLayout parent, String index, String title, String desc) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = Ui.dp(this, 16);
        parent.addView(row, rowLp);

        TextView idx = Ui.text(this, index, 13, R.color.brand, true);
        idx.setGravity(Gravity.CENTER);
        idx.setBackground(Ui.circle(Ui.color(this, R.color.brand_soft)));
        LinearLayout.LayoutParams idxLp = new LinearLayout.LayoutParams(Ui.dp(this, 26), Ui.dp(this, 26));
        idxLp.rightMargin = Ui.dp(this, 12);
        row.addView(idx, idxLp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.START);
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        col.addView(Ui.medium(this, title, 14, R.color.text_primary),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView descView = Ui.text(this, desc, 12, R.color.text_secondary, false);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = Ui.dp(this, 3);
        col.addView(descView, descLp);
    }

    private void addDivider(LinearLayout parent) {
        View divider = new View(this);
        divider.setBackgroundColor(Ui.color(this, R.color.divider));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1));
        lp.topMargin = Ui.dp(this, 16);
        parent.addView(divider, lp);
    }

    private LinearLayout buildFooter() {
        LinearLayout footerCol = new LinearLayout(this);
        footerCol.setOrientation(LinearLayout.VERTICAL);
        footerCol.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView disclaimer = Ui.text(this, "仅用于个人学习与已获授权的视频备份，请勿传播或用于商业用途",
                11, R.color.text_tertiary, false);
        disclaimer.setGravity(Gravity.CENTER);
        footerCol.addView(disclaimer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout links = new LinearLayout(this);
        links.setOrientation(LinearLayout.HORIZONTAL);
        links.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams linksLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        linksLp.topMargin = Ui.dp(this, 12);
        footerCol.addView(links, linksLp);

        TextView feedback = Ui.text(this, "问题反馈", 12, R.color.brand, false);
        feedback.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, FeedbackActivity.class));
            }
        });
        links.addView(feedback);

        TextView privacy = Ui.text(this, "隐私政策与用户协议", 12, R.color.brand, false);
        LinearLayout.LayoutParams privacyLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        privacyLp.leftMargin = Ui.dp(this, 18);
        privacy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, PrivacyActivity.class));
            }
        });
        links.addView(privacy, privacyLp);
        return footerCol;
    }

    private LinearLayout buildBottomBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 14));
        bar.setBackground(Ui.rounded(this, R.color.card_bg, 0));
        bar.setElevation(Ui.dp(this, 8));
        bar.setVisibility(View.GONE);

        saveProgressWrap = new LinearLayout(this);
        saveProgressWrap.setOrientation(LinearLayout.VERTICAL);
        saveProgressWrap.setVisibility(View.GONE);
        bar.addView(saveProgressWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        saveProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        saveProgressBar.setMax(100);
        saveProgressBar.setProgressTintList(ColorStateList.valueOf(Ui.color(this, R.color.brand)));
        saveProgressBar.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.color(this, R.color.divider)));
        saveProgressWrap.addView(saveProgressBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 4)));

        LinearLayout hintRow = new LinearLayout(this);
        hintRow.setOrientation(LinearLayout.HORIZONTAL);
        hintRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hintRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hintRowLp.topMargin = Ui.dp(this, 6);
        saveProgressWrap.addView(hintRow, hintRowLp);

        saveHint = Ui.text(this, "正在下载 0%", 12, R.color.text_secondary, false);
        hintRow.addView(saveHint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        savePercentView = Ui.medium(this, "0%", 12, R.color.brand);
        hintRow.addView(savePercentView);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsLp.topMargin = Ui.dp(this, 12);
        bar.addView(buttons, buttonsLp);

        saveButton = Ui.medium(this, "↓  保存到相册", 15, R.color.text_primary);
        saveButton.setTextColor(0xFFFFFFFF);
        saveButton.setGravity(Gravity.CENTER);
        saveButton.setBackground(Ui.rounded(this, R.color.brand, 15));
        saveButton.setClickable(true);
        saveButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveVideo();
            }
        });
        buttons.addView(saveButton, new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 2f));

        copyButton = Ui.medium(this, "复制直链", 15, R.color.text_primary);
        copyButton.setGravity(Gravity.CENTER);
        copyButton.setBackground(Ui.rounded(this, R.color.card_bg_soft, 15));
        copyButton.setClickable(true);
        copyButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyDirectLink();
            }
        });
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 1f);
        copyLp.leftMargin = Ui.dp(this, 12);
        buttons.addView(copyButton, copyLp);
        return bar;
    }

    private FrameLayout buildProcessingOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0x6B000000);
        overlay.setVisibility(View.GONE);
        overlay.setClickable(true);
        ProcessingRingView ring = new ProcessingRingView(this, "解析中", -1, null);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.dp(this, 220), Ui.dp(this, 220), Gravity.CENTER);
        overlay.addView(ring, lp);
        return overlay;
    }

    @Override
    public void onBackPressed() {
        if (savedOverlay != null && savedOverlay.getVisibility() == View.VISIBLE) {
            saveDoneView.dismiss();
            return;
        }
        if (bootOverlay != null && bootOverlay.getVisibility() == View.VISIBLE) {
            return;
        }
        super.onBackPressed();
    }

    private FrameLayout buildSavedOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0x9E000000);
        overlay.setVisibility(View.GONE);
        overlay.setClickable(true);
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (saveDoneView != null) {
                    saveDoneView.dismiss();
                }
            }
        });
        saveDoneView = new SaveDoneView(this, "视频保存完毕", "已存入手机相册，可在相册中查看");
        int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.82f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        overlay.addView(saveDoneView, lp);
        return overlay;
    }

    private void updatePlatform(String text) {
        String url = VideoParser.extractUrl(text);
        platform = url.length() == 0 ? "" : VideoParser.detectPlatform(url);
        refreshPlatform();
    }

    private String platformLabel() {
        if (platform.length() == 0) {
            return "自动识别平台";
        }
        if (platform.equals("通用")) {
            return "通用链接";
        }
        return platform;
    }

    private int platformColor() {
        if (platform.equals("抖音")) {
            return 0xFFFE2C55;
        }
        if (platform.equals("快手")) {
            return 0xFFFF6A00;
        }
        if (platform.equals("微信视频")) {
            return 0xFF07C160;
        }
        if (platform.equals("今日头条")) {
            return 0xFFFF403A;
        }
        if (platform.equals("通用")) {
            return 0xFF8E8E93;
        }
        return 0xFFB9BEC8;
    }

    private void refreshPlatform() {
        platformLabelView.setText(platformLabel());
        int color = platform.length() > 0 ? platformColor() : Ui.color(this, R.color.text_secondary);
        platformLabelView.setTextColor(color);
        platformDot.setBackground(Ui.circle(platformColor()));
        clearText.setVisibility(inputText.length() > 0 ? View.VISIBLE : View.GONE);
    }

    private void refreshError() {
        boolean show = errorText.length() > 0;
        errorSection.setVisibility(show ? View.VISIBLE : View.GONE);
        errorTextView.setText(errorText);
        helperRow.setVisibility(show && needsChannelsHelper() ? View.VISIBLE : View.GONE);
    }

    private boolean needsChannelsHelper() {
        return errorText.contains("视频号") || errorText.contains("token") || errorText.contains("短链");
    }

    private String buildResolution(int width, int height) {
        if (width > 0 && height > 0) {
            return width + " × " + height;
        }
        return "";
    }

    private String buildDuration(long durationMs) {
        if (durationMs <= 0) {
            return "";
        }
        long totalSeconds = durationMs / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        String secondText = seconds < 10 ? "0" + seconds : String.valueOf(seconds);
        return minutes + ":" + secondText;
    }

    private void readClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) {
                Ui.toast(this, "剪贴板为空");
                return;
            }
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                Ui.toast(this, "剪贴板为空");
                return;
            }
            String content = "";
            for (int i = 0; i < clip.getItemCount(); i++) {
                CharSequence cs = clip.getItemAt(i).coerceToText(this);
                if (cs != null && cs.length() > 0) {
                    content = cs.toString();
                    break;
                }
            }
            String url = VideoParser.extractUrl(content);
            if (url.length() == 0) {
                Ui.toast(this, "剪贴板中没有可用链接");
                return;
            }
            inputText = url;
            inputEdit.setText(url);
            updatePlatform(url);
            errorText = "";
            refreshError();
            startParse();
        } catch (Exception e) {
            Ui.toast(this, "读取剪贴板失败，请长按输入框手动粘贴");
        }
    }

    private void refreshParseButton() {
        parseProgress.setVisibility(isParsing ? View.VISIBLE : View.GONE);
        parseLabel.setText(isParsing ? "正在解析…" : "解析视频");
        parseButton.setEnabled(!isParsing);
        parseButton.setAlpha(isParsing ? 0.75f : 1f);
        processingOverlay.setVisibility(isParsing ? View.VISIBLE : View.GONE);
    }

    private void startParse() {
        if (isParsing) {
            return;
        }
        final String url = VideoParser.extractUrl(inputText);
        if (url.length() == 0) {
            errorText = "请先粘贴公开的视频分享链接";
            refreshError();
            return;
        }
        isParsing = true;
        errorText = "";
        parsed = false;
        previewFailed = false;
        savePercent = 0;
        refreshError();
        refreshParseButton();
        refreshPreview();
        refreshBottomBar();
        stopPreview();

        final String rawInput = inputText;
        parseExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final VideoInfo info = VideoParser.parseVideoLink(rawInput);
                    if (info.videoUrl == null || info.videoUrl.length() == 0) {
                        throw new RuntimeException("未解析到可下载的视频地址");
                    }
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            onParseSuccess(info);
                        }
                    });
                } catch (Exception e) {
                    String msg = e.getMessage();
                    if (msg == null || msg.length() == 0) {
                        msg = "解析失败，请检查链接后重试";
                    }
                    final String finalMsg = msg;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            onParseFailure(finalMsg, url);
                        }
                    });
                }
            }
        });
    }

    private void onParseSuccess(VideoInfo info) {
        isParsing = false;
        refreshParseButton();
        videoTitle = info.title == null ? "" : info.title;
        videoAuthor = info.author == null ? "" : info.author;
        coverUrl = info.coverUrl == null ? "" : info.coverUrl;
        videoUrl = info.videoUrl == null ? "" : info.videoUrl;
        videoReferer = info.referer == null ? "" : info.referer;
        platform = info.platform == null ? "" : info.platform;
        resolution = buildResolution(info.width, info.height);
        durationText = buildDuration(info.durationMs);
        previewFailed = false;
        parsed = true;
        refreshPlatform();
        refreshPreview();
        refreshBottomBar();
        scrollView.postDelayed(new Runnable() {
            @Override
            public void run() {
                scrollView.fullScroll(View.FOCUS_DOWN);
            }
        }, 260);
    }

    private void onParseFailure(String message, String url) {
        isParsing = false;
        refreshParseButton();
        errorText = message;
        refreshError();
        refreshPreview();
        refreshBottomBar();
        if (url.contains("weixin.qq.com/sph") || url.contains("/sph/")) {
            openChannels(url);
        }
    }

    private void refreshPreview() {
        previewCard.setVisibility(parsed ? View.VISIBLE : View.GONE);
        guideCard.setVisibility(parsed ? View.GONE : View.VISIBLE);
        previewPlatformBadge.setText(platformLabel());
        if (durationText.length() > 0) {
            previewDurationBadge.setText(durationText);
            previewDurationBadge.setVisibility(View.VISIBLE);
        } else {
            previewDurationBadge.setVisibility(View.GONE);
        }
        previewTitle.setText(videoTitle.length() > 0 ? videoTitle : "视频已解析");
        previewAuthor.setText("@" + (videoAuthor.length() > 0 ? videoAuthor : "未知作者"));
        if (resolution.length() > 0) {
            previewResolutionChip.setText(resolution);
            previewResolutionChip.setVisibility(View.VISIBLE);
        } else {
            previewResolutionChip.setVisibility(View.GONE);
        }
        previewFailedText.setVisibility(previewFailed ? View.VISIBLE : View.GONE);

        LinearLayout.LayoutParams footerLp = (LinearLayout.LayoutParams) footer.getLayoutParams();
        footerLp.bottomMargin = Ui.dp(this, parsed ? 110 : 28);
        footer.setLayoutParams(footerLp);

        if (parsed && videoUrl.length() > 0) {
            loadCover(coverUrl);
        }
    }

    private void loadCover(final String url) {
        coverImage.setImageDrawable(null);
        coverImage.setVisibility(View.VISIBLE);
        playOverlay.setVisibility(View.VISIBLE);
        previewFailedText.setVisibility(View.GONE);
        if (url == null || url.length() == 0) {
            coverImage.setImageDrawable(null);
            return;
        }
        coverExecutor.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bitmap = fetchBitmap(url, videoReferer);
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (parsed && url.equals(coverUrl) && bitmap != null) {
                            coverImage.setImageBitmap(bitmap);
                        }
                    }
                });
            }
        });
    }

    private Bitmap fetchBitmap(String url, String referer) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("User-Agent", MOBILE_UA);
            if (referer != null && referer.length() > 0) {
                conn.setRequestProperty("Referer", referer);
            }
            if (conn.getResponseCode() >= 400) {
                return null;
            }
            return BitmapFactory.decodeStream(conn.getInputStream());
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private void startPreview() {
        if (videoUrl.length() == 0) {
            return;
        }
        previewFailed = false;
        previewFailedText.setVisibility(View.GONE);
        coverImage.setVisibility(View.GONE);
        playOverlay.setVisibility(View.GONE);
        videoView.setVisibility(View.VISIBLE);
        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", MOBILE_UA);
        if (videoReferer.length() > 0) {
            headers.put("Referer", videoReferer);
        }
        try {
            videoView.setVideoURI(Uri.parse(videoUrl), headers);
            MediaController controller = new MediaController(this);
            controller.setAnchorView(videoView);
            videoView.setMediaController(controller);
            videoView.setOnPreparedListener(new android.media.MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(android.media.MediaPlayer mp) {
                    mp.setLooping(false);
                    videoView.start();
                }
            });
            videoView.setOnErrorListener(new android.media.MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(android.media.MediaPlayer mp, int what, int extra) {
                    previewFailed = true;
                    previewFailedText.setVisibility(View.VISIBLE);
                    videoView.setVisibility(View.GONE);
                    coverImage.setVisibility(View.VISIBLE);
                    playOverlay.setVisibility(View.VISIBLE);
                    return true;
                }
            });
            videoView.requestFocus();
        } catch (Exception e) {
            previewFailed = true;
            previewFailedText.setVisibility(View.VISIBLE);
            videoView.setVisibility(View.GONE);
            coverImage.setVisibility(View.VISIBLE);
            playOverlay.setVisibility(View.VISIBLE);
        }
    }

    private void stopPreview() {
        try {
            videoView.stopPlayback();
        } catch (Exception ignored) {
        }
        videoView.setVisibility(View.GONE);
        previewFailedText.setVisibility(View.GONE);
        coverImage.setVisibility(View.GONE);
        playOverlay.setVisibility(View.VISIBLE);
    }

    private void copyDirectLink() {
        if (videoUrl.length() == 0) {
            return;
        }
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) {
                Ui.toast(this, "复制失败，请重试");
                return;
            }
            cm.setPrimaryClip(ClipData.newPlainText("video", videoUrl));
            Ui.toast(this, "视频直链已复制");
        } catch (Exception e) {
            Ui.toast(this, "复制失败，请重试");
        }
    }

    private String saveHintText() {
        if (savePercent >= 99) {
            return "正在写入相册…";
        }
        return "正在下载 " + savePercent + "%";
    }

    private void refreshBottomBar() {
        bottomBar.setVisibility(parsed ? View.VISIBLE : View.GONE);
        saveProgressWrap.setVisibility(isSaving ? View.VISIBLE : View.GONE);
        saveProgressBar.setProgress(savePercent);
        saveHint.setText(saveHintText());
        savePercentView.setText(savePercent + "%");
        saveButton.setText(isSaving ? "保存中…" : "↓  保存到相册");
        saveButton.setEnabled(!isSaving);
        saveButton.setAlpha(isSaving ? 0.72f : 1f);
        copyButton.setEnabled(!isSaving);
    }

    private void saveVideo() {
        if (isSaving || videoUrl.length() == 0) {
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingSaveAfterPermission = true;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
            return;
        }
        isSaving = true;
        savePercent = 0;
        refreshBottomBar();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        final String url = videoUrl;
        final String title = videoTitle;
        final String referer = videoReferer;
        saveExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final boolean saved = VideoSaver.saveVideoToGallery(getApplicationContext(), url, title, referer,
                            new VideoSaver.ProgressListener() {
                                @Override
                                public void onProgress(final int percent) {
                                    mainHandler.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (isSaving && percent != savePercent) {
                                                savePercent = percent;
                                                refreshBottomBar();
                                            }
                                        }
                                    });
                                }
                            });
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                            isSaving = false;
                            savePercent = 0;
                            refreshBottomBar();
                            if (saved) {
                                showSavedPanel();
                                Ui.toastLong(MainActivity.this, "视频保存完毕，已存入相册");
                            } else {
                                Ui.toast(MainActivity.this, "已取消保存");
                            }
                        }
                    });
                } catch (final Exception e) {
                    String msg = e.getMessage();
                    final String finalMsg = (msg == null || msg.length() == 0) ? "保存失败，请重试" : msg;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                            isSaving = false;
                            savePercent = 0;
                            refreshBottomBar();
                            Ui.toast(MainActivity.this, finalMsg);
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
        savedFx = true;
        savedOverlay.setVisibility(View.VISIBLE);
        saveDoneView.start(new Runnable() {
            @Override
            public void run() {
                savedOverlay.setVisibility(View.GONE);
                savedFx = false;
            }
        });
    }

    private void openChannels(String pendingLink) {
        Intent intent = new Intent(this, ChannelsActivity.class);
        if (pendingLink != null && pendingLink.length() > 0) {
            intent.putExtra(ChannelsActivity.EXTRA_CHANNELS_LINK, pendingLink);
        }
        startActivity(intent);
    }
}
