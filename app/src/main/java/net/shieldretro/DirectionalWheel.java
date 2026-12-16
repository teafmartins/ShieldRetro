package net.shieldretro;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/** A digital, eight-direction joystick. Its output uses the RetroPad direction bits. */
final class DirectionalWheel extends View {
    interface Listener {void onDirections(int mask);}
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Listener listener;
    private int pointer=-1,mask;
    private float knobX,knobY;
    DirectionalWheel(Context context,Listener listener){
        super(context);this.listener=listener;setClickable(true);
        setContentDescription("Directional joystick. Drag for up, down, left and right.");
    }
    private float radius(){return Math.max(1,Math.min(getWidth(),getHeight())*.46f);}
    static int directionMask(float x,float y,float radius){
        if(radius<=0||Math.hypot(x,y)<radius*.22)return 0;
        float ax=Math.abs(x),ay=Math.abs(y);
        int bits=0;
        if(ax>=ay*.41421356f&&ax>0)bits|=1<<(x<0?6:7);
        if(ay>=ax*.41421356f&&ay>0)bits|=1<<(y<0?4:5);
        return bits;
    }
    private void update(float x,float y){
        float r=radius(),dx=x-getWidth()*.5f,dy=y-getHeight()*.5f;
        double length=Math.hypot(dx,dy);float limit=r*.47f;
        float scale=length>limit?(float)(limit/length):1;
        knobX=dx*scale;knobY=dy*scale;
        int next=directionMask(dx,dy,r);if(next!=mask){mask=next;listener.onDirections(mask);}
        invalidate();
    }
    void reset(boolean notify){
        pointer=-1;knobX=knobY=0;boolean changed=mask!=0;mask=0;invalidate();
        if(notify&&changed)listener.onDirections(0);
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        int action=event.getActionMasked(),index=event.getActionIndex();
        if(action==MotionEvent.ACTION_DOWN){
            float dx=event.getX(index)-getWidth()*.5f,dy=event.getY(index)-getHeight()*.5f;
            if(Math.hypot(dx,dy)>radius()*1.08f)return false;
            pointer=event.getPointerId(index);getParent().requestDisallowInterceptTouchEvent(true);update(event.getX(index),event.getY(index));return true;
        }
        if(action==MotionEvent.ACTION_MOVE){int p=event.findPointerIndex(pointer);if(p>=0)update(event.getX(p),event.getY(p));return true;}
        if(action==MotionEvent.ACTION_CANCEL){reset(true);return true;}
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP){
            if(event.getPointerId(index)==pointer){reset(true);if(action==MotionEvent.ACTION_UP)performClick();}
            return true;
        }
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);float cx=getWidth()*.5f,cy=getHeight()*.5f,r=radius();
        paint.setStyle(Paint.Style.FILL);paint.setColor(0xe3263a40);canvas.drawCircle(cx,cy,r,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,r*.025f));paint.setColor(0xff78918f);canvas.drawCircle(cx,cy,r,paint);
        paint.setStyle(Paint.Style.FILL);paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextSize(r*.25f);paint.setTextAlign(Paint.Align.CENTER);
        arrow(canvas,"▲",cx,cy-r*.74f,4);arrow(canvas,"▼",cx,cy+r*.74f,5);arrow(canvas,"◀",cx-r*.76f,cy,6);arrow(canvas,"▶",cx+r*.76f,cy,7);
        paint.setColor(mask==0?0xff455c62:0xffa7e66c);canvas.drawCircle(cx+knobX,cy+knobY,r*.37f,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,r*.025f));paint.setColor(mask==0?0xffa6b9b5:0xffd9f6b9);canvas.drawCircle(cx+knobX,cy+knobY,r*.37f,paint);paint.setStyle(Paint.Style.FILL);
    }
    private void arrow(Canvas c,String label,float x,float y,int bit){
        paint.setColor((mask&(1<<bit))!=0?0xffa7e66c:0xffd5e0dc);c.drawText(label,x,y-(paint.ascent()+paint.descent())*.5f,paint);
    }
}
