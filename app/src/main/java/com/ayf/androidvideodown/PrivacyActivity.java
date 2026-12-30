package com.ayf.androidvideodown;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ayf.androidvideodown.ui.Ui;

public class PrivacyActivity extends Activity {

    private final String[] policyLines = new String[]{
            "一、我们如何收集和使用信息",
            "本应用为本地工具，不提供账号注册或登录，不收集姓名、手机号、位置、通讯录、设备标识符等个人信息。您手动粘贴的视频分享链接仅用于本机解析与下载；保存视频时通过系统相册创建弹窗由您确认，视频直接写入系统相册，不上传至任何服务器。",
            "二、剪贴板说明",
            "仅在您点击系统「粘贴」按钮后，应用才会读取剪贴板文本用于提取链接。应用不会在后台、启动时或未操作时自动读取剪贴板。",
            "三、权限说明",
            "网络权限（INTERNET）：用于访问您主动提供的公开视频链接并下载视频。相册写入：使用系统提供的资源创建确认弹窗，不申请长期相册或存储权限。",
            "四、第三方服务与数据共享",
            "本应用不集成第三方广告、统计或推送 SDK，不向第三方出售、共享或转让您的个人信息。",
            "五、数据存储与删除",
            "应用仅使用系统缓存目录暂存下载中的视频，保存完成或失败后自动清理。您可卸载应用或清理应用缓存以删除本地数据。",
            "六、未成年人保护",
            "未成年人应在监护人指导下使用本应用，并遵守相关法律法规及平台规则。",
            "七、用户义务与版权声明",
            "本应用不提供自有视频内容，仅提供链接解析与本地保存功能。您应确保对解析、保存的内容拥有著作权或已获得合法授权，不得用于侵权、传播、商业使用或其他违法用途。",
            "八、政策更新与联系方式",
            "本政策随版本更新而调整，更新后将在本页面公布。如对本政策或应用有疑问，可通过首页底部「问题反馈」、应用市场详情页公示的联系方式，或项目主页 https://github.com/AnDouDou188188/AndroidVideoDown 与我们联系。"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.page_bg));

        View.OnClickListener back = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        };
        root.addView(Ui.topBar(this, "隐私政策与用户协议", null, back),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(scroll, scrollLp);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.START);
        content.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), Ui.dp(this, 32));
        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = Ui.text(this, "隐私政策", 18, R.color.text_primary, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        content.addView(title, titleLp);

        for (int i = 0; i < policyLines.length; i++) {
            TextView line = Ui.text(this, policyLines[i], 13, R.color.text_secondary, false);
            line.setLineSpacing(Ui.dp(this, 4), 1f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 14);
            content.addView(line, lp);
        }

        TextView date = Ui.text(this, "更新日期：2026年12月29日", 12, R.color.text_tertiary, false);
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        dateLp.topMargin = Ui.dp(this, 22);
        content.addView(date, dateLp);

        setContentView(root);
    }
}
