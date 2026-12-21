package net.shieldretro;
import android.app.*;import android.os.*;import android.content.*;import android.view.*;import android.widget.*;import android.graphics.Color;import android.widget.FrameLayout;import java.net.*;import java.util.*;
public class MainActivity extends Activity {
 final Handler h=new Handler();
 final NativeGameImport nativeImport=new NativeGameImport(this);
 final int BG=0xff10181d,PANEL=0xff1a292f,GREEN=0xffa7e66c,FG=0xffe7eee9,MUTED=0xffa6b9b5;
 LinearLayout menu,pairBar; ImageView screen; NativeTouchControls nativeControls; boolean phoneTouch; TextView nativeGameTitle; Button nativePadButton,nativeKeyboardButton; String nativeGame=""; TextView status,managerInfo,pairInfo,libraryCount,selectionInfo,emptyLibrary; Button pairApprove,pairReject,settingsButton; ImageButton deleteButton;
 GridView grid; GameAdapter adapter; TextView[] filterTabs; String lastInfoSystem=null; long lastInfoTap=0; AlertDialog systemInfoDialog;
 String displayedPairId="",selectedGame="",selectedFilter="",selectedCore="";
 String[] allGames={}; ArrayList<String> visibleGames=new ArrayList<>(); boolean playing,storageBusy; long lastScan,lastCoverStamp,lastAddress,lastMenuMove; int lastMenuDirection; String managerAddress="";
 final java.util.concurrent.ExecutorService coverWorker=java.util.concurrent.Executors.newFixedThreadPool(2);
 final android.util.LruCache<String,android.graphics.Bitmap> coverCache=new android.util.LruCache<String,android.graphics.Bitmap>(8*1024*1024){
  @Override protected int sizeOf(String key,android.graphics.Bitmap image){return image.getByteCount();}
 };
 static final String[] SYSTEMS=SystemInfo.SYSTEMS;
 static final String[] TAB_LABELS={"ALL","ZX","AMIGA","NES","SNES","MEGA DRIVE","GBA","PS1","DOS","OTHER"};
 int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 android.graphics.drawable.GradientDrawable bg(int color,int stroke,int thickness,int radius){android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(thickness>0)d.setStroke(dp(thickness),stroke);return d;}
 android.graphics.drawable.StateListDrawable focusBackground(){android.graphics.drawable.StateListDrawable d=new android.graphics.drawable.StateListDrawable();d.addState(new int[]{android.R.attr.state_focused},bg(0xff304335,GREEN,2,8));d.addState(new int[]{android.R.attr.state_selected},bg(0xff283c32,0xff85b55c,1,8));d.addState(new int[]{},bg(PANEL,0xff34454c,1,8));return d;}
 ImageButton iconButton(int resource,String label){ImageButton b=new ImageButton(this);b.setImageResource(resource);b.setColorFilter(FG);b.setBackground(focusBackground());b.setContentDescription(label);b.setTooltipText(label);b.setPadding(dp(7),dp(7),dp(7),dp(7));b.setFocusable(true);return b;}
 TextView text(String value,int size,int color){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;}
 Button button(String value){Button b=new Button(this);b.setText(value);b.setTextColor(FG);b.setAllCaps(false);b.setTextSize(15);b.setBackground(focusBackground());b.setPadding(dp(13),0,dp(13),0);b.setMinHeight(0);b.setMinimumHeight(0);b.setFocusable(true);return b;}
 LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
 void margin(LinearLayout parent,View child,int width,int height,int left,int top,int right,int bottom,float weight){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width,height,weight);lp.setMargins(dp(left),dp(top),dp(right),dp(bottom));parent.addView(child,lp);}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);phoneTouch=getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)&&(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_TYPE_MASK)!=android.content.res.Configuration.UI_MODE_TYPE_TELEVISION;startForegroundService(new Intent(this,RetroService.class));
  android.content.SharedPreferences prefs=getSharedPreferences("tv_ui",0);selectedFilter=prefs.getString("filter","");selectedGame=prefs.getString("game","");selectedCore=prefs.getString("core","");
  menu=new LinearLayout(this);menu.setOrientation(LinearLayout.VERTICAL);menu.setPadding(dp(30),dp(20),dp(30),dp(14));menu.setBackgroundColor(BG);
  LinearLayout header=row();TextView title=text(phoneTouch?"SHIELD RETRO 0.2.41":"SHIELD RETRO",phoneTouch?17:27,GREEN);title.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);margin(header,title,0,-2,0,0,10,0,1);
  status=text("Ready",15,FG);status.setSingleLine(true);status.setEllipsize(android.text.TextUtils.TruncateAt.END);margin(header,status,0,-2,0,0,12,0,1);
  settingsButton=button("Settings");settingsButton.setOnClickListener(v->openSettings());margin(header,settingsButton,-2,dp(42),0,0,0,0,0);menu.addView(header);
  pairBar=row();pairBar.setBackground(bg(0xff283c32,GREEN,1,8));pairBar.setPadding(dp(10),dp(6),dp(10),dp(6));pairInfo=text("",15,GREEN);margin(pairBar,pairInfo,0,-2,0,0,8,0,1);
  pairApprove=button("Approve browser");pairApprove.setOnClickListener(v->{RetroService s=RetroService.instance;if(s!=null&&s.pairing.approve(displayedPairId))Toast.makeText(this,"Browser approved",Toast.LENGTH_SHORT).show();updatePairing(s);});margin(pairBar,pairApprove,-2,dp(36),0,0,6,0,0);
  pairReject=button("Reject");pairReject.setOnClickListener(v->{RetroService s=RetroService.instance;if(s!=null)s.pairing.reject(displayedPairId);updatePairing(s);});margin(pairBar,pairReject,-2,dp(36),0,0,0,0,0);pairBar.setVisibility(View.GONE);margin(menu,pairBar,-1,-2,0,8,0,0,0);
  LinearLayout filters=row();filterTabs=new TextView[SYSTEMS.length];for(int i=0;i<SYSTEMS.length;i++){final String system=SYSTEMS[i];TextView tab=text(TAB_LABELS[i],13,FG);tab.setGravity(Gravity.CENTER);tab.setSingleLine(true);tab.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);tab.setFocusable(true);tab.setClickable(true);tab.setBackground(focusBackground());tab.setContentDescription((system.isEmpty()?"All systems":system)+", press twice for information");tab.setTooltipText("Press twice for emulator information");tab.setOnClickListener(v->selectSystemTab(system));tab.setOnLongClickListener(v->{lastInfoSystem=null;lastInfoTap=0;showSystemInfo(system);return true;});filterTabs[i]=tab;margin(filters,tab,0,dp(38),0,0,i==SYSTEMS.length-1?0:8,0,1);}
  margin(menu,filters,-1,-2,0,12,0,10,0);
  if(phoneTouch){
   LinearLayout imports=row();
   Button local=button("Import files"),url=button("Import URL"),sources=button("Free games");
   local.setOnClickListener(v->nativeImport.chooseFiles());url.setOnClickListener(v->nativeImport.urlDialog(""));sources.setOnClickListener(v->nativeImport.sources());
   for(Button importButton:new Button[]{local,url,sources}){importButton.setTextSize(13);importButton.setPadding(dp(4),0,dp(4),0);margin(imports,importButton,0,dp(48),0,0,importButton==sources?0:6,0,1);}
   margin(menu,imports,-1,-2,0,0,0,10,0);
  }
  LinearLayout section=row();TextView libraryTitle=text("Game library",20,FG);libraryTitle.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);margin(section,libraryTitle,0,-2,0,0,0,0,1);libraryCount=text("0 games",14,MUTED);libraryCount.setFocusable(true);libraryCount.setTooltipText("Library storage and emulator information");libraryCount.setOnClickListener(v->showSystemInfo(selectedFilter));section.addView(libraryCount);deleteButton=iconButton(android.R.drawable.ic_menu_delete,"Delete a game");deleteButton.setOnClickListener(v->chooseDelete());margin(section,deleteButton,dp(38),dp(38),8,0,0,0,0);ImageButton recover=iconButton(android.R.drawable.ic_menu_revert,"Recover games from storage");recover.setOnClickListener(v->chooseRecover());margin(section,recover,dp(38),dp(38),4,0,0,0,0);margin(menu,section,-1,-2,0,0,0,8,0);
  android.widget.FrameLayout libraryArea=new android.widget.FrameLayout(this);grid=new GridView(this);grid.setId(View.generateViewId());grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(dp(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density<600?142:156));grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setHorizontalSpacing(dp(12));grid.setVerticalSpacing(dp(12));grid.setClipToPadding(false);grid.setPadding(dp(3),dp(3),dp(3),dp(6));grid.setFocusable(true);grid.setFocusableInTouchMode(true);grid.setDrawSelectorOnTop(true);grid.setSelector(bg(Color.TRANSPARENT,GREEN,3,9));grid.setVerticalScrollBarEnabled(false);
  adapter=new GameAdapter();grid.setAdapter(adapter);grid.setOnItemClickListener((parent,view,position,id)->{if(position>=0&&position<visibleGames.size())playGame(visibleGames.get(position));});
  grid.setOnItemLongClickListener((parent,view,position,id)->{if(position>=0&&position<visibleGames.size())gameOptions(visibleGames.get(position));return true;});
  grid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int position,long id){if(position>=0&&position<visibleGames.size()){selectedGame=visibleGames.get(position);updateSelection();}}public void onNothingSelected(AdapterView<?> p){updateSelection();}});
  libraryArea.addView(grid,new android.widget.FrameLayout.LayoutParams(-1,-1));
  emptyLibrary=text((phoneTouch?"No games yet. Import files or find free games.":"No games yet. Import games from the web manager."),19,MUTED);emptyLibrary.setGravity(Gravity.CENTER);libraryArea.addView(emptyLibrary,new android.widget.FrameLayout.LayoutParams(-1,-1));margin(menu,libraryArea,-1,0,0,0,0,0,1);
  LinearLayout footer=row();selectionInfo=text("",15,FG);selectionInfo.setSingleLine(true);selectionInfo.setEllipsize(android.text.TextUtils.TruncateAt.END);margin(footer,selectionInfo,0,-2,0,0,10,0,1);managerInfo=text("Web manager",13,MUTED);footer.addView(managerInfo);margin(menu,footer,-1,dp(36),0,6,0,0,0);
  screen=new ImageView(this);screen.setScaleType(ImageView.ScaleType.FIT_CENTER);screen.setBackgroundColor(Color.BLACK);setContentView(menu);applyFilter(false);
 }
 String systemFor(String name){String n=name.toLowerCase(Locale.ROOT);if(LibraryImport.dos(n))return SYSTEMS[8];if(n.matches(".*\\.(tap|tzx|sna|z80|szx)$"))return SYSTEMS[1];if(n.matches(".*\\.(adf|adz|lha|hdf|ipf|dms)$"))return SYSTEMS[2];if(n.matches(".*\\.(nes|fds|unf|unif)$"))return SYSTEMS[3];if(n.matches(".*\\.(sfc|smc|fig|swc|bs)$"))return SYSTEMS[4];if(n.matches(".*\\.(md|gen|smd|sms|gg)$"))return SYSTEMS[5];if(n.matches(".*\\.(gba|gb|gbc)$"))return SYSTEMS[6];if(n.matches(".*\\.(chd|pbp|iso|img|cue)$"))return SYSTEMS[7];if(n.endsWith(".bin")&&RetroService.instance!=null&&RetroService.instance.recommended(name).equals("genesis_plus_gx"))return SYSTEMS[5];return SYSTEMS[9];}
 String titleFor(String name){return name.replaceFirst("\\.[^.]+$","").replace('_',' ');}
 String systemMark(String system){if(system.equals(SYSTEMS[1]))return "ZX";if(system.equals(SYSTEMS[2]))return "AMIGA";if(system.equals(SYSTEMS[3]))return "NES";if(system.equals(SYSTEMS[4]))return "SNES";if(system.equals(SYSTEMS[5]))return "MEGA DRIVE";if(system.equals(SYSTEMS[6]))return "GBA";if(system.equals(SYSTEMS[7]))return "PS1";if(system.equals(SYSTEMS[8]))return "DOS";return "RETRO";}
 int systemColor(String system){if(system.equals(SYSTEMS[1]))return 0xff22516b;if(system.equals(SYSTEMS[2]))return 0xff41345f;if(system.equals(SYSTEMS[3]))return 0xff63363d;if(system.equals(SYSTEMS[4]))return 0xff354b68;if(system.equals(SYSTEMS[5]))return 0xff2b4265;if(system.equals(SYSTEMS[6]))return 0xff493d72;if(system.equals(SYSTEMS[7]))return 0xff5a555e;if(system.equals(SYSTEMS[8]))return 0xff335b51;return 0xff384b48;}
 void selectSystemTab(String system){
  long now=SystemClock.elapsedRealtime();boolean twice=system.equals(lastInfoSystem)&&now-lastInfoTap<=(phoneTouch?500:750);
  lastInfoSystem=twice?null:system;lastInfoTap=twice?0:now;
  if(!system.equals(selectedFilter)){selectedFilter=system;getSharedPreferences("tv_ui",0).edit().putString("filter",system).apply();applyFilter(false);}
  if(twice)showSystemInfo(system);
 }
 void showSystemInfo(String system){
  RetroService s=RetroService.instance;if(s==null)return;if(systemInfoDialog!=null&&systemInfoDialog.isShowing())return;
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(system.isEmpty()?"All systems":system).setMessage("Calculating library storage…").setPositiveButton("Close",null).create();systemInfoDialog=dialog;dialog.setOnDismissListener(d->{if(systemInfoDialog==dialog)systemInfoDialog=null;});dialog.show();
  try{coverWorker.execute(()->{String result;try{result=SystemInfo.get(s,system).getString("summary");}catch(Exception e){result="Information unavailable: "+S3Library.testError(e);}final String message=result;h.post(()->{if(!isDestroyed()&&dialog.isShowing())dialog.setMessage(message);});});}catch(java.util.concurrent.RejectedExecutionException e){dialog.setMessage("Information unavailable");}
 }
 void applyFilter(boolean focus){
  String previous=selectedGame;visibleGames.clear();for(String name:allGames)if(selectedFilter.isEmpty()||selectedFilter.equals(systemFor(name)))visibleGames.add(name);
  for(int i=0;i<SYSTEMS.length;i++)filterTabs[i].setSelected(SYSTEMS[i].equals(selectedFilter));
  libraryCount.setText(visibleGames.size()+" / "+allGames.length+" games");libraryCount.setContentDescription(visibleGames.size()+" of "+allGames.length+" games. Open storage and emulator information");emptyLibrary.setText(allGames.length==0?(phoneTouch?"No games yet. Import files or find free games.":"No games yet. Import games from the web manager."):"No games in this system.");emptyLibrary.setVisibility(visibleGames.isEmpty()?View.VISIBLE:View.GONE);grid.setVisibility(visibleGames.isEmpty()?View.INVISIBLE:View.VISIBLE);
  adapter.notifyDataSetChanged();int position=visibleGames.indexOf(previous);if(position<0)position=0;if(!visibleGames.isEmpty()){selectedGame=visibleGames.get(position);grid.setSelection(position);if(focus)grid.post(()->{if(!playing&&grid.getVisibility()==View.VISIBLE)grid.requestFocus();});}else selectedGame="";updateSelection();
 }
 void updateSelection(){deleteButton.setEnabled(!visibleGames.isEmpty());selectionInfo.setText(selectedGame.isEmpty()?"Choose a system or import games":"OK / A to play  ·  "+titleFor(selectedGame));}
 void gameOptions(String game){
  if(!systemFor(game).equals(SYSTEMS[1])){confirmDelete(game);return;}
  new AlertDialog.Builder(this).setTitle(titleFor(game)).setItems(new String[]{"Spectrum model","Delete game"},(d,i)->{if(i==0)showSpectrumModel(game);else confirmDelete(game);}).setNegativeButton("Cancel",null).show();
 }
 void chooseSpectrumGame(){
  RetroService s=RetroService.instance;if(s==null)return;ArrayList<String> games=new ArrayList<>();for(String game:s.library.games())if(systemFor(game).equals(SYSTEMS[1]))games.add(game);
  if(games.isEmpty()){Toast.makeText(this,"No ZX Spectrum games in the library",Toast.LENGTH_SHORT).show();return;}
  if(!phoneTouch&&games.contains(selectedGame)){showSpectrumModel(selectedGame);return;}
  String[] choices=games.toArray(new String[0]);new AlertDialog.Builder(this).setTitle("Choose a ZX Spectrum game").setItems(choices,(d,i)->showSpectrumModel(choices[i])).setNegativeButton("Cancel",null).show();
 }
 void showSpectrumModel(String game){
  RetroService s=RetroService.instance;if(s==null)return;
  try{
   String current=s.spectrumModel(game);ArrayList<String> models=new ArrayList<>();models.add("");models.addAll(Arrays.asList(RetroService.SPECTRUM_MODELS));if(!models.contains(current))models.add(current);
   String[] values=models.toArray(new String[0]),labels=values.clone();String auto=RetroService.automaticSpectrumModel(game);labels[0]=auto.isEmpty()?"Automatic (core default)":"Automatic ("+auto+")";
   int[] selected={models.indexOf(current)};new AlertDialog.Builder(this).setTitle("Spectrum model: "+titleFor(game)).setSingleChoiceItems(labels,selected[0],(d,i)->selected[0]=i).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{try{s.setSpectrumModel(game,values[selected[0]]);adapter.notifyDataSetChanged();Toast.makeText(this,"Model saved; applied on next launch",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,S3Library.testError(e),Toast.LENGTH_LONG).show();}}).show();
  }catch(Exception e){Toast.makeText(this,S3Library.testError(e),Toast.LENGTH_LONG).show();}
 }
 void chooseDelete(){if(visibleGames.isEmpty())return;if(!phoneTouch&&!selectedGame.isEmpty()){confirmDelete(selectedGame);return;}String[] choices=visibleGames.toArray(new String[0]);new AlertDialog.Builder(this).setTitle("Delete a game").setItems(choices,(d,i)->confirmDelete(choices[i])).setNegativeButton("Cancel",null).show();}
 void confirmDelete(String game){
  RetroService s=RetroService.instance;if(s==null)return;String expected=s.library.storageIdentity();boolean external=s.library.external();
  AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("Delete game?").setMessage(game+(external?"\n\nChoose whether to keep the external backup. Saved progress is retained.":"\n\nThe local game and its cover will be removed. Saved progress is retained.")).setNegativeButton("Cancel",null);
  if(external)b.setPositiveButton("Device only",(d,w)->deleteSelected(s,game,false,expected)).setNeutralButton("Device + storage",(d,w)->new AlertDialog.Builder(this).setTitle("Delete external backup?").setMessage(game+"\n\nThis removes the game and cover from the configured storage as well as this device. Other devices may still have copies.").setNegativeButton("Cancel",null).setPositiveButton("Delete both",(dialog,which)->deleteSelected(s,game,true,expected)).show());
  else b.setPositiveButton("Delete",(d,w)->deleteSelected(s,game,false,expected));
  b.show();
 }
 interface StorageTask {String run()throws Exception;}
 void gameStorageTask(RetroService s,String message,StorageTask work){
  synchronized(s){if(s.storageSyncing||s.closed){Toast.makeText(this,"Wait for storage operation to finish",Toast.LENGTH_SHORT).show();return;}s.storageSyncing=true;}
  ProgressDialog progress=new ProgressDialog(this);progress.setMessage(message);progress.setCancelable(false);progress.show();
  try{s.storageWorker.execute(()->{String result;boolean error=false;try{result=work.run();}catch(Exception e){result=S3Library.testError(e);error=true;}finally{s.storageSyncing=false;}final String outcome=result;final boolean failed=error;s.storageMessage=outcome;h.post(()->{if(isDestroyed())return;progress.dismiss();allGames=s.library.games();applyFilter(false);new AlertDialog.Builder(this).setTitle(failed?"Storage error":"Library").setMessage(outcome).setPositiveButton("OK",null).show();});});}
  catch(java.util.concurrent.RejectedExecutionException e){s.storageSyncing=false;progress.dismiss();Toast.makeText(this,"Storage unavailable",Toast.LENGTH_SHORT).show();}
 }
 void deleteSelected(RetroService s,String game,boolean both,String expected){gameStorageTask(s,"Deleting game…",()->s.library.deleteGame(game,both,expected));}
 void chooseRecover(){
  RetroService s=RetroService.instance;if(s==null)return;if(!s.library.external()){Toast.makeText(this,"Configure external storage first",Toast.LENGTH_SHORT).show();return;}
  String expected=s.library.storageIdentity();
  synchronized(s){if(s.storageSyncing||s.closed){Toast.makeText(this,"Wait for storage operation to finish",Toast.LENGTH_SHORT).show();return;}s.storageSyncing=true;}
  ProgressDialog progress=new ProgressDialog(this);progress.setMessage("Finding recoverable games…");progress.setCancelable(false);progress.show();
  try{s.storageWorker.execute(()->{String[] names;try{names=s.library.recoverableGames(expected);}catch(Exception e){String message=S3Library.testError(e);h.post(()->{if(!isDestroyed()){progress.dismiss();new AlertDialog.Builder(this).setTitle("Storage error").setMessage(message).setPositiveButton("OK",null).show();}});return;}finally{s.storageSyncing=false;}h.post(()->{if(isDestroyed())return;progress.dismiss();if(names.length==0){new AlertDialog.Builder(this).setTitle("Recover games").setMessage("No missing games found in external storage.").setPositiveButton("OK",null).show();return;}new AlertDialog.Builder(this).setTitle("Recover a game").setItems(names,(d,n)->gameStorageTask(s,"Recovering game…",()->s.library.restoreGame(names[n],expected))).setNegativeButton("Cancel",null).show();});});}
  catch(java.util.concurrent.RejectedExecutionException e){s.storageSyncing=false;progress.dismiss();Toast.makeText(this,"Storage unavailable",Toast.LENGTH_SHORT).show();}
 }
 void captureCurrentCover(RetroService s){s.captureCover(message->h.post(()->{if(!isDestroyed())Toast.makeText(this,message,Toast.LENGTH_SHORT).show();}));}
 void playGame(String game){RetroService s=RetroService.instance;if(s==null||game==null||game.isEmpty())return;selectedGame=game;getSharedPreferences("tv_ui",0).edit().putString("game",game).apply();if(phoneTouch)s.launchPhone(selectedCore,game);else s.launch(selectedCore,game);}
 class GameCard extends LinearLayout {
  final ImageView cover;final TextView fallback,name,system;String bound="";java.util.concurrent.Future<?> request;
  GameCard(){super(MainActivity.this);setOrientation(VERTICAL);setBackground(bg(PANEL,0xff34454c,1,9));setPadding(dp(5),dp(5),dp(5),dp(4));setLayoutParams(new AbsListView.LayoutParams(-1,dp(getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density<600?176:208)));setFocusable(false);setClickable(false);
   FrameLayout art=new FrameLayout(MainActivity.this);art.setBackgroundColor(0xff10181d);art.setClipToOutline(true);art.setBackground(bg(0xff10181d,0,0,6));cover=new ImageView(MainActivity.this);cover.setScaleType(ImageView.ScaleType.FIT_CENTER);art.addView(cover,new FrameLayout.LayoutParams(-1,-1));fallback=text("",26,FG);fallback.setGravity(Gravity.CENTER);fallback.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);art.addView(fallback,new FrameLayout.LayoutParams(-1,-1));addView(art,new LinearLayout.LayoutParams(-1,0,1));
   name=text("",14,FG);name.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);name.setMaxLines(2);name.setMinLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);name.setPadding(dp(5),dp(4),dp(5),0);addView(name,new LinearLayout.LayoutParams(-1,-2));system=text("",11,MUTED);system.setSingleLine(true);system.setEllipsize(android.text.TextUtils.TruncateAt.END);system.setPadding(dp(5),0,dp(5),0);addView(system,new LinearLayout.LayoutParams(-1,-2));
  }
  void setCover(android.graphics.Bitmap bitmap){cover.setImageBitmap(bitmap);fallback.setVisibility(bitmap==null?View.VISIBLE:View.GONE);}
  void bind(String game){if(request!=null)request.cancel(false);bound=game;String kind=systemFor(game);name.setText(titleFor(game));system.setText(kind);fallback.setText(systemMark(kind));fallback.setBackgroundColor(systemColor(kind));setCover(null);RetroService s=RetroService.instance;if(s==null)return;try{if(kind.equals(SYSTEMS[1])){String model=s.spectrumModel(game);if(model.isEmpty())model=RetroService.automaticSpectrumModel(game);if(!model.isEmpty())system.setText(model);}java.io.File file=s.coverFile(game);if(!file.isFile())return;String key=file.getPath()+":"+file.lastModified()+":"+file.length();android.graphics.Bitmap cached=coverCache.get(key);if(cached!=null){setCover(cached);return;}request=coverWorker.submit(()->{try{android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();options.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeFile(file.getPath(),options);if(options.outWidth<1||options.outHeight<1||options.outWidth>8192||options.outHeight>8192)return;options.inJustDecodeBounds=false;options.inSampleSize=1;while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>384)options.inSampleSize*=2;android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeFile(file.getPath(),options);if(image==null)return;coverCache.put(key,image);h.post(()->{if(!isDestroyed()&&bound.equals(game)&&file.lastModified()>0&&key.equals(file.getPath()+":"+file.lastModified()+":"+file.length()))setCover(image);});}catch(Exception ignored){}});}catch(Exception ignored){}
  }
 }
 class GameAdapter extends BaseAdapter {
  public int getCount(){return visibleGames.size();}public Object getItem(int position){return visibleGames.get(position);}public long getItemId(int position){return position;}
  public View getView(int position,View convertView,android.view.ViewGroup parent){GameCard card=convertView instanceof GameCard?(GameCard)convertView:new GameCard();card.bind(visibleGames.get(position));return card;}
 }
 void chooseFolder(){RetroService s=RetroService.instance;if(s==null||s.storageSyncing){Toast.makeText(this,"Wait for storage recovery to finish",Toast.LENGTH_SHORT).show();return;}try{Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);startActivityForResult(pick,42);}catch(ActivityNotFoundException ex){Toast.makeText(this,"No Android document provider found",Toast.LENGTH_LONG).show();}}
 void syncStorage(boolean backup){RetroService s=RetroService.instance;if(s==null)return;if(s.scheduleStorage(backup)){lastScan=0;Toast.makeText(this,backup?"Backing up library…":"Recovering library…",Toast.LENGTH_SHORT).show();}else Toast.makeText(this,"Select external storage or wait for the current operation",Toast.LENGTH_SHORT).show();}
 void openSettings(){RetroService s=RetroService.instance;if(s==null)return;LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(18),dp(12),dp(18),dp(10));TextView addr=text("Web manager: http://"+address()+":8080",16,FG);form.addView(addr);TextView tokenView=text("Access token: "+s.token,16,GREEN);tokenView.setTextIsSelectable(true);form.addView(tokenView);TextView backend=text("Storage: "+s.library.backend()+(s.storageMessage.isEmpty()?"":"\n"+s.storageMessage),14,MUTED);margin(form,backend,-1,-2,0,12,0,8,0);
  TextView coreLabel=text("Emulator override",15,FG);form.addView(coreLabel);Spinner corePicker=new Spinner(this);String[] cores=s.availableCores(),opts=new String[cores.length+1];opts[0]="Automatic";System.arraycopy(cores,0,opts,1,cores.length);corePicker.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,opts));int index=Arrays.asList(opts).indexOf(selectedCore);corePicker.setSelection(Math.max(0,index));margin(form,corePicker,-1,dp(44),0,4,0,8,0);corePicker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int position,long id){selectedCore=position==0?"":opts[position];getSharedPreferences("tv_ui",0).edit().putString("core",selectedCore).apply();}public void onNothingSelected(AdapterView<?> p){}});
  ScrollView scroll=new ScrollView(this);scroll.addView(form);AlertDialog dialog=new AlertDialog.Builder(this).setTitle("ShieldRetro settings").setView(scroll).setPositiveButton("Close",null).create();
  Button spectrum=button("ZX Spectrum model per game");spectrum.setOnClickListener(v->{dialog.dismiss();chooseSpectrumGame();});margin(form,spectrum,-1,dp(42),0,4,0,4,0);
  Button folder=button("Choose library storage folder");folder.setOnClickListener(v->{dialog.dismiss();chooseFolder();});margin(form,folder,-1,dp(42),0,4,0,4,0);
  Button cloud=button("Configure S3 library");cloud.setOnClickListener(v->{dialog.dismiss();configureCloud();});margin(form,cloud,-1,dp(42),0,4,0,4,0);
  Button sync=button("Refresh external storage");sync.setOnClickListener(v->{dialog.dismiss();syncStorage(false);});margin(form,sync,-1,dp(42),0,4,0,4,0);
  Button recoverGame=button("Recover a game from storage");recoverGame.setOnClickListener(v->{dialog.dismiss();chooseRecover();});margin(form,recoverGame,-1,dp(42),0,4,0,4,0);
  Button localOnly=button("Use local storage only");localOnly.setOnClickListener(v->{if(s.storageSyncing){Toast.makeText(this,"Wait for storage recovery to finish",Toast.LENGTH_SHORT).show();return;}s.library.prefs().edit().putString("libraryBackend","local").apply();s.storageMessage="";dialog.dismiss();Toast.makeText(this,"Local storage only; files preserved",Toast.LENGTH_LONG).show();});margin(form,localOnly,-1,dp(42),0,4,0,4,0);
  Button backup=button("Back up library");backup.setOnClickListener(v->{dialog.dismiss();syncStorage(true);});margin(form,backup,-1,dp(42),0,4,0,4,0);
  Button stop=button("Stop current game");stop.setOnClickListener(v->{s.stopGame();dialog.dismiss();});margin(form,stop,-1,dp(42),0,4,0,4,0);dialog.show();
 }
 void configureCloud(){
  RetroService s=RetroService.instance;if(s==null||s.storageSyncing)return;
  LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(18),dp(8),dp(18),dp(8));
  String[] labels={"HTTPS endpoint","Bucket","Region","Access key","Secret key","Folder prefix (optional)"};
  String[] names={"s3Endpoint","s3Bucket","s3Region","s3Access","s3Secret","s3Prefix"};
  EditText[] fields=new EditText[labels.length];
  for(int i=0;i<labels.length;i++){
   form.addView(text(labels[i],14,FG));EditText field=new EditText(this);field.setSingleLine(true);
   if(i==4){field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);field.setHint("Re-enter secret key");}
   else{field.setText(s.library.prefs().getString(names[i],i==2?"eu-west-1":""));if(i==0){field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);field.setHint("https://s3.example.com");}}
   form.addView(field);fields[i]=field;
  }
  TextView info=text("Test bucket checks listing, uploads a tiny unique test file, reads it back and attempts to remove that file. No existing files are changed.",13,MUTED);form.addView(info);
  TextView result=text("",14,FG);result.setTextIsSelectable(true);form.addView(result);
  ScrollView scroll=new ScrollView(this);scroll.addView(form);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("S3-compatible library").setView(scroll).setNegativeButton("Cancel",null).setNeutralButton("Test bucket",null).setPositiveButton("Save",null).create();
  dialog.setOnShowListener(v->{
   Button save=dialog.getButton(AlertDialog.BUTTON_POSITIVE),test=dialog.getButton(AlertDialog.BUTTON_NEUTRAL),cancel=dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
   java.util.function.Consumer<Boolean> action=testing->{
    if(s.storageSyncing){result.setText("Wait for storage recovery to finish");return;}
    String[] value=new String[fields.length];for(int i=0;i<fields.length;i++){value[i]=fields[i].getText().toString().trim();fields[i].setEnabled(false);}
    save.setEnabled(false);test.setEnabled(false);cancel.setEnabled(false);dialog.setCancelable(false);
    result.setText(testing?"Testing list, write and read…":"Checking bucket access…");
    new Thread(()->{
     try{
      if(testing){
       String report=new S3Library(value[0],value[1],value[2],value[3],value[4],value[5]).testBucket(getCacheDir());
       runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&dialog.isShowing())result.setText(report);});
      }else{
       s.library.setS3(value[0],value[1],value[2],value[3],value[4],value[5]);s.scheduleStorage(true);
       runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){dialog.dismiss();Toast.makeText(this,"S3 listing verified. Recovering and backing up library…",Toast.LENGTH_LONG).show();}});
      }
     }catch(Exception e){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&dialog.isShowing())result.setText(S3Library.testError(e));});}
     finally{runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&dialog.isShowing()){for(EditText field:fields)field.setEnabled(true);save.setEnabled(true);test.setEnabled(true);cancel.setEnabled(true);dialog.setCancelable(true);}});}
    }).start();
   };
   test.setOnClickListener(btn->action.accept(true));save.setOnClickListener(btn->action.accept(false));
  });dialog.show();
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==NativeGameImport.PICK_GAMES){if(result==RESULT_OK)nativeImport.receive(data);return;}if(request==42&&result==RESULT_OK&&data!=null&&data.getData()!=null&&RetroService.instance!=null){try{android.net.Uri uri=data.getData();if((data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0||(data.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION)==0)throw new SecurityException("Folder must be readable and writable");getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);RetroService s=RetroService.instance;if(s.storageSyncing)throw new IllegalStateException("Wait for storage recovery to finish");synchronized(s.library){s.library.setTree(uri);}s.scheduleStorage(true);Toast.makeText(this,"Library folder selected. Recovering and backing up…",Toast.LENGTH_LONG).show();}catch(Exception e){Toast.makeText(this,e.toString(),Toast.LENGTH_LONG).show();}}}
 void updatePairing(RetroService s){BrowserPairing.Pending p=s==null?null:s.pairing.awaiting();displayedPairId=p==null?"":p.id;pairBar.setVisibility(p==null?View.GONE:View.VISIBLE);if(p!=null)pairInfo.setText("Pair browser: "+p.code+"  ·  "+p.ip+"  ·  Verify the matching code");}
 String address(){try{for(NetworkInterface n:Collections.list(NetworkInterface.getNetworkInterfaces()))for(InetAddress a:Collections.list(n.getInetAddresses()))if(a instanceof Inet4Address&&!a.isLoopbackAddress()&&a.isSiteLocalAddress())return a.getHostAddress();}catch(Exception ignored){}return "SHIELD-IP";}
 void showGameScreen(RetroService s){
  nativeGame=s.activeGame;
  if(!phoneTouch){setContentView(screen);return;}
  if(nativeControls!=null)nativeControls.clear();
  if(screen.getParent() instanceof ViewGroup)((ViewGroup)screen.getParent()).removeView(screen);
  boolean landscape=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
  nativeControls=new NativeTouchControls(this,s.activeCore,landscape,NativeControlMapping.wheelEnabled(this,s,s.activeGame));
  FrameLayout root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);root.setKeepScreenOn(true);
  LinearLayout column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);column.setMotionEventSplittingEnabled(true);
  LinearLayout toolbar=row();toolbar.setPadding(dp(5),dp(3),dp(5),dp(3));toolbar.setBackgroundColor(BG);
  nativeGameTitle=text(titleFor(s.activeGame),14,FG);nativeGameTitle.setSingleLine(true);nativeGameTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);margin(toolbar,nativeGameTitle,0,-2,2,0,3,0,1);
  nativePadButton=button("Gamepad");nativePadButton.setTextSize(12);nativePadButton.setPadding(dp(6),0,dp(6),0);nativePadButton.setOnClickListener(v->{nativeControls.toggleGamepad();updateNativeButtons();});margin(toolbar,nativePadButton,-2,dp(38),2,0,2,0,0);
  nativeKeyboardButton=button("Keyboard");nativeKeyboardButton.setTextSize(12);nativeKeyboardButton.setPadding(dp(6),0,dp(6),0);nativeKeyboardButton.setOnClickListener(v->{nativeControls.toggleKeyboard();updateNativeButtons();});margin(toolbar,nativeKeyboardButton,-2,dp(38),2,0,2,0,0);
  Button map=button("Map");map.setTextSize(12);map.setPadding(dp(6),0,dp(6),0);map.setOnClickListener(v->{if(nativeControls!=null)NativeControlMapping.show(this,s,s.activeGame,nativeControls);});margin(toolbar,map,-2,dp(38),2,0,2,0,0);
  ImageButton camera=iconButton(android.R.drawable.ic_menu_camera,"Capture game cover");camera.setOnClickListener(v->captureCurrentCover(s));margin(toolbar,camera,dp(38),dp(38),2,0,2,0,0);
  Button stop=button("Stop");stop.setTextSize(12);stop.setPadding(dp(6),0,dp(6),0);stop.setOnClickListener(v->{nativeControls.clear();s.stopGame();});margin(toolbar,stop,-2,dp(38),2,0,0,0,0);
  column.addView(toolbar,new LinearLayout.LayoutParams(-1,-2));root.addView(column,new FrameLayout.LayoutParams(-1,-1));
  if(landscape){nativeControls.attachLandscapeScreen(screen);column.addView(nativeControls,new LinearLayout.LayoutParams(-1,0,1));}else{column.addView(screen,new LinearLayout.LayoutParams(-1,0,1));column.addView(nativeControls,new LinearLayout.LayoutParams(-1,-2));}
  updateNativeButtons();setContentView(root);
 }
 void updateNativeButtons(){nativePadButton.setSelected(nativeControls.isGamepadShown());nativeKeyboardButton.setSelected(nativeControls.isKeyboardShown());}
 void closeNativeControls(){if(nativeControls!=null){nativeControls.clear();nativeControls=null;}}
 Runnable refresh=new Runnable(){public void run(){RetroService s=RetroService.instance;if(s!=null){android.graphics.Bitmap frame=s.frame;if(frame!=null){if(!playing||phoneTouch&&!nativeGame.equals(s.activeGame)){playing=true;showGameScreen(s);}screen.setImageBitmap(frame);}else{boolean returned=playing;if(playing){playing=false;closeNativeControls();screen.setImageDrawable(null);setContentView(menu);}status.setText(s.status+(s.storageMessage.isEmpty()?"":" · "+s.storageMessage));updatePairing(s);long time=SystemClock.elapsedRealtime();if(managerAddress.isEmpty()||time-lastAddress>5000){managerAddress="http://"+address()+":8080";managerInfo.setText(managerAddress);lastAddress=time;}if(returned||time-lastScan>1000){lastScan=time;String[] games=s.library.games();long stamp=s.coverRevision+s.covers.lastModified()+s.games.lastModified();boolean changed=!Arrays.equals(games,allGames),first=allGames.length==0&&games.length>0;allGames=games;if(changed||returned){applyFilter(returned||first);}else if(stamp!=lastCoverStamp){adapter.notifyDataSetChanged();}lastCoverStamp=stamp;}}}h.postDelayed(this,playing?16:500);}};
 int bit(int k){switch(k){case KeyEvent.KEYCODE_BUTTON_A:return 0;case KeyEvent.KEYCODE_BUTTON_X:return 1;case KeyEvent.KEYCODE_BUTTON_SELECT:return 2;case KeyEvent.KEYCODE_BUTTON_START:return 3;case KeyEvent.KEYCODE_DPAD_UP:return 4;case KeyEvent.KEYCODE_DPAD_DOWN:return 5;case KeyEvent.KEYCODE_DPAD_LEFT:return 6;case KeyEvent.KEYCODE_DPAD_RIGHT:return 7;case KeyEvent.KEYCODE_BUTTON_B:return 8;case KeyEvent.KEYCODE_BUTTON_Y:return 9;case KeyEvent.KEYCODE_BUTTON_L1:return 10;case KeyEvent.KEYCODE_BUTTON_R1:return 11;case KeyEvent.KEYCODE_BUTTON_L2:return 12;case KeyEvent.KEYCODE_BUTTON_R2:return 13;case KeyEvent.KEYCODE_BUTTON_THUMBL:return 14;case KeyEvent.KEYCODE_BUTTON_THUMBR:return 15;default:return -1;}}
 int retroKey(int k){if(k>=KeyEvent.KEYCODE_F1&&k<=KeyEvent.KEYCODE_F12)return 282+k-KeyEvent.KEYCODE_F1;if(k>=KeyEvent.KEYCODE_A&&k<=KeyEvent.KEYCODE_Z)return 'a'+k-KeyEvent.KEYCODE_A;if(k>=KeyEvent.KEYCODE_0&&k<=KeyEvent.KEYCODE_9)return '0'+k-KeyEvent.KEYCODE_0;switch(k){case KeyEvent.KEYCODE_SHIFT_LEFT:return 304;case KeyEvent.KEYCODE_SHIFT_RIGHT:return 303;case KeyEvent.KEYCODE_CTRL_LEFT:return 306;case KeyEvent.KEYCODE_CTRL_RIGHT:return 305;case KeyEvent.KEYCODE_ALT_LEFT:return 308;case KeyEvent.KEYCODE_ALT_RIGHT:return 307;case KeyEvent.KEYCODE_CAPS_LOCK:return 301;case KeyEvent.KEYCODE_INSERT:return 277;case KeyEvent.KEYCODE_FORWARD_DEL:return 127;case KeyEvent.KEYCODE_MOVE_HOME:return 278;case KeyEvent.KEYCODE_MOVE_END:return 279;case KeyEvent.KEYCODE_PAGE_UP:return 280;case KeyEvent.KEYCODE_PAGE_DOWN:return 281;case KeyEvent.KEYCODE_MINUS:return 45;case KeyEvent.KEYCODE_EQUALS:return 61;case KeyEvent.KEYCODE_LEFT_BRACKET:return 91;case KeyEvent.KEYCODE_RIGHT_BRACKET:return 93;case KeyEvent.KEYCODE_BACKSLASH:return 92;case KeyEvent.KEYCODE_SEMICOLON:return 59;case KeyEvent.KEYCODE_APOSTROPHE:return 39;case KeyEvent.KEYCODE_COMMA:return 44;case KeyEvent.KEYCODE_PERIOD:return 46;case KeyEvent.KEYCODE_SLASH:return 47;case KeyEvent.KEYCODE_GRAVE:return 96;case KeyEvent.KEYCODE_NUMPAD_ENTER:return 13;case KeyEvent.KEYCODE_TAB:return 9;case KeyEvent.KEYCODE_SPACE:return 32;case KeyEvent.KEYCODE_ENTER:return 13;case KeyEvent.KEYCODE_DEL:return 8;case KeyEvent.KEYCODE_ESCAPE:return 27;case KeyEvent.KEYCODE_DPAD_UP:return 273;case KeyEvent.KEYCODE_DPAD_DOWN:return 274;case KeyEvent.KEYCODE_DPAD_RIGHT:return 275;case KeyEvent.KEYCODE_DPAD_LEFT:return 276;default:return -1;}}
 @Override public boolean dispatchKeyEvent(KeyEvent e){RetroService s=RetroService.instance;if(!playing&&e.getKeyCode()==KeyEvent.KEYCODE_BUTTON_A){if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){View focus=getCurrentFocus();if(focus==grid){int pos=Math.max(0,grid.getSelectedItemPosition());if(pos>=0&&pos<visibleGames.size())playGame(visibleGames.get(pos));}else if(focus!=null&&focus.isClickable())focus.performClick();}return true;}if(playing&&s!=null){boolean down=e.getAction()==KeyEvent.ACTION_DOWN;if(!phoneTouch&&e.getKeyCode()==KeyEvent.KEYCODE_F12){if(down&&e.getRepeatCount()==0)captureCurrentCover(s);return true;}if(e.getKeyCode()==KeyEvent.KEYCODE_BACK){if(down)s.stopGame();return true;}if((e.getSource()&InputDevice.SOURCE_KEYBOARD)==InputDevice.SOURCE_KEYBOARD&&(e.getSource()&InputDevice.SOURCE_GAMEPAD)!=InputDevice.SOURCE_GAMEPAD){int k=retroKey(e.getKeyCode());if(k>=0){synchronized(s){s.keys[k]=down;}return true;}}int bit=bit(e.getKeyCode());if(bit>=0){s.button(e.getDeviceId(),bit,down);return true;}}return super.dispatchKeyEvent(e);}
 float mouseLastX,mouseLastY;boolean mousePositionKnown;
 boolean handleDosMouse(MotionEvent e){RetroService s=RetroService.instance;if(!playing||s==null||!s.dosActive||(e.getSource()&InputDevice.SOURCE_MOUSE)!=InputDevice.SOURCE_MOUSE){mousePositionKnown=false;return false;}int action=e.getActionMasked();if(action==MotionEvent.ACTION_HOVER_EXIT||action==MotionEvent.ACTION_CANCEL){mousePositionKnown=false;s.mouseMotion(0,0,0);return true;}float x=e.getX(),y=e.getY();int dx=mousePositionKnown?Math.round(x-mouseLastX):0,dy=mousePositionKnown?Math.round(y-mouseLastY):0;mouseLastX=x;mouseLastY=y;mousePositionKnown=true;int buttons=e.getButtonState(),bits=(buttons&MotionEvent.BUTTON_PRIMARY)!=0?1:0;if((buttons&MotionEvent.BUTTON_SECONDARY)!=0)bits|=2;if((buttons&MotionEvent.BUTTON_TERTIARY)!=0)bits|=4;s.mouseMotion(dx,dy,bits);return true;}
 @Override public boolean dispatchGenericMotionEvent(MotionEvent e){return handleDosMouse(e)||super.dispatchGenericMotionEvent(e);}
 @Override public boolean dispatchTouchEvent(MotionEvent e){return handleDosMouse(e)||super.dispatchTouchEvent(e);}
 @Override public boolean onGenericMotionEvent(MotionEvent e){RetroService s=RetroService.instance;if(!playing&&(e.getSource()&InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK&&e.getAction()==MotionEvent.ACTION_MOVE){float x=e.getAxisValue(MotionEvent.AXIS_X),y=e.getAxisValue(MotionEvent.AXIS_Y);int direction=Math.max(Math.abs(x),Math.abs(y))<0.55f?0:Math.abs(x)>Math.abs(y)?(x<0?KeyEvent.KEYCODE_DPAD_LEFT:KeyEvent.KEYCODE_DPAD_RIGHT):(y<0?KeyEvent.KEYCODE_DPAD_UP:KeyEvent.KEYCODE_DPAD_DOWN);long time=SystemClock.elapsedRealtime();if(direction!=0&&(direction!=lastMenuDirection||time-lastMenuMove>250)){lastMenuMove=time;super.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,direction));super.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,direction));}lastMenuDirection=direction;return direction!=0||super.onGenericMotionEvent(e);}if(playing&&s!=null&&(e.getSource()&InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK){float x=e.getAxisValue(MotionEvent.AXIS_HAT_X),y=e.getAxisValue(MotionEvent.AXIS_HAT_Y);if(x==0)x=e.getAxisValue(MotionEvent.AXIS_X);if(y==0)y=e.getAxisValue(MotionEvent.AXIS_Y);int bits=(y<-.5?1<<4:0)|(y>.5?1<<5:0)|(x<-.5?1<<6:0)|(x>.5?1<<7:0);if(e.getAxisValue(MotionEvent.AXIS_LTRIGGER)>.5||e.getAxisValue(MotionEvent.AXIS_BRAKE)>.5)bits|=1<<12;if(e.getAxisValue(MotionEvent.AXIS_RTRIGGER)>.5||e.getAxisValue(MotionEvent.AXIS_GAS)>.5)bits|=1<<13;s.controllerMotion(e.getDeviceId(),bits);return true;}return super.onGenericMotionEvent(e);}
 @Override protected void onResume(){super.onResume();if(phoneTouch&&RetroService.instance!=null)RetroService.instance.setPhoneForeground(true);h.removeCallbacks(refresh);h.post(refresh);}
 @Override protected void onPause(){super.onPause();h.removeCallbacks(refresh);if(nativeControls!=null)nativeControls.clear();mousePositionKnown=false;RetroService s=RetroService.instance;if(s!=null){s.clearPhysical();if(phoneTouch)s.setPhoneForeground(false);}}
 @Override protected void onDestroy(){nativeImport.close();h.removeCallbacks(refresh);closeNativeControls();RetroService s=RetroService.instance;if(phoneTouch&&isFinishing()&&s!=null)s.stopLocalPhoneGame();coverWorker.shutdownNow();coverCache.evictAll();super.onDestroy();}
}

