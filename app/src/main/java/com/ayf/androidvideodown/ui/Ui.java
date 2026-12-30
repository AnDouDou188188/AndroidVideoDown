package com.ayf.androidvideodown.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public final class Ui {

    private Ui() {
    }

    public static float density(Context context) {
        return context.getResources().getDisplayMetrics().density;
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static int sp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value,
                context.getResources().getDisplayMetrics()));
    }

    public static int color(Context context, int colorRes) {
        return context.getColor(colorRes);
    }

    public static GradientDrawable rounded(Context context, int colorRes, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color(context, colorRes));
        d.setCornerRadius(dp(context, radiusDp));
        return d;
    }

    public static GradientDrawable roundedColor(int color, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    public static GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    public static TextView text(Context context, CharSequence content, float sizeSp, int colorRes, boolean bold) {
        TextView tv = new TextView(context);
        tv.setText(content);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        tv.setTextColor(color(context, colorRes));
        tv.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setIncludeFontPadding(true);
        return tv;
    }

    public static TextView medium(Context context, CharSequence content, float sizeSp, int colorRes) {
        TextView tv = text(context, content, sizeSp, colorRes, false);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return tv;
    }

    public static TextView chip(Context context, String content) {
        TextView tv = text(context, content, 11, com.ayf.androidvideodown.R.color.text_secondary, false);
        tv.setPadding(dp(context, 7), dp(context, 3), dp(context, 7), dp(context, 3));
        tv.setBackground(rounded(context, com.ayf.androidvideodown.R.color.card_bg_soft, 6));
        return tv;
    }

    public static LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    public static LinearLayout.LayoutParams lpMatch() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams lpWeight(float weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
    }

    public static void toast(Context context, String message) {
        Toast.makeText(context.getApplicationContext(), message, Toast.LENGTH_SHORT).show();
    }

    public static void toastLong(Context context, String message) {
        Toast.makeText(context.getApplicationContext(), message, Toast.LENGTH_LONG).show();
    }

    public static TextView button(Context context, String label, int bgColorRes, int textColorRes, float radiusDp) {
        TextView tv = medium(context, label, 15, textColorRes);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(rounded(context, bgColorRes, radiusDp));
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    public static LinearLayout topBar(Context context, String title, String subtitle, View.OnClickListener back) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 8));

        TextView backView = text(context, "‹", 26, com.ayf.androidvideodown.R.color.text_primary, false);
        backView.setGravity(Gravity.CENTER);
        backView.setOnClickListener(back);
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(dp(context, 32),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        backLp.rightMargin = dp(context, 10);
        row.addView(backView, backLp);

        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleView = text(context, title, 17, com.ayf.androidvideodown.R.color.text_primary, true);
        titles.addView(titleView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        if (subtitle != null && subtitle.length() > 0) {
            TextView subtitleView = text(context, subtitle, 11, com.ayf.androidvideodown.R.color.text_secondary, false);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(context, 2);
            titles.addView(subtitleView, subLp);
        }
        row.addView(titles);
        return row;
    }

    public static void styleInput(android.widget.EditText edit, Context context, boolean multiline) {
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        edit.setTextColor(color(context, com.ayf.androidvideodown.R.color.text_primary));
        edit.setHintTextColor(color(context, com.ayf.androidvideodown.R.color.text_tertiary));
        edit.setBackground(rounded(context, com.ayf.androidvideodown.R.color.card_bg_soft, 12));
        edit.setPadding(dp(context, 12), dp(context, 12), dp(context, 12), dp(context, 12));
        edit.setGravity(multiline ? (Gravity.TOP | Gravity.START) : (Gravity.CENTER_VERTICAL | Gravity.START));
    }
}
