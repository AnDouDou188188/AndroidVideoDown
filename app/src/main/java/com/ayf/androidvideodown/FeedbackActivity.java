package com.ayf.androidvideodown;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ayf.androidvideodown.ui.Ui;

public class FeedbackActivity extends Activity {

    private EditText feedbackEdit;
    private EditText contactEdit;

    private String feedbackText = "";
    private String contactText = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.page_bg));

        root.addView(Ui.topBar(this, "问题反馈", null, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.START);
        content.setPadding(Ui.dp(this, 20), Ui.dp(this, 4), Ui.dp(this, 20), Ui.dp(this, 32));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));
        card.setBackground(Ui.rounded(this, R.color.card_bg, 20));
        content.addView(card, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView descLabel = Ui.medium(this, "问题描述", 14, R.color.text_primary);
        card.addView(descLabel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        feedbackEdit = new EditText(this);
        feedbackEdit.setHint("请描述遇到的问题、复现步骤与期望结果，例如：粘贴链接后解析失败 / 保存提示异常…");
        Ui.styleInput(feedbackEdit, this, true);
        feedbackEdit.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        feedbackEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                feedbackText = s.toString();
            }
        });
        LinearLayout.LayoutParams feedbackLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 160));
        feedbackLp.topMargin = Ui.dp(this, 8);
        card.addView(feedbackEdit, feedbackLp);

        TextView contactLabel = Ui.medium(this, "联系方式（可选）", 14, R.color.text_primary);
        LinearLayout.LayoutParams contactLabelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        contactLabelLp.topMargin = Ui.dp(this, 14);
        card.addView(contactLabel, contactLabelLp);

        contactEdit = new EditText(this);
        contactEdit.setHint("邮箱 / QQ / 微信，方便我们回复您");
        Ui.styleInput(contactEdit, this, false);
        contactEdit.setSingleLine(true);
        contactEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                contactText = s.toString();
            }
        });
        LinearLayout.LayoutParams contactLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 48));
        contactLp.topMargin = Ui.dp(this, 8);
        card.addView(contactEdit, contactLp);

        TextView issueButton = Ui.button(this, "前往 GitHub 提交 Issue", R.color.brand, R.color.card_bg, 15);
        issueButton.setTextColor(0xFFFFFFFF);
        issueButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openGithubIssue();
            }
        });
        LinearLayout.LayoutParams issueLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 50));
        issueLp.topMargin = Ui.dp(this, 16);
        content.addView(issueButton, issueLp);

        TextView copyButton = Ui.button(this, "复制反馈内容", R.color.brand_soft, R.color.brand, 15);
        copyButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyFeedback();
            }
        });
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, 50));
        copyLp.topMargin = Ui.dp(this, 16);
        content.addView(copyButton, copyLp);

        TextView footnote = Ui.text(this,
                "反馈将提交至项目 GitHub Issues：\nhttps://github.com/AnDouDou188188/AndroidVideoDown/issues\n如无法打开浏览器，可先复制反馈内容，再到 GitHub 手动提交。",
                12, R.color.text_secondary, false);
        footnote.setLineSpacing(Ui.dp(this, 4), 1f);
        LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        footLp.topMargin = Ui.dp(this, 16);
        content.addView(footnote, footLp);

        setContentView(root);
    }

    private String buildFeedbackBody() {
        String description = feedbackText.trim();
        if (description.length() == 0) {
            description = "（请补充问题描述、复现步骤与期望结果）";
        }
        String contact = contactText.trim();
        String contactLine = contact.length() > 0 ? contact : "未填写";
        return "【视频备份助手问题反馈】\n"
                + "应用版本：1.0.3（1000003）\n"
                + "应用包名：com.ayf.androidvideodown\n"
                + "问题描述：" + description + "\n"
                + "联系方式：" + contactLine;
    }

    private void copyFeedback() {
        if (feedbackText.trim().length() == 0) {
            Ui.toast(this, "请先填写问题描述");
            return;
        }
        try {
            String body = buildFeedbackBody();
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) {
                Ui.toast(this, "复制失败，请重试");
                return;
            }
            cm.setPrimaryClip(ClipData.newPlainText("feedback", body));
            Ui.toast(this, "反馈内容已复制，可粘贴到 GitHub Issues 提交");
        } catch (Exception e) {
            Ui.toast(this, "复制失败，请重试");
        }
    }

    private void openGithubIssue() {
        if (feedbackText.trim().length() == 0) {
            Ui.toast(this, "请先填写问题描述");
            return;
        }
        String body = buildFeedbackBody();
        String url = "https://github.com/AnDouDou188188/AndroidVideoDown/issues/new?title="
                + Uri.encode("视频备份助手问题反馈") + "&body=" + Uri.encode(body);
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception e) {
            Ui.toast(this, "打开浏览器失败，请手动访问 GitHub Issues");
        }
    }
}
