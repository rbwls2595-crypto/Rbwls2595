package com.vanta.camera;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.FrameLayout;

/** Centers an undistorted aspect-ratio frame inside all available space. */
final class AspectFrame extends FrameLayout {
 private boolean landscape;
 AspectFrame(Context context, boolean wide) {
  super(context); landscape=wide; setBackgroundColor(Color.BLACK);
 }
 void setLandscape(boolean wide) {
  if(landscape!=wide){landscape=wide;requestLayout();}
 }
 @Override protected void onMeasure(int widthSpec,int heightSpec){
  super.onMeasure(widthSpec,heightSpec);
  int w=getMeasuredWidth(),h=getMeasuredHeight();
  int x=landscape?16:9,y=landscape?9:16;
  if((long)w*y>(long)h*x)w=h*x/y;else h=w*y/x;
  for(int i=0;i<getChildCount();i++)
   getChildAt(i).measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
 }
 @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
  for(int i=0;i<getChildCount();i++){
   View child=getChildAt(i);int w=child.getMeasuredWidth(),h=child.getMeasuredHeight();
   int x=(getWidth()-w)/2,y=(getHeight()-h)/2;
   child.layout(x,y,x+w,y+h);
  }
 }
}
