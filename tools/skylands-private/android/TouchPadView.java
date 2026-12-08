package dev.skylands.nativeapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.SparseIntArray;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;

/** A read-only visual overlay: each pointer owns its control until released. */
final class TouchPadView extends View {
    private static final int LEFT=-1, RIGHT=-2, LT=-3, RT=-4, TOGGLE=-5;
    private static final int UP=1, DOWN=2, DP_LEFT=4, DP_RIGHT=8, START=16, BACK=32,
        LS=64, RS=128, LB=256, RB=512, GUIDE=1024, A=4096, B=8192, X=16384, Y=32768;
    private static final class Control {
        int id; String label; float x,y,r;
        Control(int id,String label,float x,float y,float r) {
            this.id=id;this.label=label;this.x=x;this.y=y;this.r=r;
        }
        boolean contains(float px,float py) { return Math.hypot(px-x,py-y)<=r; }
    }
    private final ArrayList<Control> controls=new ArrayList<>();
    private final SparseIntArray owners=new SparseIntArray();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean shown=true, bridgeErrorLogged=false;
    private boolean lastValid=false,lastShown;
    private int lastButtons,lastLt,lastRt,lastLx,lastLy,lastRx,lastRy;
    private int lx,ly,rx,ry;
    private static final long PORTAL_PULSE_MS=220;
    private long portalPressedAt=-1;
    TouchPadView(Context context) {
        super(context);
        shown=context.getSharedPreferences("skylands_touch",Context.MODE_PRIVATE).getBoolean("visible",true);
        setFocusable(false);
        setContentDescription("Controle virtual Xbox 360");
    }
    private void add(int id,String text,float x,float y,float r) {
        controls.add(new Control(id,text,x,y,r));
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
        clear();
        controls.clear();
        float u=Math.min(w,h)/100f;
        if(u<=0) return;
        float L=18*u,R=w-18*u;
        add(TOGGLE,"TOUCH",w/2f-10*u,7*u,6*u);
        add(GUIDE,"PORTAL",w/2f+10*u,7*u,7*u);
        add(LT,"LT",9*u,12*u,6*u); add(LB,"LB",23*u,12*u,6*u);
        add(RT,"RT",w-9*u,12*u,6*u); add(RB,"RB",w-23*u,12*u,6*u);
        add(LEFT,"L",L,h-22*u,12*u); add(RIGHT,"R",w-39*u,h-17*u,10*u);
        add(UP,"▲",L,h-57*u,4.4f*u);add(DOWN,"▼",L,h-37*u,4.4f*u);
        add(DP_LEFT,"◀",L-10*u,h-47*u,4.4f*u);add(DP_RIGHT,"▶",L+10*u,h-47*u,4.4f*u);
        float cy=h-42*u,d=9.5f*u;
        add(Y,"Y",R,cy-d,6.2f*u); add(A,"A",R,cy+d,6.2f*u);
        add(X,"X",R-d,cy,6.2f*u); add(B,"B",R+d,cy,6.2f*u);
        add(BACK,"VIEW",w/2f-9*u,h-7*u,5*u);add(START,"MENU",w/2f+9*u,h-7*u,5*u);
        add(LS,"L3",L-9*u,h-7*u,4*u);add(RS,"R3",w-27*u,h-7*u,4*u);
    }
    private Control control(int id) { for(Control c:controls) if(c.id==id) return c;return null; }
    private boolean held(int id) {return owners.indexOfValue(id)>=0;}
    private int hit(float x,float y) {
        for(Control c:controls) if((shown||c.id==TOGGLE)&&c.contains(x,y)) return c.id;
        return 0;
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long elapsed=portalPressedAt<0?PORTAL_PULSE_MS:SystemClock.uptimeMillis()-portalPressedAt;
        boolean portalPulse=shown&&elapsed>=0&&elapsed<PORTAL_PULSE_MS;
        for(Control c:controls) {
            if(!shown && c.id!=TOGGLE)continue;
            boolean active=held(c.id);
            if(c.id==GUIDE&&portalPulse){
                float t=elapsed/(float)PORTAL_PULSE_MS;
                float ease=1f-(1f-t)*(1f-t);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f,c.r*.08f));
                paint.setColor(Color.argb(Math.round(145*(1f-ease)),120,205,255));
                canvas.drawCircle(c.x,c.y,c.r*(1f+.20f*ease),paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(active?0x995e98e8:0x55202936);
            canvas.drawCircle(c.x,c.y,c.r,paint);
            paint.setColor(active?0xDDE3F0FF:0x99FFFFFF);paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1,c.r*.035f));canvas.drawCircle(c.x,c.y,c.r,paint);
            paint.setStyle(Paint.Style.FILL);
            if(c.id==LEFT||c.id==RIGHT) {
                int x=c.id==LEFT?lx:rx,y=c.id==LEFT?ly:ry;
                paint.setColor(0xAAB0C7E2);
                canvas.drawCircle(c.x+x/32767f*c.r*.62f,c.y-y/32767f*c.r*.62f,c.r*.39f,paint);
            } else {
                paint.setColor(Color.WHITE);
                paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextSize(c.r*(c.label.length()>2?.53f:.94f));
                canvas.drawText(c.label,c.x,c.y-(paint.ascent()+paint.descent())/2f,paint);
            }
        }
        // Redraw only while the short feedback is visible; no perpetual animation loop.
        if(portalPulse)postInvalidateOnAnimation();
    }
    private void updateStick(int id,float x,float y) {
        Control c=control(id);if(c==null)return;
        float dx=(x-c.x)/c.r,dy=(c.y-y)/c.r;
        double len=Math.hypot(dx,dy);
        if(len<.10) {dx=0;dy=0;}
        else if(len>1) {dx/=len;dy/=len;}
        int sx=Math.round(dx*32767),sy=Math.round(dy*32767);
        if(id==LEFT){lx=sx;ly=sy;}else{rx=sx;ry=sy;}
    }
    void clear() {owners.clear();lx=ly=rx=ry=0;publish();}
    private void publish() {
        int buttons=0;
        for(int i=0;i<owners.size();i++) if(owners.valueAt(i)>0)buttons|=owners.valueAt(i);
        int lt=held(LT)?255:0,rt=held(RT)?255:0;
        // Avoid JNI traffic for identical states, but never permanently disable
        // the bridge after a transient startup/link error.
        if(!lastValid||shown!=lastShown||buttons!=lastButtons||lt!=lastLt||rt!=lastRt||
                lx!=lastLx||ly!=lastLy||rx!=lastRx||ry!=lastRy)try {
            SkylandsActivity.nativeTouchState(shown,buttons,lt,rt,lx,ly,rx,ry);
            lastValid=true;lastShown=shown;lastButtons=buttons;lastLt=lt;lastRt=rt;
            lastLx=lx;lastLy=ly;lastRx=rx;lastRy=ry;
        } catch(UnsatisfiedLinkError e) {
            lastValid=false;
            if(!bridgeErrorLogged){bridgeErrorLogged=true;android.util.Log.e("Skylands","Touch bridge unavailable",e);}
        }
        invalidate();
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        int action=event.getActionMasked(),idx=event.getActionIndex();
        if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN) {
            int hit=hit(event.getX(idx),event.getY(idx));
            if(hit==0 && action==MotionEvent.ACTION_DOWN)return false;
            if(hit==TOGGLE) {
                shown=!shown;clear();
                getContext().getSharedPreferences("skylands_touch",Context.MODE_PRIVATE).edit().putBoolean("visible",shown).apply();
                publish();return true;
            }
            if(hit!=0&&!held(hit)) {
                owners.put(event.getPointerId(idx),hit);
                if(hit==GUIDE)portalPressedAt=SystemClock.uptimeMillis();
                if(hit==LEFT||hit==RIGHT)updateStick(hit,event.getX(idx),event.getY(idx));
            }
        } else if(action==MotionEvent.ACTION_MOVE) {
            for(int i=0;i<event.getPointerCount();i++) {
                int id=owners.get(event.getPointerId(i),0);
                if(id==LEFT||id==RIGHT)updateStick(id,event.getX(i),event.getY(i));
            }
        } else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP) {
            int pointer=event.getPointerId(idx),id=owners.get(pointer,0);
            owners.delete(pointer);
            if(id==LEFT)lx=ly=0;if(id==RIGHT)rx=ry=0;
            if(action==MotionEvent.ACTION_UP)clear();
        } else if(action==MotionEvent.ACTION_CANCEL)clear();
        publish();
        return true;
    }
}
