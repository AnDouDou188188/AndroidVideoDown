package com.ayf.androidvideodown.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

public class SaveDoneView extends LinearLayout {

    private boolean closed = false;
    private Runnable closeAction;
    private final Runnable autoClose = new Runnable() {
        @Override
        public void run() {
            dismiss();
        }
    };

    public SaveDoneView(Context context, String titleText, String subtitleText) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setBackground(Ui.roundedColor(0xFF2B2B33, Ui.dp(context, 24)));
        setPadding(Ui.dp(context, 24), Ui.dp(context, 28), Ui.dp(context, 24), Ui.dp(context, 22));

        TextView check = Ui.text(context, "✓", 40, com.ayf.androidvideodown.R.color.text_primary, true);
        check.setTextColor(0xFFFFFFFF);
        check.setGravity(Gravity.CENTER);
        check.setBackground(Ui.circle(0xFF07C160));
        LayoutParams checkLp = new LayoutParams(Ui.dp(context, 76), Ui.dp(context, 76));
        addView(check, checkLp);

        TextView title = Ui.text(context, titleText, 20, com.ayf.androidvideodown.R.color.text_primary, true);
        title.setTextColor(0xFFFFFFFF);
        title.setGravity(Gravity.CENTER);
        LayoutParams titleLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Ui.dp(context, 12);
        addView(title, titleLp);

        TextView subtitle = Ui.text(context, subtitleText, 13, com.ayf.androidvideodown.R.color.text_secondary, false);
        subtitle.setTextColor(0xD1FFFFFF);
        subtitle.setGravity(Gravity.CENTER);
        LayoutParams subLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        subLp.topMargin = Ui.dp(context, 12);
        addView(subtitle, subLp);

        TextView hint = Ui.text(context, "点击任意位置关闭", 11, com.ayf.androidvideodown.R.color.text_tertiary, false);
        hint.setTextColor(0x8CFFFFFF);
        hint.setGravity(Gravity.CENTER);
        LayoutParams hintLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = Ui.dp(context, 12);
        addView(hint, hintLp);
    }

    public void start(Runnable onClose) {
        this.closeAction = onClose;
        this.closed = false;
        postDelayed(autoClose, 3000);
    }

    public void dismiss() {
        if (closed) {
            return;
        }
        closed = true;
        removeCallbacks(autoClose);
        Runnable action = closeAction;
        closeAction = null;
        if (action != null) {
            action.run();
        }
    }

    public void cancel() {
        closed = true;
        removeCallbacks(autoClose);
        closeAction = null;
    }
}
