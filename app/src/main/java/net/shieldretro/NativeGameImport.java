package net.shieldretro;

import android.app.AlertDialog;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.*;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

/** Native Android import UI; all content goes through the existing library validation. */
final class NativeGameImport {
 static final int PICK_GAMES=43;
 static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
 static final AtomicBoolean BUSY=new AtomicBoolean();
 final AtomicBoolean stopAfterCurrent=new AtomicBoolean();
 static final String CATALOG_URL="https://raw.githubusercontent.com/teafmartins/ShieldRetro/main/app/src/main/assets/game-sources.json";
 static final int CATALOG_MAX=256*1024;
 static final class Source {
  final String label,url;
  Source(String label,String url){this.label=label;this.url=url;}
 }
 static List<Source> parseCatalog(String raw)throws Exception{
  JSONObject doc=new JSONObject(raw);if(doc.optInt("schema")!=1)throw new IOException("Unknown catalog schema");
  JSONArray items=doc.getJSONArray("sources");if(items.length()<1||items.length()>200)throw new IOException("Invalid catalog size");
  ArrayList<Source> list=new ArrayList<>();HashSet<String> seen=new HashSet<>();
  for(int i=0;i<items.length();i++){
   JSONObject entry=items.getJSONObject(i);String platform=entry.getString("platform").trim(),name=entry.getString("name").trim(),url=entry.getString("url").trim();
   java.net.URL parsed=new java.net.URL(url);
   if(platform.isEmpty()||platform.length()>60||name.isEmpty()||name.length()>140||url.length()>2048||!"https".equals(parsed.getProtocol())||parsed.getHost().isEmpty()||parsed.getUserInfo()!=null)throw new IOException("Invalid catalog entry");
   if(seen.add(url))list.add(new Source(platform+" — "+name,url));
  }
  if(list.isEmpty())throw new IOException("Empty game catalog");
  return list;
 }
 static String readCatalog(InputStream in)throws IOException{ByteArrayOutputStream data=new ByteArrayOutputStream();LibraryImport.copy(in,data,CATALOG_MAX);return new String(data.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);}
 final MainActivity activity;
 AlertDialog active;
 NativeGameImport(MainActivity activity){this.activity=activity;}
 boolean alive(){return !activity.isFinishing()&&!activity.isDestroyed();}
 void close(){if(active!=null){active.dismiss();active=null;}}
 void toast(String message){if(alive())Toast.makeText(activity,message,Toast.LENGTH_LONG).show();}
 void show(AlertDialog dialog){if(!alive())return;close();active=dialog;dialog.show();}
 boolean available(){if(BUSY.get()){toast("An import or scan is already running");return false;}if(RetroService.instance==null){toast("Library is starting. Try again.");return false;}return true;}
 LinearLayout panel(){LinearLayout p=new LinearLayout(activity);p.setOrientation(LinearLayout.VERTICAL);p.setPadding(activity.dp(18),activity.dp(8),activity.dp(18),activity.dp(8));return p;}
 EditText field(String hint){EditText e=new EditText(activity);e.setSingleLine(true);e.setHint(hint);return e;}
 void chooseFiles(){
  if(!available())return;
  try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);activity.startActivityForResult(i,PICK_GAMES);}
  catch(ActivityNotFoundException e){toast("No Android file picker available");}
 }
 void sources(){
  if(!available())return;
  run("Loading game sources",(service,progress)->{
   android.content.SharedPreferences prefs=service.getSharedPreferences("game_sources",0);String status="Online";
   List<Source> sources;
   try{
    java.net.HttpURLConnection c=LibraryImport.connect(CATALOG_URL);String raw;try(InputStream in=c.getInputStream()){raw=readCatalog(in);}finally{c.disconnect();}
    sources=parseCatalog(raw);prefs.edit().putString("lastValidCatalog",raw).apply();
   }catch(Exception onlineError){
    status="Offline / cached";
    try{sources=parseCatalog(prefs.getString("lastValidCatalog",""));}catch(Exception cachedError){status="Built-in / offline";try(InputStream in=service.getAssets().open("game-sources.json")){sources=parseCatalog(readCatalog(in));}}
   }
   List<Source> catalog=sources;String mode=status;finish(()->showSources(catalog,mode));
  });
 }
 void showSources(List<Source> catalog,String mode){
  LinearLayout p=panel();EditText filter=field("Search platform or source");p.addView(filter);
  TextView info=new TextView(activity);info.setText(mode+" · "+catalog.size()+" sources");p.addView(info);
  ListView list=new ListView(activity);p.addView(list,new LinearLayout.LayoutParams(-1,activity.dp(Math.min(390,Math.max(145,activity.getResources().getDisplayMetrics().heightPixels/activity.getResources().getDisplayMetrics().density/2)))));
  ArrayList<Source> visible=new ArrayList<>();
  Runnable refresh=()->{visible.clear();String q=filter.getText().toString().trim().toLowerCase(Locale.ROOT);ArrayList<String> labels=new ArrayList<>();for(Source source:catalog)if(source.label.toLowerCase(Locale.ROOT).contains(q)){visible.add(source);labels.add(source.label);}list.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_list_item_1,labels));};
  filter.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){refresh.run();}public void afterTextChanged(Editable e){}});
  list.setOnItemClickListener((parent,v,pos,id)->urlDialog(visible.get(pos).url));refresh.run();
  show(new AlertDialog.Builder(activity).setTitle("Free game sources").setView(p).setNegativeButton("Close",null).create());
 }
 void urlDialog(String initial){
  if(!available())return;
  LinearLayout p=panel();EditText url=field("Game or web page URL");url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);url.setText(initial);p.addView(url);
  EditText name=field("Filename override (optional)");p.addView(name);
  TextView info=new TextView(activity);info.setText("Scan a page for game files, or download a direct game/ZIP link. Only import content you have permission to use.");p.addView(info);
  Button browse=activity.button("Open in browser");p.addView(browse,new LinearLayout.LayoutParams(-1,activity.dp(42)));browse.setOnClickListener(v->{String value=url.getText().toString().trim();try{java.net.URL parsed=new java.net.URL(value);if(!("https".equals(parsed.getProtocol())||"http".equals(parsed.getProtocol()))||parsed.getHost().isEmpty()||parsed.getUserInfo()!=null)throw new IOException("Use a valid HTTP(S) URL");activity.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(value)));}catch(Exception e){toast("Cannot open page: "+error(e));}});
  AlertDialog d=new AlertDialog.Builder(activity).setTitle("Import from URL").setView(p).setNegativeButton("Cancel",null).setNeutralButton("Download URL",null).setPositiveButton("Find games",null).create();show(d);
  d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String value=url.getText().toString().trim();if(value.isEmpty()){url.setError("Enter a URL");return;}scan(value);});
  d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{String value=url.getText().toString().trim();if(value.isEmpty()){url.setError("Enter a URL");return;}String filename=name.getText().toString().trim();if(!filename.isEmpty()&&!LibraryImport.game(filename)&&!LibraryImport.archive(filename)){name.setError("Use a supported game or ZIP extension");return;}download(Collections.singletonList(new Entry(value,filename.isEmpty()?"Direct download":filename,filename)));});
 }
 interface Job {void run(RetroService s,TextView progress)throws Exception;}
 void run(String title,Job job){
  RetroService s=RetroService.instance;if(s==null||!BUSY.compareAndSet(false,true)){toast("Library busy or unavailable");return;}
  stopAfterCurrent.set(false);LinearLayout p=panel();ProgressBar bar=new ProgressBar(activity);p.addView(bar);TextView progress=new TextView(activity);progress.setText("Please wait…");p.addView(progress);
  AlertDialog.Builder builder=new AlertDialog.Builder(activity).setTitle(title).setView(p).setCancelable(false);boolean stoppable=title.equals("Downloading games")||title.equals("Importing local games");if(stoppable)builder.setNegativeButton("Stop after current",null);AlertDialog wait=builder.create();show(wait);if(stoppable)wait.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{stopAfterCurrent.set(true);wait.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);});
  WORKER.execute(()->{try{job.run(s,progress);}catch(Exception e){finish(()->message("Import error",error(e)));}finally{BUSY.set(false);}});
 }
 void finish(Runnable result){activity.runOnUiThread(()->{if(alive()){close();activity.lastScan=0;result.run();}});}
 void update(TextView view,String value){activity.runOnUiThread(()->{if(alive())view.setText(value);});}
 static String error(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
 void message(String title,String message){show(new AlertDialog.Builder(activity).setTitle(title).setMessage(message).setPositiveButton("OK",null).create());}
 static final class Entry {
  final String url,name,override;
  Entry(String url,String name,String override){this.url=url;this.name=name;this.override=override;}
 }
 void scan(String url){run("Finding games",(s,p)->{
  JSONObject result=s.library.scan(url);JSONArray games=result.optJSONArray("games");ArrayList<Entry> entries=new ArrayList<>();
  if(games!=null)for(int i=0;i<games.length();i++){JSONObject item=games.optJSONObject(i);if(item==null)continue;String href=item.optString("url"),name=item.optString("name");if(!href.isEmpty()&&(LibraryImport.game(name)||LibraryImport.archive(name)))entries.add(new Entry(href,name,name));}
  boolean truncated=result.optBoolean("truncated");finish(()->{if(entries.isEmpty()){show(new AlertDialog.Builder(activity).setTitle("No direct game links found").setMessage("This page may use JavaScript, or the file may need a filename override. Try another page or download using your browser, then choose the file.").setNegativeButton("Close",null).setPositiveButton("Edit URL",(d,w)->urlDialog(url)).create());}else results(entries,truncated);});
 });}
 void results(List<Entry> entries,boolean truncated){
  LinearLayout p=panel();EditText search=field("Search game files");p.addView(search);
  TextView count=new TextView(activity);p.addView(count);
  ListView list=new ListView(activity);list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);p.addView(list,new LinearLayout.LayoutParams(-1,activity.dp(Math.min(340,Math.max(145,activity.getResources().getDisplayMetrics().heightPixels/activity.getResources().getDisplayMetrics().density/3)))));
  ArrayList<Entry> visible=new ArrayList<>();LinkedHashSet<Entry> selected=new LinkedHashSet<>();
  Runnable refresh=()->{visible.clear();String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);ArrayList<String> labels=new ArrayList<>();for(Entry e:entries)if(e.name.toLowerCase(Locale.ROOT).contains(q)){visible.add(e);labels.add(e.name);}
   list.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_list_item_multiple_choice,labels));list.clearChoices();for(int i=0;i<visible.size();i++)list.setItemChecked(i,selected.contains(visible.get(i)));
   count.setText(visible.size()+" / "+entries.size()+" files · "+selected.size()+" selected"+(truncated?" · truncated":""));};
  list.setOnItemClickListener((parent,v,pos,id)->{Entry e=visible.get(pos);if(list.isItemChecked(pos))selected.add(e);else selected.remove(e);count.setText(visible.size()+" / "+entries.size()+" files · "+selected.size()+" selected"+(truncated?" · truncated":""));});
  search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int c){refresh.run();}public void afterTextChanged(Editable e){}});
  LinearLayout buttons=new LinearLayout(activity);Button all=activity.button("Select visible"),clear=activity.button("Clear");buttons.addView(all,new LinearLayout.LayoutParams(0,activity.dp(42),1));buttons.addView(clear,new LinearLayout.LayoutParams(0,activity.dp(42),1));p.addView(buttons);all.setOnClickListener(v->{selected.addAll(visible);refresh.run();});clear.setOnClickListener(v->{selected.clear();refresh.run();});refresh.run();
  AlertDialog d=new AlertDialog.Builder(activity).setTitle("Game downloads").setView(p).setNegativeButton("Close",null).setPositiveButton("Download selected",null).create();show(d);
  d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(selected.isEmpty()){toast("Select at least one game");return;}download(new ArrayList<>(selected));});
 }
 static final class Summary {
  int imported,failed,warningCount;final ArrayList<String> details=new ArrayList<>();
  void detail(String value){if(details.size()<20)details.add(value.length()>300?value.substring(0,300)+"…":value);}
  void success(JSONObject result){JSONArray games=result.optJSONArray("games"),warnings=result.optJSONArray("warnings");if(games!=null)imported+=games.length();if(warnings!=null)for(int i=0;i<warnings.length();i++){warningCount++;detail(warnings.optString(i));}}
  void failure(String label,Exception e){failed++;detail(label+": "+error(e));}
  String text(){return imported+" game(s) imported · "+failed+" file(s) failed · "+warningCount+" warning(s)"+(details.isEmpty()?"":"\n\n"+String.join("\n",details)+(failed+warningCount>details.size()?"\n…":""));}
 }
 void download(List<Entry> entries){run("Downloading games",(s,p)->{Summary summary=new Summary();for(int i=0;i<entries.size();i++){if(stopAfterCurrent.get())break;Entry e=entries.get(i);update(p,(i+1)+" / "+entries.size()+" — "+e.name);try{summary.success(s.library.importUrl(e.url,e.override,null,true));}catch(Exception ex){summary.failure(e.name,ex);}}boolean stopped=stopAfterCurrent.get();finish(()->message(stopped?"Download stopped":"Download complete",summary.text()));});}
 String displayName(ContentResolver resolver,Uri uri){try(Cursor cursor=resolver.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(cursor!=null&&cursor.moveToFirst()){String value=cursor.getString(0);if(value!=null)return LibraryImport.basename(value);}}catch(Exception ignored){}String path=uri.getLastPathSegment();return path==null?"":LibraryImport.basename(path);}
 void receive(Intent data){
  if(data==null)return;LinkedHashSet<Uri> urls=new LinkedHashSet<>();ClipData clip=data.getClipData();if(clip!=null)for(int i=0;i<clip.getItemCount();i++){Uri uri=clip.getItemAt(i).getUri();if(uri!=null)urls.add(uri);}if(data.getData()!=null)urls.add(data.getData());if(urls.isEmpty())return;
  run("Importing local games",(s,p)->{Summary summary=new Summary();ContentResolver resolver=s.getContentResolver();int index=0;for(Uri uri:urls){if(stopAfterCurrent.get())break;String name=displayName(resolver,uri);update(p,(++index)+" / "+urls.size()+" — "+name);File stage=null;try{if(!LibraryImport.game(name)&&!LibraryImport.archive(name))throw new IOException("Unsupported game or ZIP filename");stage=File.createTempFile("native-import-",".part",s.games);try(InputStream in=resolver.openInputStream(uri);OutputStream out=new FileOutputStream(stage)){if(in==null||LibraryImport.copy(in,out,LibraryImport.MAX_GAME)==0)throw new IOException("Empty file");}summary.success(s.library.importFile(stage,name,null,true));}catch(Exception e){summary.failure(name,e);}finally{if(stage!=null)stage.delete();}}boolean stopped=stopAfterCurrent.get();finish(()->message(stopped?"Import stopped":"Import complete",summary.text()));});
 }
}
