package com.mstw.misterwind.ui;

import android.animation.LayoutTransition;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class UiKit {
    public static int PAPER = Color.rgb(242, 244, 251);
    public static int PAPER_LIGHT = Color.rgb(255, 253, 248);
    public static int PAPER_DEEP = Color.rgb(231, 230, 222);
    public static int INK = Color.rgb(37, 43, 42);
    public static int SEPIA = Color.rgb(103, 112, 109);
    public static int SAGE = Color.rgb(93, 152, 116);
    public static int RUST = Color.rgb(199, 120, 120);
    public static int BRASS = Color.rgb(93, 152, 116);
    public static int MUTED = Color.rgb(154, 161, 158);
    public static int FILL = Color.rgb(244, 241, 250);
    public static int ACCENT_LIGHT = Color.rgb(214, 229, 244);
    public static int SUCCESS_LIGHT = Color.rgb(207, 231, 212);

    public static int SURFACE = Color.WHITE;
    public static boolean LOG_MODE;
    public static void setLogMode(boolean on) {
        LOG_MODE=on;
        PAPER=on?0xFF10191F:0xFFF2F4FB; PAPER_LIGHT=on?0xFF19262E:0xFFFFFDF8;
        PAPER_DEEP=on?0xFF33454B:0xFFE7E6DE; SURFACE=on?0xFF19262E:Color.WHITE;
        INK=on?0xFFEAF3EF:0xFF252B2A; SEPIA=on?0xFFB1C1BF:0xFF67706D;
        SAGE=on?0xFF76CDB0:0xFF5D9874; RUST=on?0xFFF0A5A5:0xFFC77878;
        BRASS=SAGE; MUTED=on?0xFF9CAEB0:0xFF9AA19E; FILL=on?0xFF22333C:0xFFF4F1FA;
        ACCENT_LIGHT=on?0xFF263D50:0xFFD6E5F4; SUCCESS_LIGHT=on?0xFF244638:0xFFCFE7D4;
    }

    private UiKit() {
    }

    public static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static GradientDrawable background(int color, int strokeColor, float radiusDp, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (strokeColor != 0) {
            drawable.setStroke(dp(context, 1), strokeColor);
        }
        return drawable;
    }

    public static GradientDrawable gradient(int startColor, int endColor, float radiusDp, Context context) {
        // The journal design system is intentionally flat. Keep the old helper signature so
        // existing screens inherit the new palette without retaining decorative gradients.
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(startColor);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    public static TextView text(Context context, String value, float sp, int color, int style) {
        TextView textView = new TextView(context);
        textView.setText(value);
        textView.setTextSize(sp);
        textView.setTextColor(color);
        textView.setTypeface(Typeface.DEFAULT, style);
        textView.setIncludeFontPadding(true);
        return textView;
    }

    public static Button button(Context context, String label, int fill, int textColor) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setPadding(dp(context, 14), dp(context, 9), dp(context, 14), dp(context, 9));
        button.setText(label);
        button.setTextColor(textColor);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setLetterSpacing(0.01f);
        button.setBackground(background(fill, 0, 14, context));
        button.setGravity(Gravity.CENTER);
        button.setStateListAnimator(null);
        makePressable(button);
        return button;
    }

    public static EditText input(Context context, String hint) {
        EditText editText = new EditText(context);
        editText.setHint(hint);
        editText.setTextColor(INK);
        editText.setHintTextColor(MUTED);
        editText.setTextSize(15);
        editText.setSingleLine(false);
        editText.setBackground(background(PAPER_LIGHT, PAPER_DEEP, 14, context));
        editText.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));
        return editText;
    }

    public static LinearLayout vertical(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        LayoutTransition transition = new LayoutTransition();
        transition.setDuration(180);
        transition.setStartDelay(LayoutTransition.APPEARING, 20);
        transition.setInterpolator(LayoutTransition.APPEARING, new DecelerateInterpolator(1.6f));
        transition.setInterpolator(LayoutTransition.CHANGE_APPEARING, new DecelerateInterpolator(1.6f));
        layout.setLayoutTransition(transition);
        return layout;
    }

    public static LinearLayout horizontal(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    public static void margins(View view, int left, int top, int right, int bottom) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams marginParams = (ViewGroup.MarginLayoutParams) params;
            Context context = view.getContext();
            marginParams.setMargins(dp(context, left), dp(context, top), dp(context, right), dp(context, bottom));
            view.setLayoutParams(marginParams);
        }
    }

    public static void animateIn(View view) {
        view.setAlpha(0f);
        view.setTranslationY(dp(view.getContext(), 14));
        view.setScaleX(0.995f);
        view.setScaleY(0.995f);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(320)
                .setInterpolator(new DecelerateInterpolator(1.7f))
                .start();
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int count = Math.min(group.getChildCount(), 14);
            for (int i = 0; i < count; i++) {
                View child = group.getChildAt(i);
                child.setAlpha(0f);
                child.setTranslationY(dp(view.getContext(), 8));
                child.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(28L * i)
                        .setDuration(260)
                        .setInterpolator(new DecelerateInterpolator(1.6f))
                        .start();
            }
        }
    }

    public static void makePressable(View view) {
        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }
}
