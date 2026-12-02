package com.mstw.misterwind.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import java.util.function.Consumer;

/** A labelled sliding ON/OFF toggle, usable with touch, keyboard and TalkBack. */
public final class LogModeSwitch extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean checked;
    private float progress;
    private ValueAnimator animator;
    private final Consumer<Boolean> change;
    public LogModeSwitch(Context context,boolean on,Consumer<Boolean> listener) {
        super(context); checked=on;progress=on?1:0;change=listener;
        setClickable(true);setFocusable(true);updateDescription();
        setOnClickListener(v -> toggle());
    }
    private void updateDescription() {setContentDescription("Log 模式，"+(checked?"已开启 ON":"已关闭 OFF"));}
    private void toggle() {
        if(animator!=null && animator.isRunning())return;
        checked=!checked;updateDescription();
        animator=ValueAnimator.ofFloat(progress,checked?1:0);animator.setDuration(260);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a->{progress=(float)a.getAnimatedValue();invalidate();});
        animator.addListener(new android.animation.AnimatorListenerAdapter(){
            private boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator animation){cancelled=true;}
            @Override public void onAnimationEnd(android.animation.Animator animation){if(!cancelled)change.accept(checked);}
        });animator.start();
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);float d=getResources().getDisplayMetrics().density;
        float w=getWidth(),h=getHeight(),trackH=30*d,top=(h-trackH)/2;
        paint.setColor(progress>.5f?0xFF76CDB0:0xFF9AA19E);
        canvas.drawRoundRect(new RectF(0,top,w,top+trackH),trackH/2,trackH/2,paint);
        paint.setColor(0xFF12251E);paint.setTextSize(10*d);paint.setTypeface(Typeface.DEFAULT_BOLD);
        canvas.drawText(progress>.5f?"ON":"OFF",progress>.5f?10*d:32*d,h/2+3.5f*d,paint);
        paint.setColor(Color.WHITE);float r=12*d;
        canvas.drawCircle(15*d+progress*(w-30*d),h/2,r,paint);
    }
    @Override protected void onDetachedFromWindow(){if(animator!=null)animator.cancel();super.onDetachedFromWindow();}
}
