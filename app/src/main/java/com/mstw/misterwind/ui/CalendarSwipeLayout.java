package com.mstw.misterwind.ui;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;
import java.util.function.Consumer;

/** Lets month cells remain tappable while the whole calendar can be folded with a swipe. */
public final class CalendarSwipeLayout extends LinearLayout {
    private float downX,downY;private boolean dragging;
    private Consumer<Float> vertical;
    public CalendarSwipeLayout(Context context){super(context);setOrientation(VERTICAL);setLayoutTransition(null);}
    public void onVerticalSwipe(Consumer<Float> action){vertical=action;}
    @Override public boolean onInterceptTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){downX=event.getX();downY=event.getY();dragging=false;}
        if(event.getActionMasked()==MotionEvent.ACTION_MOVE && Math.abs(event.getY()-downY)>ViewConfiguration.get(getContext()).getScaledTouchSlop()*2 && Math.abs(event.getY()-downY)>Math.abs(event.getX()-downX)){
            dragging=true;return true;
        }
        return super.onInterceptTouchEvent(event);
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_UP){
            float distance=event.getY()-downY;
            if(dragging && Math.abs(distance)>UiKit.dp(getContext(),32) && vertical!=null)vertical.accept(distance);
            dragging=false;return true;
        }
        if(event.getActionMasked()==MotionEvent.ACTION_CANCEL){dragging=false;return true;}
        return true;
    }
}
