# Shared UI primitives

## `app/src/main/java/com/mstw/misterwind/ui/UiKit.java`

`UiKit` is the app's custom, framework-free UI primitive layer. It owns color tokens, rounded backgrounds, buttons, inputs, row/column helpers, entrance motion, and press feedback.

```java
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
    public static final int PAPER = Color.rgb(247, 248, 252);
    public static final int PAPER_LIGHT = Color.WHITE;
    public static final int PAPER_DEEP = Color.rgb(226, 230, 240);
    public static final int INK = Color.rgb(25, 32, 52);
    public static final int SEPIA = Color.rgb(86, 97, 118);
    public static final int SAGE = Color.rgb(91, 109, 246);
    public static final int RUST = Color.rgb(240, 100, 100);
    public static final int BRASS = Color.rgb(47, 184, 136);
    public static final int MUTED = Color.rgb(130, 141, 163);
    public static final int FILL = Color.rgb(238, 241, 247);
    public static final int ACCENT_LIGHT = Color.rgb(235, 237, 255);
    public static final int SUCCESS_LIGHT = Color.rgb(231, 248, 241);

    private UiKit() {}

    public static int dp(Context context, float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static GradientDrawable background(int color, int strokeColor, float radiusDp, Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (strokeColor != 0) drawable.setStroke(dp(context, 1), strokeColor);
        return drawable;
    }

    public static GradientDrawable gradient(int startColor, int endColor, float radiusDp, Context context) {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{startColor, endColor});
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
        view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
                .setDuration(320).setInterpolator(new DecelerateInterpolator(1.7f)).start();
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int count = Math.min(group.getChildCount(), 14);
            for (int i = 0; i < count; i++) {
                View child = group.getChildAt(i);
                child.setAlpha(0f);
                child.setTranslationY(dp(view.getContext(), 8));
                child.animate().alpha(1f).translationY(0f).setStartDelay(28L * i)
                        .setDuration(260).setInterpolator(new DecelerateInterpolator(1.6f)).start();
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
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
                default: break;
            }
            return false;
        });
    }
}
```

The app has no third-party component library. All cards, dialogs, chips, and task rows are private builder methods in `MainActivity.java`.
