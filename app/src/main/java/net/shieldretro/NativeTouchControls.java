package net.shieldretro;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.FrameLayout;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Native input on phones; is deliberately independent of the web manager. */
final class NativeTouchControls extends LinearLayout {
    private static final int GREEN=0xffa7e66c, FG=0xffeef6f1;
    private final Map<View,Integer> heldPad=new HashMap<>(),heldKeys=new HashMap<>();
    private final Map<View,Integer> modifierViews=new HashMap<>(),padViews=new HashMap<>();
    private final Map<View,String> padLabels=new HashMap<>();
    private java.util.function.IntConsumer mappingListener;
    private boolean previousGamepad,previousKeyboard;
    private final Set<Integer> lockedKeys=new HashSet<>();
    final LinearLayout gamepad,keyboard;
    private final boolean landscape;
    private DirectionalWheel wheel;
    private LinearLayout directionButtons;
    private int wheelMask;
    private boolean wheelStyle,gamepadShown=true;
    private LinearLayout leftPanel,rightPanel;
    private FrameLayout landscapeScreen;
    NativeTouchControls(Context context,String core,boolean landscape,boolean wheelStyle) {
        super(context);
        this.landscape=landscape;this.wheelStyle=wheelStyle;
        setOrientation(VERTICAL);
        setMotionEventSplittingEnabled(true);
        setPadding(dp(6),dp(3),dp(6),dp(3));
        setBackgroundColor(landscape?0xff080c0e:0xff152327);
        gamepad=buildGamepad(core);
        keyboard=buildKeyboard();
        addView(gamepad,landscape?new LayoutParams(-1,0,1):new LayoutParams(-1,-2));
        addView(keyboard,new LayoutParams(-1,-2));
        keyboard.setVisibility(GONE);
    }
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private LinearLayout row(){LinearLayout r=new LinearLayout(getContext());r.setOrientation(HORIZONTAL);r.setGravity(Gravity.CENTER);r.setMotionEventSplittingEnabled(true);return r;}
    private LinearLayout column(){LinearLayout r=new LinearLayout(getContext());r.setOrientation(VERTICAL);r.setMotionEventSplittingEnabled(true);return r;}
    private GradientDrawable background(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setStroke(dp(1),stroke);d.setCornerRadius(dp(10));return d;}
    private Button key(String label,int code,boolean pad,boolean modifier,int size){
        Button b=new Button(getContext());b.setText(label);b.setAllCaps(false);b.setTextColor(FG);b.setTextSize(size);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setPadding(0,0,0,0);b.setMinWidth(0);b.setMinimumWidth(0);b.setMinimumHeight(0);b.setMinHeight(0);b.setFocusable(false);
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},background(GREEN,GREEN));
        states.addState(new int[]{android.R.attr.state_selected},background(0xff557b42,GREEN));
        states.addState(new int[]{},background(0xff30464b,0xff78918f));
        b.setBackground(states);
        if(modifier)modifierViews.put(b,code);if(pad){padViews.put(b,code);padLabels.put(b,label);}
        boolean[] touchClick={false};
        b.setOnTouchListener((v,e)->{
            int action=e.getActionMasked();
            if(pad&&mappingListener!=null){
                if(action==MotionEvent.ACTION_DOWN)b.setPressed(true);
                if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){b.setPressed(false);if(action==MotionEvent.ACTION_UP&&e.getX()>=0&&e.getX()<b.getWidth()&&e.getY()>=0&&e.getY()<b.getHeight())b.performClick();}
                return true;
            }
            if(action==MotionEvent.ACTION_DOWN){
                if(modifier){if(!lockedKeys.add(code))lockedKeys.remove(code);b.setSelected(lockedKeys.contains(code));}
                else (pad?heldPad:heldKeys).put(v,code);
                b.setPressed(true);send();return true;
            }
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                (pad?heldPad:heldKeys).remove(v);b.setPressed(false);if(action==MotionEvent.ACTION_CANCEL){if(modifier){lockedKeys.remove(code);b.setSelected(false);}}else {touchClick[0]=true;b.performClick();touchClick[0]=false;}send();return true;
            }
            return true;
        });
        // Accessibility click: issue an input even without a pointer event.
        b.setOnClickListener(v->{if(touchClick[0])return;if(pad&&mappingListener!=null){mappingListener.accept(code);return;}if(modifier){if(!lockedKeys.add(code))lockedKeys.remove(code);b.setSelected(lockedKeys.contains(code));send();}else{Map<View,Integer> held=pad?heldPad:heldKeys;held.put(v,code);send();held.remove(v);send();}});
        return b;
    }
    private void cell(LinearLayout row,View v,int height,float weight){LayoutParams lp=new LayoutParams(0,dp(height),weight);lp.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(v,lp);}
    private View gap(){return new View(getContext());}
    private void padCell(LinearLayout row,String label,int bit,int height){cell(row,label==null?gap():key(label,bit,true,false,14),height,1);}
    private LinearLayout buildGamepad(String core){
        boolean simple=core.contains("fuse")||core.contains("puae"),nes=core.contains("nestopia"),gba=core.contains("mgba"),ps=core.contains("pcsx")||core.contains("swanstation"),md=core.contains("genesis");
        int height=landscape?Math.max(28,Math.min(44,(getResources().getConfiguration().screenHeightDp-110)/4)):43;
        LinearLayout outer=column(),shoulders=row();
        if(ps){padCell(shoulders,"L2",12,29);padCell(shoulders,"L1",10,29);padCell(shoulders,"R1",11,29);padCell(shoulders,"R2",13,29);}
        else if(!simple&&!nes){padCell(shoulders,md?"X":"L",10,29);padCell(shoulders,md?"Z":"R",11,29);}
        if(!landscape&&shoulders.getChildCount()>0)outer.addView(shoulders,new LayoutParams(-1,-2));
        LinearLayout groups=row(),directions=column(),middle=column(),face=column();
        LinearLayout a=row();padCell(a,null,0,height);padCell(a,"▲",4,height);padCell(a,null,0,height);directions.addView(a);
        a=row();padCell(a,"◀",6,height);padCell(a,null,0,height);padCell(a,"▶",7,height);directions.addView(a);
        a=row();padCell(a,null,0,height);padCell(a,"▼",5,height);padCell(a,null,0,height);directions.addView(a);
        for(int bit:new int[]{2,3}){Button b=key(bit==2?(md?"Mode":"Select"):"Start",bit,true,false,10);LayoutParams lp=new LayoutParams(-1,dp(33));lp.setMargins(dp(2),dp(3),dp(2),dp(3));middle.addView(b,lp);}
        boolean four=!simple&&!nes&&!gba;
        a=row();padCell(a,null,0,height);padCell(a,four?(ps?"△":md?"Y":"X"):null,9,height);padCell(a,null,0,height);face.addView(a);
        a=row();padCell(a,four?(ps?"□":md?"A":"Y"):null,1,height);padCell(a,null,0,height);padCell(a,simple?"Fire 2":ps?"○":md?"C":"A",8,height);face.addView(a);
        a=row();padCell(a,null,0,height);padCell(a,simple?"Fire":ps?"×":"B",0,height);padCell(a,null,0,height);face.addView(a);
        directionButtons=directions;
        FrameLayout directionArea=new FrameLayout(getContext());directionArea.setMotionEventSplittingEnabled(true);
        directionArea.addView(directions,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        wheel=new DirectionalWheel(getContext(),mask->{wheelMask=mask;send();});
        directionArea.addView(wheel,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        directions.setVisibility(wheelStyle?GONE:VISIBLE);wheel.setVisibility(wheelStyle?VISIBLE:GONE);
        if(landscape){
            LinearLayout body=row();body.setGravity(Gravity.CENTER_VERTICAL);
            leftPanel=column();rightPanel=column();
            leftPanel.setGravity(Gravity.CENTER_VERTICAL);rightPanel.setGravity(Gravity.CENTER_VERTICAL);
            leftPanel.setPadding(dp(3),0,dp(3),0);rightPanel.setPadding(dp(3),0,dp(3),0);
            if(!simple&&!nes){
                LinearLayout l=row(),r=row();
                if(ps){padCell(l,"L2",12,29);padCell(l,"L1",10,29);padCell(r,"R1",11,29);padCell(r,"R2",13,29);}
                else{padCell(l,md?"X":"L",10,29);padCell(r,md?"Z":"R",11,29);}
                leftPanel.addView(l,new LayoutParams(-1,-2));rightPanel.addView(r,new LayoutParams(-1,-2));
            }
            leftPanel.addView(directionArea,new LayoutParams(-1,dp(3*(height+4))));
            rightPanel.addView(face,new LayoutParams(-1,-2));
            Button select=key(md?"Mode":"Select",2,true,false,12),start=key("Start",3,true,false,12);
            leftPanel.addView(select,new LayoutParams(-1,dp(30)));rightPanel.addView(start,new LayoutParams(-1,dp(30)));
            landscapeScreen=new FrameLayout(getContext());landscapeScreen.setBackgroundColor(Color.BLACK);
            body.addView(leftPanel,new LayoutParams(0,-1,1));body.addView(landscapeScreen,new LayoutParams(0,-1,2.7f));body.addView(rightPanel,new LayoutParams(0,-1,1));
            return body;
        }
        groups.addView(directionArea,new LayoutParams(0,dp(3*(height+4)),3));groups.addView(middle,new LayoutParams(0,-2,1.3f));groups.addView(face,new LayoutParams(0,-2,3));
        outer.addView(groups,new LayoutParams(-1,-2));return outer;
    }
    private LinearLayout buildKeyboard(){
        LinearLayout out=column();out.setBackgroundColor(0xe6152327);
        String[][] labels={{"Esc","F1","F2","F3","F4","F5","F6","F7","F8","F9","F10","F11","F12"},{"1","2","3","4","5","6","7","8","9","0","Del"},{"Q","W","E","R","T","Y","U","I","O","P"},{"A","S","D","F","G","H","J","K","L","Enter"},{"Shift","Z","X","C","V","B","N","M",",",".","/"},{"Ctrl","Alt","Space","←","↑","↓","→"}};
        for(String[] line:labels){LinearLayout r=row();for(String label:line){int code=keyboardCode(label);boolean mod=code==304||code==306||code==308;cell(r,key(label,code,false,mod,landscape?11:12),landscape?28:34,label.equals("Space")?3:label.length()>1?1.3f:1);}out.addView(r,new LayoutParams(-1,-2));}
        return out;
    }
    private int keyboardCode(String label){
        if(label.matches("F([1-9]|1[0-2])"))return 281+Integer.parseInt(label.substring(1));
        switch(label){case "Esc":return 27;case "Del":return 8;case "Enter":return 13;case "Shift":return 304;case "Ctrl":return 306;case "Alt":return 308;case "Space":return 32;case "←":return 276;case "↑":return 273;case "↓":return 274;case "→":return 275;default:return Character.toLowerCase(label.charAt(0));}
    }
    void send(){if(isMappingMode())return;int mask=wheelMask;for(int b:heldPad.values())mask|=1<<b;boolean[] keys=new boolean[512];for(int c:heldKeys.values())keys[c]=true;for(int c:lockedKeys)keys[c]=true;RetroService s=RetroService.instance;if(s!=null)s.nativeTouch(mask,keys);}
    void clear(){wheelMask=0;if(wheel!=null)wheel.reset(false);for(View v:heldPad.keySet())v.setPressed(false);for(View v:heldKeys.keySet())v.setPressed(false);heldPad.clear();heldKeys.clear();lockedKeys.clear();for(View v:modifierViews.keySet()){v.setSelected(false);v.setPressed(false);}RetroService s=RetroService.instance;if(s!=null)s.clearNativeTouch();}
    boolean isMappingMode(){return mappingListener!=null;}
    void beginMapping(java.util.function.IntConsumer listener,int[] map){
        if(isMappingMode())return;clear();previousGamepad=gamepadShown;previousKeyboard=isKeyboardShown();mappingListener=listener;
        showGamepad(true);keyboard.setVisibility(GONE);directionButtons.setVisibility(VISIBLE);wheel.setVisibility(GONE);updateMappingLabels(map);
    }
    void endMapping(){
        if(!isMappingMode())return;clear();mappingListener=null;
        directionButtons.setVisibility(wheelStyle?GONE:VISIBLE);wheel.setVisibility(wheelStyle?VISIBLE:GONE);showGamepad(previousGamepad);keyboard.setVisibility(previousKeyboard?VISIBLE:GONE);
        for(Map.Entry<View,String> entry:padLabels.entrySet()){Button b=(Button)entry.getKey();b.setText(entry.getValue());b.setContentDescription(entry.getValue());}
    }
    void requestMapping(int bit){if(mappingListener!=null&&bit>=0&&bit<16)mappingListener.accept(bit);}
    void updateMappingLabels(int[] map){
        if(!isMappingMode())return;
        for(Map.Entry<View,Integer> entry:padViews.entrySet()){
            Button b=(Button)entry.getKey();int bit=entry.getValue();String label=padLabels.get(b);String mapped=map[16+bit]==0?"":NativeControlMapping.keyLabel(map[16+bit]);
            b.setText(mapped.isEmpty()?label:label+"\n"+mapped);b.setContentDescription(label+(mapped.isEmpty()?", no keyboard key":", mapped to "+mapped));
        }
    }
    void setWheelStyle(boolean useWheel){clear();wheelStyle=useWheel;directionButtons.setVisibility(useWheel?GONE:VISIBLE);wheel.setVisibility(useWheel?VISIBLE:GONE);}
    void attachLandscapeScreen(View screen){if(landscapeScreen==null)throw new IllegalStateException("Portrait controls");landscapeScreen.addView(screen,new FrameLayout.LayoutParams(-1,-1));}
    boolean isGamepadShown(){return gamepadShown;}
    boolean isKeyboardShown(){return keyboard.getVisibility()==VISIBLE;}
    private void showGamepad(boolean show){gamepadShown=show;if(landscape){leftPanel.setVisibility(show?VISIBLE:GONE);rightPanel.setVisibility(show?VISIBLE:GONE);}else gamepad.setVisibility(show?VISIBLE:GONE);}
    void toggleGamepad(){clear();showGamepad(!gamepadShown);if(landscape&&gamepadShown)keyboard.setVisibility(GONE);}
    void toggleKeyboard(){clear();keyboard.setVisibility(isKeyboardShown()?GONE:VISIBLE);if(landscape&&isKeyboardShown())showGamepad(false);}
    @Override protected void onDetachedFromWindow(){clear();super.onDetachedFromWindow();}
}
