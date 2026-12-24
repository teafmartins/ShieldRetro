package net.shieldretro;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.List;

/** Edits the same per-game Player 1 mapping used by the TV and web manager. */
final class NativeControlMapping {
    private static final String[] JOY={"None","B / Fire","Y","Select","Start","Up","Down","Left","Right","A","X","L1","R1","L2","R2","L3","R3"};
    private static final String[] INPUT={"B / Fire","Y","Select","Start","Up","Down","Left","Right","A / Fire 2","X","L1","R1","L2","R2","L3","R3"};
    static SharedPreferences prefs(Context context){return context.getSharedPreferences("touch_ui",0);}
    static String wheelKey(RetroService s,String game){return "wheel_"+s.profileKey(game);}
    static boolean wheelEnabled(Context context,RetroService s,String game){return prefs(context).getBoolean(wheelKey(s,game),true);}
    private static final class Choice{
        final String label;final int code;
        Choice(String label,int code){this.label=label;this.code=code;}
        @Override public String toString(){return label;}
    }
    private static List<Choice> keys(){
        ArrayList<Choice> out=new ArrayList<>();
        out.add(new Choice("None",0));
        for(char c='a';c<='z';c++)out.add(new Choice(String.valueOf(Character.toUpperCase(c)),c));
        for(char c='0';c<='9';c++)out.add(new Choice(String.valueOf(c),c));
        out.add(new Choice("Space",32));out.add(new Choice("Enter",13));out.add(new Choice("Escape",27));out.add(new Choice("Tab",9));out.add(new Choice("Backspace",8));
        String[] names={"Up","Down","Right","Left","Insert","Home","End","Page Up","Page Down"};for(int i=0;i<names.length;i++)out.add(new Choice(names[i],273+i));
        out.add(new Choice("Delete",127));out.add(new Choice("Caps Lock",301));out.add(new Choice("Right Shift",303));out.add(new Choice("Left Shift",304));out.add(new Choice("Right Ctrl",305));out.add(new Choice("Left Ctrl",306));out.add(new Choice("Right Alt",307));out.add(new Choice("Left Alt",308));
        for(int i=1;i<=12;i++)out.add(new Choice("F"+i,281+i));
        for(char c:"-=[]\\;'`,./".toCharArray())out.add(new Choice(String.valueOf(c),c));
        return out;
    }
    static int[] preset(int which){
        int[] map=new int[32];
        if(which==0){for(int i=0;i<16;i++)map[i]=i+1;return map;}
        int[] directions=which==1?new int[]{'q','a','o','p'}:which==2?new int[]{273,274,276,275}:new int[]{'9','8','6','7'};
        for(int i=0;i<4;i++)map[16+4+i]=directions[i];
        map[16]=which==3?'0':32;map[16+8]=which==3?'0':32;map[16+3]=13;map[16+2]=27;return map;
    }
    private static int selectedIndex(List<Choice> keys,int code){
        for(int i=0;i<keys.size();i++)if(keys.get(i).code==code)return i;
        keys.add(new Choice("Key code "+code,code));return keys.size()-1;
    }
    static String labelFor(String core,int input){
        if(core.contains("fuse")||core.contains("puae")){
            if(input==0)return "Fire";if(input==8)return "Fire 2";
        }else if(core.contains("pcsx")||core.contains("swanstation")){
            if(input==0)return "Cross ×";if(input==1)return "Square □";if(input==8)return "Circle ○";if(input==9)return "Triangle △";
        }else if(core.contains("genesis")){
            if(input==1)return "A";if(input==0)return "B";if(input==8)return "C";if(input==10)return "X";if(input==9)return "Y";if(input==11)return "Z";if(input==2)return "Mode";
        }
        return INPUT[input];
    }
    static String keyLabel(int code){for(Choice c:keys())if(c.code==code)return c.label;return "Key "+code;}
    static int[] changeKey(int[] old,int bit,int code,boolean keepJoystick){
        int[] next=old.clone();next[16+bit]=code;
        next[bit]=keepJoystick?(old[bit]>0?old[bit]:bit+1):0;return next;
    }
    private static void quickRow(MainActivity activity,LinearLayout content,String[] labels,int[] codes,java.util.function.IntConsumer select){
        LinearLayout row=activity.row();for(int i=0;i<codes.length;i++){final int code=codes[i];Button b=activity.button(labels[i]);b.setTextSize(12);b.setPadding(0,0,0,0);b.setOnClickListener(v->select.accept(code));activity.margin(row,b,0,activity.dp(38),1,1,1,1,1);}content.addView(row);
    }
    private static void quickLetters(MainActivity activity,LinearLayout content,String letters,java.util.function.IntConsumer select){
        String[] labels=new String[letters.length()];int[] codes=new int[letters.length()];for(int i=0;i<letters.length();i++){codes[i]=letters.charAt(i);labels[i]=String.valueOf(Character.toUpperCase(letters.charAt(i)));}quickRow(activity,content,labels,codes,select);
    }
    static void quickKey(MainActivity activity,RetroService s,String game,NativeTouchControls controls,int bit){
        if(!game.equals(s.activeGame)||!controls.isMappingMode()||activity.quickMappingDialog!=null&&activity.quickMappingDialog.isShowing())return;
        try{
            int[] map=s.loadController(game,0);String label=labelFor(s.activeCore,bit);
            LinearLayout content=new LinearLayout(activity);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(activity.dp(8),activity.dp(5),activity.dp(8),activity.dp(5));
            TextView desc=activity.text("Current key: "+keyLabel(map[16+bit])+". Tap the new key to save.",14,activity.FG);content.addView(desc);
            CheckBox both=new CheckBox(activity);both.setText("Also send joystick action");both.setChecked(map[16+bit]>0&&map[bit]>0);content.addView(both);
            ScrollView scroll=new ScrollView(activity);scroll.addView(content);
            AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Map "+label).setView(scroll).setNegativeButton("Cancel",null).setNeutralButton("Joystick only",null).create();
            java.util.function.IntConsumer save=code->{
                try{
                    if(!game.equals(s.activeGame)||activity.nativeControls!=controls||!controls.isMappingMode()){dialog.dismiss();return;}
                    int[] next; synchronized(s){next=changeKey(s.loadController(game,0),bit,code,code==0||both.isChecked());JSONArray values=new JSONArray();for(int v:next)values.put(v);s.saveController(game,0,values);}
                    controls.updateMappingLabels(next);Toast.makeText(activity,label+" → "+(code==0?"Joystick":keyLabel(code)),Toast.LENGTH_SHORT).show();dialog.dismiss();
                }catch(Exception e){Toast.makeText(activity,e.toString(),Toast.LENGTH_LONG).show();}
            };
            quickLetters(activity,content,"1234567890",save);
            quickLetters(activity,content,"qwertyuiop",save);
            quickLetters(activity,content,"asdfghjkl",save);
            quickLetters(activity,content,"zxcvbnm",save);
            quickRow(activity,content,new String[]{"Space","Enter","Esc","Tab"},new int[]{32,13,27,9},save);
            quickRow(activity,content,new String[]{"↑","↓","←","→","Backspace"},new int[]{273,274,276,275,8},save);
            quickRow(activity,content,new String[]{"Shift","Ctrl","Alt","Caps","Delete"},new int[]{304,306,308,301,127},save);
            quickRow(activity,content,new String[]{"F1","F2","F3","F4","F5","F6"},new int[]{282,283,284,285,286,287},save);
            quickRow(activity,content,new String[]{"F7","F8","F9","F10","F11","F12"},new int[]{288,289,290,291,292,293},save);
            quickRow(activity,content,new String[]{",",".","/","-","=",";"},new int[]{44,46,47,45,61,59},save);
            activity.quickMappingDialog=dialog;dialog.setOnDismissListener(d->{if(activity.quickMappingDialog==dialog)activity.quickMappingDialog=null;});
            dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(b->save.accept(0)));dialog.show();
        }catch(Exception e){Toast.makeText(activity,e.toString(),Toast.LENGTH_LONG).show();}
    }
    static void show(MainActivity activity,RetroService s,String game,NativeTouchControls controls){
        if(game==null||game.isEmpty()||!game.equals(s.activeGame))return;
        try{
            int[] map=s.loadController(game,0);
            controls.clear();String core=s.activeCore;
            LinearLayout content=new LinearLayout(activity);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(activity.dp(12),activity.dp(8),activity.dp(12),activity.dp(8));
            TextView desc=activity.text("Player 1 • "+activity.titleFor(game)+"\nChoose a joystick action, keyboard key, both, or neither. Also applies to physical and browser controllers for this game.",13,activity.MUTED);content.addView(desc);
            TextView direction=activity.text("Direction control",15,activity.FG);content.addView(direction);
            Spinner style=new Spinner(activity);style.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"Circular joystick","D-pad"}));style.setSelection(wheelEnabled(activity,s,game)?0:1);content.addView(style,new LinearLayout.LayoutParams(-1,activity.dp(44)));
            TextView presetLabel=activity.text("Mapping preset",15,activity.FG);content.addView(presetLabel);
            LinearLayout presets=activity.row();Spinner preset=new Spinner(activity);preset.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,new String[]{"Default joystick","QAOP + Space","Cursor keys + Space","Sinclair 67890"}));presets.addView(preset,new LinearLayout.LayoutParams(0,activity.dp(44),1));
            Button apply=activity.button("Apply");presets.addView(apply,new LinearLayout.LayoutParams(-2,activity.dp(42)));content.addView(presets);
            List<Choice> keyOptions=keys();for(int i=16;i<32;i++)selectedIndex(keyOptions,map[i]);
            Spinner[] joy=new Spinner[16],key=new Spinner[16];
            LinearLayout heading=activity.row();TextView inputHead=activity.text("Input",12,activity.GREEN),joyHead=activity.text("Joystick",12,activity.GREEN),keyHead=activity.text("Key",12,activity.GREEN);
            heading.addView(inputHead,new LinearLayout.LayoutParams(0,-2,1));heading.addView(joyHead,new LinearLayout.LayoutParams(0,-2,1.3f));heading.addView(keyHead,new LinearLayout.LayoutParams(0,-2,1.3f));content.addView(heading);
            // Put directions first so computer game mappings are easy to reach.
            for(int bit:new int[]{4,5,6,7,0,8,2,3,1,9,10,11,12,13,14,15}){
                LinearLayout row=activity.row();TextView label=activity.text(labelFor(core,bit),13,activity.FG);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                joy[bit]=new Spinner(activity);joy[bit].setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,JOY));joy[bit].setSelection(map[bit]);row.addView(joy[bit],new LinearLayout.LayoutParams(0,activity.dp(47),1.3f));
                key[bit]=new Spinner(activity);key[bit].setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,keyOptions));key[bit].setSelection(selectedIndex(keyOptions,map[16+bit]));row.addView(key[bit],new LinearLayout.LayoutParams(0,activity.dp(47),1.3f));content.addView(row);
            }
            apply.setOnClickListener(v->{int[] selected=preset(preset.getSelectedItemPosition());for(int i=0;i<16;i++){joy[i].setSelection(selected[i]);key[i].setSelection(selectedIndex(keyOptions,selected[16+i]));}});
            ScrollView scroll=new ScrollView(activity);scroll.addView(content);
            AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Touch controls • Mapping").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
            dialog.setOnShowListener(v->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(b->{
                try{
                    int[] next=new int[32];for(int i=0;i<16;i++){next[i]=joy[i].getSelectedItemPosition();next[16+i]=((Choice)key[i].getSelectedItem()).code;}
                    JSONArray values=new JSONArray();for(int v2:next)values.put(v2);
                    s.saveController(game,0,values);
                    boolean wheel=style.getSelectedItemPosition()==0;prefs(activity).edit().putBoolean(wheelKey(s,game),wheel).apply();
                    if(game.equals(s.activeGame)&&activity.nativeControls==controls)controls.setWheelStyle(wheel);
                    Toast.makeText(activity,"Mapping saved for "+activity.titleFor(game),Toast.LENGTH_SHORT).show();dialog.dismiss();
                }catch(Exception e){Toast.makeText(activity,e.toString(),Toast.LENGTH_LONG).show();}
            }));
            dialog.show();
        }catch(Exception e){Toast.makeText(activity,e.toString(),Toast.LENGTH_LONG).show();}
    }
}
