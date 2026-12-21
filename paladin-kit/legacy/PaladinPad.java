package com.limelight;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.HapticFeedbackConstants;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;

/** Original touch overlay prototype; each touch maps only to manually held inputs. */
public final class PaladinPad extends View {
    public interface Input {
        void key(int androidKey, boolean down);
        void look(boolean down);
        void move(int dx, int dy);
    }
    private final Input input;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<Integer, Finger> fingers = new HashMap<>();
    private final Map<Integer,Integer> held = new HashMap<>();
    private final ArrayList<Tile> tiles = new ArrayList<>();
    private int page = 0;
    private int joystick = -1, camera = -1;
    private float joyX=68, joyY=143;
    private static final int GOLD=0xffe4bf75, DARK=0xff241e1b;
    private static final int[][] SKILLS = {{KeyEvent.KEYCODE_1,KeyEvent.KEYCODE_2,KeyEvent.KEYCODE_3,KeyEvent.KEYCODE_4,KeyEvent.KEYCODE_5,KeyEvent.KEYCODE_6,KeyEvent.KEYCODE_7,KeyEvent.KEYCODE_8,KeyEvent.KEYCODE_9,KeyEvent.KEYCODE_0,KeyEvent.KEYCODE_MINUS,KeyEvent.KEYCODE_EQUALS},
        {KeyEvent.KEYCODE_F1,KeyEvent.KEYCODE_F2,KeyEvent.KEYCODE_F3,KeyEvent.KEYCODE_F4,KeyEvent.KEYCODE_F5,KeyEvent.KEYCODE_F6,KeyEvent.KEYCODE_F7,KeyEvent.KEYCODE_F8,KeyEvent.KEYCODE_F9,KeyEvent.KEYCODE_F10,KeyEvent.KEYCODE_F11,KeyEvent.KEYCODE_F12},
        {KeyEvent.KEYCODE_NUMPAD_1,KeyEvent.KEYCODE_NUMPAD_2,KeyEvent.KEYCODE_NUMPAD_3,KeyEvent.KEYCODE_NUMPAD_4,KeyEvent.KEYCODE_NUMPAD_5,KeyEvent.KEYCODE_NUMPAD_6,KeyEvent.KEYCODE_NUMPAD_7,KeyEvent.KEYCODE_NUMPAD_8,KeyEvent.KEYCODE_NUMPAD_9,KeyEvent.KEYCODE_NUMPAD_0,KeyEvent.KEYCODE_NUMPAD_SUBTRACT,KeyEvent.KEYCODE_NUMPAD_ADD}};
    private static final String[][] LABELS = {
        {"Judge","Seal","Crusader","Exorcism","Hammer","Consecr.","Holy Light","Flash","Cleanse","Bubble","Freedom","Trinket"},
        {"Judge","Seal","Shield","Consecr.","Taunt","Hammer","Holy Light","Flash","Cleanse","Bubble","Defend","Trinket"},
        {"Blessing","Aura","Heal","Cleanse","Freedom","Bubble","Mount","Food","Drink","Potion","Trinket","Utility"}
    };
    private static final String[][] SYMBOLS = {
        {"✦","☀","⚔","✧","◆","✚","✚","✦","✧","◇","✺","◆"},
        {"✦","☀","⛨","✚","!","◆","✚","✦","✧","◇","⛨","◆"},
        {"✦","☀","✚","✧","✺","◇","➤","+","~","+","◆","✦"}
    };
    private static final String[] UTILITY={"Jump","Target","Autorun","Bags","Map","Chat","Esc","Interact"};
    private static final int[] UTILITY_KEYS={KeyEvent.KEYCODE_SPACE,KeyEvent.KEYCODE_TAB,KeyEvent.KEYCODE_NUM_LOCK,KeyEvent.KEYCODE_B,KeyEvent.KEYCODE_M,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_ESCAPE,KeyEvent.KEYCODE_F};
    private static final class Tile {
        final RectF r; final String name, symbol; final int key, page; final boolean skill;
        Tile(float x,float y,float w,float h,String name,String symbol,int key,int page,boolean skill){r=new RectF(x,y,x+w,y+h);this.name=name;this.symbol=symbol;this.key=key;this.page=page;this.skill=skill;}
    }
    private static final class Finger {
        Tile tile; float x,y,rx,ry; final Set<Integer> directions=new HashSet<>();
        Finger(float x,float y){this.x=x;this.y=y;}
    }
    public PaladinPad(Context context,Input input){super(context);this.input=input;setFocusable(false);setClickable(true);setContentDescription("Paladin touch controller prototype");layoutTiles();}
    private void layoutTiles(){
        tiles.clear();
        for(int i=0;i<3;i++)tiles.add(new Tile(5,4+i*24,29,21,new String[]{"I","II","III"}[i],"",0,i,false));
        for(int i=0;i<12;i++)tiles.add(new Tile(39+(i%6)*49,4+(i/6)*38,45,35,LABELS[page][i],SYMBOLS[page][i],SKILLS[page][i],-1,true));
        for(int i=0;i<8;i++)tiles.add(new Tile(124+(i%2)*53,87+(i/2)*26,50,23,UTILITY[i],"",UTILITY_KEYS[i],-1,false));
    }
    private void color(int c){p.setColor(c);p.setStyle(Paint.Style.FILL);}
    private void rect(Canvas c,RectF r,int fill){color(fill);c.drawRoundRect(r,4,4,p);p.setColor(GOLD);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.2f);c.drawRoundRect(r,4,4,p);p.setStyle(Paint.Style.FILL);}
    private void text(Canvas c,String s,float x,float y,float size,int col){color(col);p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);c.drawText(s,x,y,p);}
    @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();c.scale(getWidth()/340f,getHeight()/214f);c.drawColor(DARK);
        for(Tile t:tiles){boolean active=held.containsKey(t.key)||t.page==page;rect(c,t.r,active?0xffb17828:t.skill?0xff453b56:0xff74281f);if(t.skill){text(c,t.symbol,t.r.centerX(),t.r.top+19,17,GOLD);text(c,t.name,t.r.centerX(),t.r.bottom-5,7.3f,0xfff4e6bc);}else text(c,t.name,t.r.centerX(),t.r.centerY()+3,9.5f,GOLD);}
        color(0xff3c332b);c.drawCircle(68,143,51,p);p.setColor(GOLD);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);c.drawCircle(68,143,51,p);p.setStyle(Paint.Style.FILL);text(c,"▲",68,105,11,GOLD);text(c,"▼",68,185,11,GOLD);text(c,"◀",27,147,11,GOLD);text(c,"▶",109,147,11,GOLD);color(0xff3986c4);c.drawCircle(joyX,joyY,18,p);
        rect(c,new RectF(234,87,333,188),camera>=0?0xff574329:0xff3c332b);text(c,"◉",283,134,29,GOLD);text(c,"LOOK",283,159,12,GOLD);text(c,"Drag to turn",283,173,8,GOLD);
        text(c,new String[]{"RETRIBUTION","PROTECTION","UTILITY"}[page]+"   •   Paladin Fold",170,205,9,GOLD);c.restore();}
    private void press(int key){int n=held.containsKey(key)?held.get(key):0;if(n==0)input.key(key,true);held.put(key,n+1);}
    private void release(int key){Integer n=held.get(key);if(n==null)return;if(n<=1){held.remove(key);input.key(key,false);}else held.put(key,n-1);}
    private void directions(Finger f,float x,float y){float dx=x-68,dy=y-143;float len=(float)Math.hypot(dx,dy),scale=len>33?33/len:1;joyX=68+dx*scale;joyY=143+dy*scale;Set<Integer> next=new HashSet<>();if(dx>12)next.add(KeyEvent.KEYCODE_D);if(dx< -12)next.add(KeyEvent.KEYCODE_A);if(dy>12)next.add(KeyEvent.KEYCODE_S);if(dy< -12)next.add(KeyEvent.KEYCODE_W);for(int k:new HashSet<>(f.directions))if(!next.contains(k))release(k);for(int k:next)if(!f.directions.contains(k))press(k);f.directions.clear();f.directions.addAll(next);}
    private void down(int id,float x,float y){Finger f=new Finger(x,y);fingers.put(id,f);
        for(Tile t:tiles)if(t.r.contains(x,y)){if(t.page>=0){page=t.page;layoutTiles();}else{f.tile=t;press(t.key);}performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);return;}
        if(joystick<0&&Math.hypot(x-68,y-143)<=54){joystick=id;directions(f,x,y);}else if(camera<0&&x>=234&&x<=333&&y>=87&&y<=188){camera=id;input.look(true);}}
    private void motion(int id,float x,float y){Finger f=fingers.get(id);if(f==null)return;if(id==joystick)directions(f,x,y);else if(id==camera){float dx=(x-f.x)*getWidth()/340f*0.65f+f.rx,dy=(y-f.y)*getHeight()/214f*0.65f+f.ry;int ix=(int)dx,iy=(int)dy;f.rx=dx-ix;f.ry=dy-iy;if(ix!=0||iy!=0)input.move(ix,iy);}f.x=x;f.y=y;}
    private void up(int id){Finger f=fingers.remove(id);if(f==null)return;if(f.tile!=null)release(f.tile.key);if(id==joystick){for(int k:f.directions)release(k);joystick=-1;joyX=68;joyY=143;}if(id==camera){camera=-1;input.look(false);}}
    public void releaseAll(){for(int id:new HashSet<>(fingers.keySet()))up(id);for(int k:new HashSet<>(held.keySet())){held.remove(k);input.key(k,false);}invalidate();}
    @Override public boolean onTouchEvent(MotionEvent e){if(getWidth()==0||getHeight()==0)return false;int a=e.getActionMasked(),i=e.getActionIndex();float sx=340f/getWidth(),sy=214f/getHeight();switch(a){case MotionEvent.ACTION_DOWN:case MotionEvent.ACTION_POINTER_DOWN:down(e.getPointerId(i),e.getX(i)*sx,e.getY(i)*sy);break;case MotionEvent.ACTION_MOVE:for(int j=0;j<e.getPointerCount();j++)motion(e.getPointerId(j),e.getX(j)*sx,e.getY(j)*sy);break;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_POINTER_UP:up(e.getPointerId(i));if(a==MotionEvent.ACTION_UP)performClick();break;case MotionEvent.ACTION_CANCEL:releaseAll();break;default:return true;}invalidate();return true;}
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(!focus)releaseAll();}
    @Override protected void onDetachedFromWindow(){releaseAll();super.onDetachedFromWindow();}
}
