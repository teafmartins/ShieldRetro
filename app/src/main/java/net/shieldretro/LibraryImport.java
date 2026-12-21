package net.shieldretro;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/** Download and stage content as data only. Remote storage is accessed through Android's document provider. */
final class LibraryImport {
 static final long MAX_GAME=1024L*1024*1024, MAX_COVER=5L*1024*1024, MAX_PAGE=8L*1024*1024;
 static final int MAX_SCAN_GAMES=10000,MAX_SCAN_RESULT_BYTES=4*1024*1024;
 final RetroService service; final File temporary;
 LibraryImport(RetroService s){service=s;File cache=s.getCacheDir();File[] stale=cache.listFiles((d,n)->n.startsWith("session-games-"));if(stale!=null)for(File folder:stale){File[] old=folder.listFiles();if(old!=null)for(File f:old)f.delete();folder.delete();}temporary=new File(cache,"session-games-"+UUID.randomUUID());temporary.mkdirs();}
 static boolean game(String n){return n!=null&&n.toLowerCase(Locale.ROOT).matches(".*\\.(tap|tzx|sna|z80|szx|adf|adz|lha|hdf|ipf|dms|nes|fds|unf|unif|sfc|smc|fig|swc|bs|md|gen|smd|bin|sms|gg|gba|gb|gbc|chd|pbp|iso|img|cue|dosz|exe|com|bat|ima|vhd)$");}
 static boolean dos(String n){return n!=null&&n.toLowerCase(Locale.ROOT).matches(".*\\.(dosz|exe|com|bat|ima|vhd)$");}
 static boolean archive(String n){return n!=null&&n.toLowerCase(Locale.ROOT).endsWith(".zip");}
 static boolean image(String n){return n!=null&&n.toLowerCase(Locale.ROOT).matches(".*\\.(jpg|jpeg|png|webp)$");}
 static String basename(String n){n=n.replace('\\','/');n=n.substring(n.lastIndexOf('/')+1).replaceAll("[\\p{Cntrl}]","_").trim();if(n.length()>180||n.equals(".")||n.equals("..")||n.isEmpty())return "";return n;}
 static String urlName(URL u){String p=u.getPath();try{p=URLDecoder.decode(p.replace("+","%2B"),"UTF-8");}catch(Exception ignored){}return basename(p);}
 static URL checked(String input)throws IOException{
  if(input==null||input.length()>8192)throw new IOException("Invalid URL");
  URL u=new URL(input);if(!("https".equals(u.getProtocol())||"http".equals(u.getProtocol()))||u.getUserInfo()!=null||u.getHost().isEmpty())throw new IOException("Use an HTTP(S) URL without embedded credentials");
  for(InetAddress a:InetAddress.getAllByName(u.getHost()))if(a.isAnyLocalAddress()||a.isLoopbackAddress()||a.isLinkLocalAddress()||a.isMulticastAddress())throw new IOException("Localhost, link-local and multicast destinations are not allowed");
  return u;
 }
 static HttpURLConnection connect(String input)throws IOException{
  URL u=checked(input);
  for(int redirects=0;redirects<6;redirects++){
   HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(25000);c.setRequestProperty("User-Agent","ShieldRetro/0.2.12");c.setRequestProperty("Accept-Encoding","identity");
   try{int code=c.getResponseCode();if(code>=300&&code<400){String loc=c.getHeaderField("Location");if(loc==null)throw new IOException("Redirect without location");URL next=checked(new URL(u,loc).toString());if(u.getProtocol().equals("https")&&!next.getProtocol().equals("https"))throw new IOException("HTTPS downgrade rejected");u=next;c.disconnect();continue;}if(code<200||code>=300)throw new IOException("Download HTTP "+code);return c;}catch(IOException e){c.disconnect();throw e;}
  }throw new IOException("Too many redirects");
 }
 static long copy(InputStream in,OutputStream out,long limit)throws IOException{byte[] b=new byte[65536];long total=0;int n;while((n=in.read(b))!=-1){total+=n;if(total>limit)throw new IOException("File exceeds size limit");out.write(b,0,n);}return total;}
 static String filename(HttpURLConnection c){String cd=c.getHeaderField("Content-Disposition");if(cd!=null){java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)filename\\*?\\s*=\\s*(?:UTF-8''|\")?([^\";]+)").matcher(cd);if(m.find()){String n=m.group(1).trim();try{n=URLDecoder.decode(n.replace("+","%2B"),"UTF-8");}catch(Exception ignored){}n=basename(n);if(game(n)||archive(n)||image(n))return n;}}return urlName(c.getURL());}
 static boolean zip(File f)throws IOException{try(InputStream in=new FileInputStream(f)){return in.read()==0x50&&in.read()==0x4b&&in.read()==3&&in.read()==4;}}
 /** GitHub collection URLs use the public tree API rather than HTML blob pages. */
 JSONObject scanGitHub(String owner,String repo,String branch)throws Exception{
  String root="https://api.github.com/repos/"+owner+"/"+repo+"/git/trees/"+branch+"?recursive=1";
  HttpURLConnection c=connect(root);ByteArrayOutputStream data=new ByteArrayOutputStream();
  try(InputStream in=c.getInputStream()){copy(in,data,MAX_PAGE);}finally{c.disconnect();}
  JSONObject tree=new JSONObject(new String(data.toByteArray(),StandardCharsets.UTF_8));JSONArray files=tree.getJSONArray("tree"),links=new JSONArray();int total=0,resultBytes=0;boolean truncated=tree.optBoolean("truncated");
  for(int i=0;i<files.length();i++){
   JSONObject file=files.optJSONObject(i);if(file==null||!"blob".equals(file.optString("type"))||"120000".equals(file.optString("mode")))continue;
   String path=file.optString("path"),name=basename(path);long size=file.optLong("size",-1);
   if(path.isEmpty()||path.length()>2048||size<=0||size>MAX_GAME||(!game(name)&&!archive(name)))continue;
   // Old GBA .bin files cannot be automatically distinguished from Sega or PS1 images.
   if(owner.equalsIgnoreCase("retrobrews")&&repo.equalsIgnoreCase("gba-games")&&name.toLowerCase(Locale.ROOT).endsWith(".bin"))continue;
   String url="https://raw.githubusercontent.com/"+owner+"/"+repo+"/"+branch+"/"+S3Library.path(path);
   JSONObject item=new JSONObject().put("url",url).put("name",name);int bytes=item.toString().getBytes(StandardCharsets.UTF_8).length+1;total++;
   if(links.length()<MAX_SCAN_GAMES&&resultBytes+bytes<=MAX_SCAN_RESULT_BYTES){links.put(item);resultBytes+=bytes;}else truncated=true;
  }
  return new JSONObject().put("games",links).put("images",new JSONArray()).put("totalGames",total).put("truncated",truncated).put("pageTitle",owner+"/"+repo);
 }
 JSONObject scan(String input)throws Exception{
  if(input!=null){java.util.regex.Matcher github=java.util.regex.Pattern.compile("^https://github\\.com/([A-Za-z0-9_-]+)/([A-Za-z0-9_.-]+)/tree/([A-Za-z0-9_.-]+)/?$").matcher(input);if(github.matches())return scanGitHub(github.group(1),github.group(2),github.group(3));}
  HttpURLConnection c=connect(input);try{
   String n=filename(c),type=Objects.toString(c.getContentType(),"").toLowerCase(Locale.ROOT);
   JSONArray links=new JSONArray(),images=new JSONArray();String page=c.getURL().toString();
   if(!type.contains("html")){links.put(new JSONObject().put("url",page).put("name",n));return new JSONObject().put("games",links).put("images",images);}
   ByteArrayOutputStream data=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){try{copy(in,data,MAX_PAGE);}catch(IOException e){if("File exceeds size limit".equals(e.getMessage()))throw new IOException("Page exceeds the 8 MiB HTML scan limit; use a smaller directory or a paginated URL",e);throw e;}}
   org.jsoup.nodes.Document doc=Jsoup.parse(new ByteArrayInputStream(data.toByteArray()),null,page);
   Set<String> seen=new HashSet<>();int totalGames=0,resultBytes=0;boolean truncated=false;for(Element e:doc.select("a[href], img[src], meta[property=og:image][content]")){
    String attr=e.tagName().equals("a")?"href":e.tagName().equals("img")?"src":"content";String url=e.absUrl(attr);if(!url.startsWith("http://")&&!url.startsWith("https://"))continue;
    if(url.length()>8192||url.equals(page))continue;String name;try{name=urlName(new URL(url));}catch(Exception bad){continue;}
    boolean inferred=false;if(e.tagName().equals("a")&&!game(name)&&!archive(name)){String label=e.hasAttr("download")?e.attr("download"):e.text();if(label.isEmpty())label=e.text();label=basename(label);if(game(label)||archive(label)){name=label;inferred=true;}}
    if(e.tagName().equals("a")&&(game(name)||archive(name))){if(seen.add("file:"+url)){totalGames++;JSONObject item=new JSONObject().put("url",url).put("name",name).put("inferred",inferred);int bytes=item.toString().getBytes(StandardCharsets.UTF_8).length+1;if(links.length()<MAX_SCAN_GAMES&&resultBytes+bytes<=MAX_SCAN_RESULT_BYTES){links.put(item);resultBytes+=bytes;}else truncated=true;}}
    else if((image(name)||!e.tagName().equals("a"))&&images.length()<100&&seen.add("image:"+url))images.put(new JSONObject().put("url",url).put("name",name.isEmpty()?"Image":name));
   }
   JSONArray identified=new JSONArray();Set<String> names=new LinkedHashSet<>();
   // Text metadata is not a downloadable URL. Do not execute scripts, submit forms or bypass download restrictions.
   for(Element e:doc.select("body *")){if(names.size()>=100)break;String label=e.ownText().trim();if(label.length()>180||label.contains("/")||label.contains("\\"))continue;if(game(label)||archive(label))names.add(label);}
   for(String label:names)identified.put(label);
   Element heading=doc.selectFirst("h1");String title=heading==null?doc.title():heading.text();if(title.length()>250)title=title.substring(0,250);
   return new JSONObject().put("games",links).put("images",images).put("identified",identified).put("pageTitle",title).put("totalGames",totalGames).put("truncated",truncated).put("maxGames",MAX_SCAN_GAMES);

  }finally{c.disconnect();}
 }
 static final String COVER_SUFFIX=".cover.jpg";
 static boolean sidecar(String name){return name.endsWith(COVER_SUFFIX)&&game(name.substring(0,name.length()-COVER_SUFFIX.length()));}
 String[] games(){Set<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);for(File dir:new File[]{service.games,temporary})for(String name:service.list(dir))if(!sidecar(name))names.add(name);return names.toArray(new String[0]);}
 SharedPreferences removed(){return service.getSharedPreferences("removed_games",0);}
 String removedKey(String game){return service.profileKey(game).substring(8);}
 boolean excluded(String game){return removed().getBoolean(removedKey(game),false);}
 String storageIdentity(){String b=backend();if(b.equals("s3"))return b+"\n"+prefs().getString("s3Endpoint","")+"\n"+prefs().getString("s3Bucket","")+"\n"+prefs().getString("s3Prefix","");return b.equals("folder")?b+"\n"+tree():b;}
 void requireStorage(String expected)throws IOException{if(!storageIdentity().equals(expected))throw new IOException("Storage configuration changed; try again");}
 String legacyObject(String game)throws IOException{return "cover-"+service.legacyCover(game).getName();}
 synchronized String deleteGame(String name,boolean alsoExternal,String expected)throws Exception{
  requireStorage(expected);
  if(name.equals(service.activeGame))throw new IOException("Stop the game first");
  File rom=resolve(name);if(!rom.isFile()||!game(name))throw new IOException("Game not found");
  if(alsoExternal&&!external())throw new IOException("No external storage configured");
  if(external()){
   S3Library remote=backend().equals("s3")?s3():null;Map<String,Uri> files=remote==null?children():Collections.emptyMap();Set<String> names=remote!=null?remote.list():files.keySet();
   String side=name+COVER_SUFFIX,legacy=legacyObject(name);
   if(alsoExternal){
    try{
     // Remove artwork first; if that fails, the game remains available.
     for(String object:new String[]{side,legacy,name})if(names.contains(object)){
      if(remote!=null)remote.delete(object);
      else if(!DocumentsContract.deleteDocument(service.getContentResolver(),files.get(object)))throw new IOException("Could not delete "+object);
     }
     Set<String> remaining=remote!=null?remote.list():children().keySet();
     if(remaining.contains(name)||remaining.contains(side)||remaining.contains(legacy))throw new IOException("One or more objects are still visible in storage");
    }catch(Exception e){throw new IOException("External deletion incomplete; local game kept. "+S3Library.testError(e),e);}
   }else{
    // Do not discard the only copy when a previous backup failed.
    try{
     if(!names.contains(name))mirror(rom,name);
     File art=service.coverFile(name);if(art.isFile()&&!names.contains(side)&&!names.contains(legacy))mirror(art,side);
    }catch(Exception e){throw new IOException("Could not ensure a recoverable backup; local game kept. "+S3Library.testError(e),e);}
   }
  }
  if(name.equals(service.activeGame))throw new IOException("Game is running; local file kept");
  if(!rom.delete())throw new IOException("Could not delete local game");
  removed().edit().putBoolean(removedKey(name),true).apply();
  boolean warning=false;
  for(File dir:new File[]{service.games,temporary}){
   File duplicate=service.safe(dir,name);if(duplicate.exists()&&!duplicate.delete())warning=true;
   File side=service.safe(dir,name+COVER_SUFFIX);if(side.exists()&&!side.delete())warning=true;
  }
  File legacy=service.legacyCover(name);if(legacy.exists()&&!legacy.delete())warning=true;
  service.coverRevision++;
  return warning?"Game removal incomplete: some local files could not be deleted":alsoExternal?"Game deleted from device and storage":external()?"Game removed from device; backup retained":"Game deleted";
 }
 synchronized String[] recoverableGames(String expected)throws Exception{
  requireStorage(expected);if(!external())throw new IOException("Configure external storage first");
  Set<String> names=backend().equals("s3")?s3().list():children().keySet();Set<String> result=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
  for(String name:names)if(game(name))try{if(!resolve(name).isFile())result.add(name);}catch(IOException invalidName){/* Ignore unsafe external filenames. */}
  return result.toArray(new String[0]);
 }
 void restoreObject(String name,File dest,long max,S3Library remote,Map<String,Uri> files)throws Exception{
  File tmp=File.createTempFile("recover-",".part",dest.getParentFile());try{fetchBacking(name,tmp,max,remote,files);if(!tmp.renameTo(dest))throw new IOException("Could not save "+dest.getName());}finally{tmp.delete();}
 }
 synchronized String restoreGame(String name,String expected)throws Exception{
  requireStorage(expected);if(!external())throw new IOException("Configure external storage first");if(!game(name))throw new IOException("Invalid game");
  if(resolve(name).isFile())throw new IOException("Game already exists on this device");
  S3Library remote=backend().equals("s3")?s3():null;Map<String,Uri> files=remote==null?children():Collections.emptyMap();Set<String> names=remote!=null?remote.list():files.keySet();
  if(!names.contains(name))throw new IOException("Game no longer exists in external storage");
  restoreObject(name,service.safe(service.games,name),MAX_GAME,remote,files);
  removed().edit().remove(removedKey(name)).apply();
  String side=name+COVER_SUFFIX,legacy=legacyObject(name);
  try{
   if(names.contains(side))restoreObject(side,service.safe(service.games,side),MAX_COVER,remote,files);
   else if(names.contains(legacy))restoreObject(legacy,service.legacyCover(name),MAX_COVER,remote,files);
  }catch(Exception e){return "Game recovered; cover recovery failed: "+S3Library.testError(e);}
  finally{service.coverRevision++;}
  return "Game recovered";
 }
 File resolve(String name)throws IOException{File local=service.safe(service.games,name);return local.isFile()?local:service.safe(temporary,name);}
 boolean temporary(String name)throws IOException{return !service.safe(service.games,name).isFile()&&service.safe(temporary,name).isFile();}
 android.content.SharedPreferences prefs(){return service.getSharedPreferences("settings",0);}
 String backend(){return prefs().getString("libraryBackend",tree().isEmpty()?"local":"folder");}
 boolean external(){return !backend().equals("local");}
 S3Library s3()throws Exception{return new S3Library(prefs().getString("s3Endpoint",""),prefs().getString("s3Bucket",""),prefs().getString("s3Region",""),prefs().getString("s3Access",""),decrypt(prefs().getString("s3Secret","")),prefs().getString("s3Prefix",""));}
 static java.security.Key key()throws Exception{java.security.KeyStore store=java.security.KeyStore.getInstance("AndroidKeyStore");store.load(null);String alias="ShieldRetroS3";if(!store.containsAlias(alias)){javax.crypto.KeyGenerator gen=javax.crypto.KeyGenerator.getInstance("AES","AndroidKeyStore");gen.init(new android.security.keystore.KeyGenParameterSpec.Builder(alias,android.security.keystore.KeyProperties.PURPOSE_ENCRYPT|android.security.keystore.KeyProperties.PURPOSE_DECRYPT).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE).build());gen.generateKey();}return store.getKey(alias,null);}
 static String encrypt(String value)throws Exception{javax.crypto.Cipher c=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");c.init(javax.crypto.Cipher.ENCRYPT_MODE,key());return android.util.Base64.encodeToString(c.getIV(),android.util.Base64.NO_WRAP)+":"+android.util.Base64.encodeToString(c.doFinal(value.getBytes(StandardCharsets.UTF_8)),android.util.Base64.NO_WRAP);}
 static String decrypt(String value)throws Exception{String[] a=value.split(":",2);if(a.length!=2)throw new IOException("S3 credentials are not configured");javax.crypto.Cipher c=javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");c.init(javax.crypto.Cipher.DECRYPT_MODE,key(),new javax.crypto.spec.GCMParameterSpec(128,android.util.Base64.decode(a[0],android.util.Base64.NO_WRAP)));return new String(c.doFinal(android.util.Base64.decode(a[1],android.util.Base64.NO_WRAP)),StandardCharsets.UTF_8);}
 synchronized void setS3(String endpoint,String bucket,String region,String access,String secret,String prefix)throws Exception{S3Library config=new S3Library(endpoint,bucket,region,access,secret,prefix);config.testConnection();prefs().edit().putString("s3Endpoint",endpoint).putString("s3Bucket",bucket).putString("s3Region",region).putString("s3Access",access).putString("s3Secret",encrypt(secret)).putString("s3Prefix",prefix).putString("libraryBackend","s3").apply();}

 String tree(){return service.getSharedPreferences("settings",0).getString("libraryTree","");}
 synchronized void setTree(Uri uri){prefs().edit().putString("libraryTree",uri==null?"":uri.toString()).putString("libraryBackend",uri==null?"local":"folder").apply();}
 Uri root()throws IOException{String raw=tree();if(raw.isEmpty())throw new IOException("Select a library folder on the TV first");Uri t=Uri.parse(raw);return DocumentsContract.buildDocumentUriUsingTree(t,DocumentsContract.getTreeDocumentId(t));}
 static final String[] COL={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE};
 Map<String,Uri> children()throws IOException{
  Uri r=root(),t=Uri.parse(tree());Uri query=DocumentsContract.buildChildDocumentsUriUsingTree(t,DocumentsContract.getDocumentId(r));Map<String,Uri> out=new HashMap<>();
  try(Cursor c=service.getContentResolver().query(query,COL,null,null,null)){if(c==null)throw new IOException("Library folder unavailable");while(c.moveToNext())if(!DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2)))out.put(c.getString(1),DocumentsContract.buildDocumentUriUsingTree(t,c.getString(0)));}return out;
 }
 void mirror(File f,String name)throws Exception{
  if(backend().equals("local"))return;if(backend().equals("s3")){s3().put(f,name,true);return;}ContentResolver cr=service.getContentResolver();Uri dest=children().get(name);
  if(dest!=null)throw new IOException("File already exists in selected library folder: "+name);
  dest=DocumentsContract.createDocument(cr,root(),name.endsWith(".jpg")?"image/jpeg":"application/octet-stream",name);if(dest==null)throw new IOException("Cannot create file in selected library");
  boolean ok=false;try(InputStream in=new FileInputStream(f);OutputStream out=cr.openOutputStream(dest,"w")){if(out==null)throw new IOException("Cannot open library file");copy(in,out,MAX_GAME);ok=true;}finally{if(!ok)try{DocumentsContract.deleteDocument(cr,dest);}catch(Exception ignored){}}
 }
 static final String CONFIG_PREFIX="shieldretro-config-",BIOS_PREFIX="shieldretro-bios-";
 static final long MAX_CONFIG=4L*1024*1024,MAX_BIOS=256L*1024*1024;
 String biosObject(String name){return BIOS_PREFIX+android.util.Base64.encodeToString(name.getBytes(StandardCharsets.UTF_8),android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING)+".srbackup";}
 String biosName(String name){return new String(android.util.Base64.decode(name.substring(BIOS_PREFIX.length(),name.length()-9),android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING),StandardCharsets.UTF_8);}
 boolean configObject(String name){return name.matches("shieldretro-config-[0-9]{13}-[a-f0-9]{8}\\.json");}
 boolean allowedProfileKey(String group,String key){if(group.equals("controller_profiles"))return key.matches("profile_[0-9a-f-]{36}_[0-3]");if(group.equals("profiles")||group.equals("display"))return key.matches("profile_[0-9a-f-]{36}");if(group.equals("tv_ui"))return Arrays.asList("filter","game","core").contains(key);return group.equals("settings")&&Arrays.asList("quality","volume","remote").contains(key);}
 JSONObject portableConfig()throws Exception{
  JSONObject config=new JSONObject().put("schema",1),groups=new JSONObject();for(String group:new String[]{"profiles","controller_profiles","display","tv_ui","settings"}){
   JSONObject values=new JSONObject();Map<String,?> all=service.getSharedPreferences(group,0).getAll();for(String key:new TreeSet<>(all.keySet()))if(allowedProfileKey(group,key)){Object value=all.get(key);if(value instanceof String||value instanceof Integer||value instanceof Boolean)values.put(key,value);}groups.put(group,values);
  }return config.put("preferences",groups);
 }
 void restoreConfig(File file)throws Exception{
  ByteArrayOutputStream data=new ByteArrayOutputStream();try(InputStream in=new FileInputStream(file)){copy(in,data,MAX_CONFIG);}JSONObject config=new JSONObject(new String(data.toByteArray(),StandardCharsets.UTF_8));if(config.optInt("schema")!=1)throw new IOException("Unknown configuration backup version");JSONObject groups=config.getJSONObject("preferences");
  for(String group:new String[]{"profiles","controller_profiles","display","tv_ui","settings"}){JSONObject values=groups.optJSONObject(group);if(values==null)continue;SharedPreferences prefs=service.getSharedPreferences(group,0);SharedPreferences.Editor editor=prefs.edit();Iterator<String> it=values.keys();while(it.hasNext()){String k=it.next();if(!allowedProfileKey(group,k)||prefs.contains(k))continue;Object value=values.get(k);try{
   if(group.equals("settings")){if(k.equals("remote")&&value instanceof Boolean)editor.putBoolean(k,(Boolean)value);else if(value instanceof Integer&&k.equals("quality"))editor.putInt(k,Math.max(20,Math.min(95,(Integer)value)));else if(value instanceof Integer&&k.equals("volume"))editor.putInt(k,Math.max(0,Math.min(100,(Integer)value)));}
   else if(value instanceof String){String v=(String)value;if(v.length()>6000)continue;if(group.equals("profiles")){new JSONObject(v);}else if(group.equals("controller_profiles")){JSONArray array=new JSONArray(v);if(array.length()!=32)continue;boolean valid=true;for(int i=0;i<32;i++){int n=array.getInt(i);if(n<0||n>(i<16?16:511)){valid=false;break;}}if(!valid)continue;}else if(group.equals("display")&&!Arrays.asList("auto","square","4:3","core").contains(v))continue;else if(group.equals("tv_ui")&&v.length()>250)continue;editor.putString(k,v);}
  }catch(Exception ignored){}}editor.apply();}
  service.quality=prefs().getInt("quality",75);service.volume=prefs().getInt("volume",100);service.remoteEnabled=prefs().getBoolean("remote",true);
 }
 void fetchBacking(String name,File tmp,long limit,S3Library remote,Map<String,Uri> files)throws Exception{if(remote!=null)remote.get(name,tmp,limit);else try(InputStream in=service.getContentResolver().openInputStream(files.get(name));OutputStream out=new FileOutputStream(tmp)){if(in==null)throw new IOException("Cannot read document");if(copy(in,out,limit)==0)throw new IOException("Empty document");}}
 synchronized JSONObject sync()throws Exception{
  JSONArray added=new JSONArray(),errors=new JSONArray();if(!external())throw new IOException("Select storage on the TV first");boolean cloud=backend().equals("s3");S3Library remote=cloud?s3():null;Map<String,Uri> files=cloud?Collections.emptyMap():children();Set<String> names=cloud?remote.list():files.keySet();String latest=null;
  for(String name:names){if(configObject(name)){if(latest==null||name.compareTo(latest)>0)latest=name;continue;}boolean cover=name.matches("cover-[0-9a-f-]{36}\\.jpg"),biosFile=name.startsWith(BIOS_PREFIX)&&name.endsWith(".srbackup");boolean side=sidecar(name);if(!game(name)&&!cover&&!biosFile&&!side)continue;if(!biosFile&&(cover?removed().getBoolean(name.substring(6,name.length()-4),false):excluded(side?name.substring(0,name.length()-COVER_SUFFIX.length()):name)))continue;File tmp=null;try{File dest=service.safe(biosFile?service.bios:cover?service.covers:service.games,biosFile?biosName(name):cover?name.substring(6):name);if(dest.exists())continue;tmp=File.createTempFile("sync-",".part",dest.getParentFile());fetchBacking(name,tmp,biosFile?MAX_BIOS:(cover||side)?MAX_COVER:MAX_GAME,remote,files);if(!tmp.renameTo(dest))throw new IOException("Save failed");added.put(dest.getName());if(cover||side)service.coverRevision++;}catch(Exception e){errors.put(name+": "+e.getMessage());}finally{if(tmp!=null)tmp.delete();}}
  if(latest!=null){File tmp=File.createTempFile("config-",".part",service.getCacheDir());try{fetchBacking(latest,tmp,MAX_CONFIG,remote,files);restoreConfig(tmp);}catch(Exception e){errors.put("Configuration: "+e.getMessage());}finally{tmp.delete();}}
  return new JSONObject().put("added",added).put("errors",errors);
 }
 synchronized JSONObject backup()throws Exception{
  if(!external())throw new IOException("Select storage on the TV first");Set<String> existing=backend().equals("s3")?s3().list():children().keySet();JSONArray saved=new JSONArray(),errors=new JSONArray();
  for(File folder:new File[]{service.games,service.covers,service.bios})for(String name:service.list(folder)){if(folder==service.games&&excluded(sidecar(name)?name.substring(0,name.length()-COVER_SUFFIX.length()):name)||folder==service.covers&&name.endsWith(".jpg")&&removed().getBoolean(name.substring(0,name.length()-4),false))continue;String target=folder==service.covers?"cover-"+name:folder==service.bios?biosObject(name):name;if(existing.contains(target))continue;try{mirror(service.safe(folder,name),target);saved.put(target);}catch(Exception e){errors.put(target+": "+e.getMessage());}}
  File tmp=File.createTempFile("config-",".part",service.getCacheDir());try{byte[] bytes=portableConfig().toString().getBytes(StandardCharsets.UTF_8);if(bytes.length>MAX_CONFIG)throw new IOException("Configuration backup exceeds size limit");String hash=android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(bytes),android.util.Base64.NO_WRAP);String target=CONFIG_PREFIX+String.format(Locale.ROOT,"%013d",System.currentTimeMillis())+"-"+UUID.randomUUID().toString().substring(0,8)+".json";String previous=prefs().getString("backupConfigObject","");if(!hash.equals(prefs().getString("backupConfigHash",""))||!existing.contains(previous)){try(OutputStream out=new FileOutputStream(tmp)){out.write(bytes);}mirror(tmp,target);prefs().edit().putString("backupConfigHash",hash).putString("backupConfigObject",target).apply();saved.put("Settings and profiles");}}catch(Exception e){errors.put("Configuration: "+e.getMessage());}finally{tmp.delete();}
  return new JSONObject().put("added",saved).put("errors",errors);
 }
 synchronized JSONObject importUrl(String url,String requested,String cover,boolean keep)throws Exception{
  File dir=keep?service.games:temporary,download=File.createTempFile("download-",".part",dir);
  try{
   HttpURLConnection c=connect(url);String name;try{name=filename(c);String type=Objects.toString(c.getContentType(),"").toLowerCase(Locale.ROOT);if(type.contains("text/html"))throw new IOException("This is an HTML page; scan it and select a game link");try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(download)){if(copy(in,out,MAX_GAME)==0)throw new IOException("Empty download");}}finally{c.disconnect();}
   if(requested!=null&&!requested.trim().isEmpty()){name=basename(requested);if(!game(name)&&!archive(name))throw new IOException("Enter a supported game filename");}
   return importFile(download,name,cover,keep);
  }finally{download.delete();}
 }
 // DOS games need their directory structure, executable and data intact.
 static boolean dosArchive(File file,String name)throws IOException{
  boolean forced=name!=null&&name.toLowerCase(Locale.ROOT).endsWith(".dosz"),executable=false,unsafe=false;long expanded=0;int count=0;
  try(ZipFile z=new ZipFile(file)){Enumeration<? extends ZipEntry> it=z.entries();while(it.hasMoreElements()){ZipEntry e=it.nextElement();if(++count>10000)throw new IOException("Archive has too many entries");String path=e.getName().replace('\\','/'),lower=path.toLowerCase(Locale.ROOT);if(path.startsWith("/")||path.indexOf(':')>=0||Arrays.asList(path.split("/")).contains(".."))unsafe=true;if(e.isDirectory())continue;long size=e.getSize();if(size<0||size>MAX_GAME-expanded)throw new IOException("ZIP expanded size exceeds 1 GiB");expanded+=size;if(lower.matches(".*\\.(exe|com|bat)$"))executable=true;}}
  if((forced||executable)&&unsafe)throw new IOException("Unsafe DOS archive path");return forced||executable;
 }
 synchronized JSONObject importFile(File download,String name,String cover,boolean keep)throws Exception{
  File dir=keep?service.games:temporary;JSONArray imported=new JSONArray(),warnings=new JSONArray();
   boolean zipped=zip(download);if(zipped&&dosArchive(download,name)){String base=basename(name);if(base.isEmpty())throw new IOException("Enter a DOS archive filename");String saved=base.toLowerCase(Locale.ROOT).endsWith(".dosz")?base:base.replaceFirst("(?i)\\.zip$","")+".dosz";recordCommitWarning(warnings,commit(download,saved,keep));imported.put(saved);}
   else if(zipped){
    Map<String,File> stages=new LinkedHashMap<>();
    try{try(ZipFile z=new ZipFile(download)){Enumeration<? extends ZipEntry> it=z.entries();long expanded=0;int count=0;Set<String> names=new HashSet<>();while(it.hasMoreElements()){
     ZipEntry e=it.nextElement();if(++count>1000)throw new IOException("Archive has too many entries");String leaf=basename(e.getName());if(e.isDirectory()||!game(leaf))continue;if(!names.add(leaf.toLowerCase(Locale.ROOT))){warnings.put("Duplicate archive entry ignored: "+leaf);continue;}
     if(e.getSize()<0||e.getSize()>MAX_GAME-expanded)throw new IOException("ZIP expanded size exceeds limit");File stage=File.createTempFile("extract-",".part",dir);stages.put(leaf,stage);try(InputStream in=z.getInputStream(e);OutputStream out=new FileOutputStream(stage)){long size=copy(in,out,MAX_GAME-expanded);if(size==0)throw new IOException("Empty entry");expanded+=size;}
    }}for(Map.Entry<String,File> e:stages.entrySet()){try{recordCommitWarning(warnings,commit(e.getValue(),e.getKey(),keep));imported.put(e.getKey());}catch(Exception ex){warnings.put(e.getKey()+": "+ex.getMessage());}}}finally{for(File stage:stages.values())stage.delete();}

   }else{if(name!=null&&name.toLowerCase(Locale.ROOT).endsWith(".dosz"))throw new IOException("DOSZ must be a ZIP archive");if(!game(name))throw new IOException("Unknown game type; enter the correct filename extension");recordCommitWarning(warnings,commit(download,name,keep));imported.put(name);}
   if(imported.length()==0)throw new IOException("No new supported games found: "+warnings);JSONArray ordered=new JSONArray();for(int i=0;i<imported.length();i++)if(imported.getString(i).toLowerCase(Locale.ROOT).endsWith(".cue"))ordered.put(imported.getString(i));for(int i=0;i<imported.length();i++)if(!imported.getString(i).toLowerCase(Locale.ROOT).endsWith(".cue"))ordered.put(imported.getString(i));imported=ordered;
   if(cover!=null&&!cover.trim().isEmpty()&&keep){try{HttpURLConnection c2=connect(cover);ByteArrayOutputStream data=new ByteArrayOutputStream();try(InputStream in=c2.getInputStream()){copy(in,data,MAX_COVER);}finally{c2.disconnect();}for(int i=0;i<imported.length();i++)saveCover(imported.getString(i),data.toByteArray());}catch(Exception e){warnings.put("Cover: "+e.getMessage());}}
   return new JSONObject().put("games",imported).put("warnings",warnings);
 }
 static void recordCommitWarning(JSONArray warnings,String warning){if(warning!=null)warnings.put(warning);}
 synchronized String commit(File stage,String name,boolean keep)throws Exception{
  File dest=service.safe(keep?service.games:temporary,name);if(resolve(name).exists())throw new IOException("Game already exists");
  if(!stage.renameTo(dest))throw new IOException("Could not save game");removed().edit().remove(removedKey(name)).apply();
  if(keep&&external())try{mirror(dest,name);}catch(Exception e){String warning=name+": saved locally; backup failed: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());service.storageMessage=warning;return warning;}
  return null;
 }
 synchronized void saveCover(String game,byte[] data)throws Exception {saveCover(game,data,false);}
 synchronized void saveCover(String game,byte[] data,boolean onlyMissing)throws Exception {
  if(onlyMissing&&service.coverFile(game).isFile())return;
  BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,opts);
  if(opts.outWidth<1||opts.outHeight<1||opts.outWidth>8192||opts.outHeight>8192||!Arrays.asList("image/jpeg","image/png","image/webp").contains(opts.outMimeType))throw new IOException("Invalid cover image");
  opts.inJustDecodeBounds=false;opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1024)opts.inSampleSize*=2;
  Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,opts);if(b==null)throw new IOException("Invalid cover");File dest=service.sidecarCover(game),tmp=File.createTempFile("cover-",".part",dest.getParentFile());
  try{try(OutputStream out=new FileOutputStream(tmp)){if(!b.compress(Bitmap.CompressFormat.JPEG,85,out))throw new IOException("Cover encoding failed");}if(!tmp.renameTo(dest))throw new IOException("Cover save failed");service.coverRevision++;if(!temporary(game)&&external()){String name=dest.getName();if(backend().equals("s3")){s3().put(dest,name,false);return;}ContentResolver cr=service.getContentResolver();Uri existing=children().get(name);if(existing==null)mirror(dest,name);else try(InputStream in=new FileInputStream(dest);OutputStream out=cr.openOutputStream(existing,"wt")){if(out==null)throw new IOException("Cannot update remote cover");copy(in,out,MAX_COVER);}}}finally{b.recycle();tmp.delete();}
 }
}
