package net.shieldretro;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.text.SimpleDateFormat;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;

/** Path-style S3-compatible HTTPS storage. Credentials are only entered on the TV. */
final class S3Library {
 final String endpoint,bucket,region,access,secret,prefix;
 final boolean backblaze;
 S3Library(String endpoint,String bucket,String region,String access,String secret,String prefix)throws Exception{
  URL url=LibraryImport.checked(endpoint);if(!url.getProtocol().equals("https")||url.getQuery()!=null||url.getRef()!=null||!(url.getPath().isEmpty()||url.getPath().equals("/")))throw new IOException("S3 endpoint must be HTTPS with no path");
  // Preserve case for S3-compatible providers that accept uppercase bucket names.
  if(!bucket.matches("[A-Za-z0-9][A-Za-z0-9.-]{1,61}[A-Za-z0-9]"))throw new IOException("Invalid bucket name: use 3-63 letters, digits, dots or hyphens, starting and ending with a letter or digit");
  if(!region.matches("[a-z0-9-]{1,64}"))throw new IOException("Invalid S3 region: use lowercase letters, digits and hyphens");
  if(access.isEmpty())throw new IOException("S3 access key is required");
  if(secret.isEmpty())throw new IOException("S3 secret key is required");
  this.endpoint=url.getProtocol()+"://"+url.getAuthority();this.backblaze=url.getHost().toLowerCase(Locale.ROOT).matches("s3\\.[a-z0-9-]+\\.backblazeb2\\.com");this.bucket=bucket;this.region=region;this.access=access;this.secret=secret;this.prefix=prefix.replaceAll("^/+|/+$","");if(this.prefix.contains(".."))throw new IOException("Invalid prefix");
 }
 static String enc(String s){StringBuilder b=new StringBuilder();for(byte v:s.getBytes(StandardCharsets.UTF_8)){int n=v&255;if(n>='a'&&n<='z'||n>='A'&&n<='Z'||n>='0'&&n<='9'||n=='-'||n=='_'||n=='.'||n=='~')b.append((char)n);else b.append(String.format(Locale.ROOT,"%%%02X",n));}return b.toString();}
 static String path(String s){StringBuilder b=new StringBuilder();for(String p:s.split("/",-1)){if(b.length()>0)b.append('/');b.append(enc(p));}return b.toString();}
 String key(String name){return prefix.isEmpty()?name:prefix+"/"+name;}
 static byte[] hash(byte[] data)throws Exception{return MessageDigest.getInstance("SHA-256").digest(data);}
 static String hex(byte[] data){StringBuilder b=new StringBuilder();for(byte x:data)b.append(String.format(Locale.ROOT,"%02x",x&255));return b.toString();}
 static byte[] sign(byte[] k,String s)throws Exception{Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(k,"HmacSHA256"));return m.doFinal(s.getBytes(StandardCharsets.UTF_8));}
 static final class S3HttpException extends IOException {
  final int status;
  S3HttpException(int status,String method,String code){super("S3 HTTP "+status+" ("+method+(code.isEmpty()?"":": "+code)+(status==412?"; object already exists":"")+")");this.status=status;}
 }
 static String errorCode(HttpURLConnection c){
  try(InputStream in=c.getErrorStream()){if(in==null)return "";ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buffer=new byte[1024];int n,remaining=8192;while(remaining>0&&(n=in.read(buffer,0,Math.min(buffer.length,remaining)))!=-1){data.write(buffer,0,n);remaining-=n;}String body=new String(data.toByteArray(),StandardCharsets.UTF_8);java.util.regex.Matcher m=java.util.regex.Pattern.compile("<Code>\\s*([A-Za-z0-9._-]{1,80})\\s*</Code>").matcher(body);return m.find()?m.group(1):"";}catch(Exception ignored){return "";}
 }
 static String fileHash(File f)throws Exception{MessageDigest md=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}return hex(md.digest());}
 HttpURLConnection request(String method,String object,Map<String,String> params,File file,boolean noOverwrite)throws Exception{
  String uri="/"+enc(bucket)+(object==null?"":"/"+path(key(object)));TreeMap<String,String> q=new TreeMap<>();for(Map.Entry<String,String> e:params.entrySet())q.put(enc(e.getKey()),enc(e.getValue()));StringJoiner query=new StringJoiner("&");for(Map.Entry<String,String> e:q.entrySet())query.add(e.getKey()+"="+e.getValue());String qs=query.toString();URL url=LibraryImport.checked(endpoint+uri+(qs.isEmpty()?"":"?"+qs));
  SimpleDateFormat fmt=new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'",Locale.US);fmt.setTimeZone(TimeZone.getTimeZone("UTC"));String stamp=fmt.format(new Date()),day=stamp.substring(0,8),scope=day+"/"+region+"/s3/aws4_request",payload=file==null?hex(hash(new byte[0])):fileHash(file);
  String host=url.getAuthority().toLowerCase(Locale.ROOT);String headers="host:"+host+"\n"+(noOverwrite?"if-none-match:*\n":"")+"x-amz-content-sha256:"+payload+"\nx-amz-date:"+stamp+"\n";String signed="host;"+(noOverwrite?"if-none-match;":"")+"x-amz-content-sha256;x-amz-date";
  String canonical=method+"\n"+uri+"\n"+qs+"\n"+headers+"\n"+signed+"\n"+payload;
  String toSign="AWS4-HMAC-SHA256\n"+stamp+"\n"+scope+"\n"+hex(hash(canonical.getBytes(StandardCharsets.UTF_8)));
  byte[] k=sign(sign(sign(sign(("AWS4"+secret).getBytes(StandardCharsets.UTF_8),day),region),"s3"),"aws4_request");String auth="AWS4-HMAC-SHA256 Credential="+access+"/"+scope+", SignedHeaders="+signed+", Signature="+hex(sign(k,toSign));
  HttpURLConnection c=(HttpURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(30000);c.setRequestMethod(method);c.setRequestProperty("x-amz-content-sha256",payload);c.setRequestProperty("x-amz-date",stamp);c.setRequestProperty("Authorization",auth);if(noOverwrite)c.setRequestProperty("If-None-Match","*");
  try{if(file!=null){c.setDoOutput(true);c.setFixedLengthStreamingMode(file.length());try(InputStream in=new FileInputStream(file);OutputStream out=c.getOutputStream()){LibraryImport.copy(in,out,LibraryImport.MAX_GAME);}}int status=c.getResponseCode();if(status<200||status>=300){String code=errorCode(c);throw new S3HttpException(status,method,code);}return c;}catch(Exception e){c.disconnect();throw e;}
 }
 /** Backblaze does not implement conditional PUT. Check the exact key first,
  * and fail closed for any response other than a confirmed 404.
  * This is not atomic across independent clients; B2 retains object versions. */
 HttpURLConnection putRequest(File f,String name,boolean noOverwrite)throws Exception{
  if(noOverwrite&&backblaze){
   boolean absent=false;
   try{HttpURLConnection head=request("HEAD",name,Collections.emptyMap(),null,false);head.disconnect();}
   catch(S3HttpException e){if(e.status!=404)throw e;absent=true;}
   if(!absent)throw new IOException("S3 object already exists: "+key(name));
   return request("PUT",name,Collections.emptyMap(),f,false);
  }
  return request("PUT",name,Collections.emptyMap(),f,noOverwrite);
 }
 void put(File f,String name,boolean noOverwrite)throws Exception{HttpURLConnection c=putRequest(f,name,noOverwrite);c.disconnect();}
 void delete(String name)throws Exception{HttpURLConnection c=request("DELETE",name,Collections.emptyMap(),null,false);c.disconnect();}
 void get(String name,File dest,long limit)throws Exception{HttpURLConnection c=request("GET",name,Collections.emptyMap(),null,false);try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(dest)){if(LibraryImport.copy(in,out,limit)==0)throw new IOException("Empty object");}finally{c.disconnect();}}
 void testConnection()throws Exception{
  Map<String,String> p=new HashMap<>();p.put("list-type","2");p.put("max-keys","1");p.put("prefix",prefix.isEmpty()?"":prefix+"/");p.put("delimiter","/");
  HttpURLConnection c=request("GET",null,p,null,false);try(InputStream in=c.getInputStream()){XmlPullParser x=Xml.newPullParser();x.setInput(in,"UTF-8");if(x.nextTag()!=XmlPullParser.START_TAG||!"ListBucketResult".equals(x.getName()))throw new IOException("Unexpected S3 listing response");}finally{c.disconnect();}
 }
 /** Explicit, user-requested probe; only its own random object is removed. */
 String testBucket(File cache)throws Exception{
  testConnection();
  String name="shieldretro-test-"+UUID.randomUUID()+".txt";
  byte[] expected=("ShieldRetro S3 test "+UUID.randomUUID()).getBytes(StandardCharsets.UTF_8);
  File upload=File.createTempFile("s3test-",".part",cache),download=null;
  boolean uploaded=false;String version=null,readError=null,cleanupError=null;
  try{
   try(OutputStream out=new FileOutputStream(upload)){out.write(expected);}
   try{
    HttpURLConnection c=putRequest(upload,name,true);
    try{uploaded=true;version=c.getHeaderField("x-amz-version-id");}finally{c.disconnect();}
   }catch(Exception e){throw new IOException("Listing OK; write test failed: "+testError(e)+". If the connection was interrupted, check for "+name,e);}
   try{
    download=File.createTempFile("s3test-",".part",cache);get(name,download,1024);
    ByteArrayOutputStream data=new ByteArrayOutputStream();try(InputStream in=new FileInputStream(download)){LibraryImport.copy(in,data,1024);}
    if(!Arrays.equals(expected,data.toByteArray()))throw new IOException("Downloaded data differs from uploaded data");
   }catch(Exception e){readError=testError(e);}
  }finally{
   if(uploaded)try{Map<String,String> p=new HashMap<>();if(version!=null&&!version.isEmpty())p.put("versionId",version);HttpURLConnection c=request("DELETE",name,p,null,false);c.disconnect();}catch(Exception e){cleanupError=testError(e);}
   upload.delete();if(download!=null)download.delete();
  }
  String result="Listing OK · Write OK · "+(readError==null?"Read OK":"Read FAILED: "+readError);
  if(backblaze)result+="\nBackblaze compatibility mode: HEAD before PUT.";
  result+="\n"+(cleanupError==null?"Test object cleaned up.":"Cleanup failed: "+cleanupError+"\nRemove only this test object if necessary: "+key(name));
  return result;
 }
 static String testError(Exception e){return e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();}
 Set<String> list()throws Exception{
  Set<String> result=new LinkedHashSet<>();String continuation="",base=prefix.isEmpty()?"":prefix+"/";
  for(int page=0;page<20;page++){Map<String,String> p=new HashMap<>();p.put("list-type","2");p.put("prefix",base);p.put("delimiter","/");if(!continuation.isEmpty())p.put("continuation-token",continuation);
   HttpURLConnection c=request("GET",null,p,null,false);String next="";boolean truncated=false;try(InputStream in=c.getInputStream()){ByteArrayOutputStream data=new ByteArrayOutputStream();LibraryImport.copy(in,data,LibraryImport.MAX_PAGE);XmlPullParser x=Xml.newPullParser();x.setInput(new ByteArrayInputStream(data.toByteArray()),"UTF-8");for(int ev=x.getEventType();ev!=XmlPullParser.END_DOCUMENT;ev=x.next()){if(ev==XmlPullParser.START_TAG){String tag=x.getName();if(tag.equals("Key")){String key=x.nextText();if(key.startsWith(base)){String name=key.substring(base.length());if(!name.contains("/")&&!name.isEmpty())result.add(name);}}else if(tag.equals("NextContinuationToken"))next=x.nextText();else if(tag.equals("IsTruncated"))truncated="true".equals(x.nextText());}}}finally{c.disconnect();}
   if(!truncated)return result;if(next.isEmpty()||next.equals(continuation))throw new IOException("Invalid S3 pagination");continuation=next;
  }throw new IOException("S3 library exceeds 20 listing pages");
 }
}
