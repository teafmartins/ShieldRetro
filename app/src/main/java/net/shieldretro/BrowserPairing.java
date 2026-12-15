package net.shieldretro;

import android.os.SystemClock;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONObject;

/** Short-lived, one-time pairing capability; only a local TV confirmation authorizes it. */
final class BrowserPairing {
 static final long TTL_MS=120000;
 static final class Pending {
  final String id,code,ip; final long expires; boolean approved;
  Pending(String id,String code,String ip,long expires){this.id=id;this.code=code;this.ip=ip;this.expires=expires;}
 }
 private final SecureRandom random=new SecureRandom(); private Pending pending; private long lastStart=-10000;
 private long now(){return SystemClock.elapsedRealtime();}
 private void expire(){if(pending!=null&&now()>=pending.expires)pending=null;}
 synchronized JSONObject start(String ip)throws Exception{
  expire();if(pending!=null)throw new IOException("A browser pairing request is already active. Confirm or reject it on the TV.");
  long time=now();if(time-lastStart<3000)throw new IOException("Wait a few seconds before requesting pairing again.");lastStart=time;
  pending=new Pending(UUID.randomUUID().toString()+UUID.randomUUID().toString(),String.format(Locale.ROOT,"%06d",random.nextInt(1000000)),ip,time+TTL_MS);
  return new JSONObject().put("id",pending.id).put("code",pending.code).put("expiresIn",TTL_MS/1000);
 }
 synchronized Pending awaiting(){expire();return pending!=null&&!pending.approved?pending:null;}
 synchronized boolean approve(String id){expire();if(pending==null||pending.approved||!pending.id.equals(id))return false;pending.approved=true;return true;}
 synchronized boolean reject(String id){expire();if(pending==null||!pending.id.equals(id))return false;pending=null;return true;}
 synchronized JSONObject status(String id,String ip,String token)throws Exception{
  expire();if(pending==null||!pending.id.equals(id)||!pending.ip.equals(ip))return new JSONObject().put("state","expired");
  if(!pending.approved)return new JSONObject().put("state","waiting");
  pending=null;return new JSONObject().put("state","approved").put("token",token);
 }
 synchronized JSONObject cancel(String id,String ip)throws Exception{expire();if(pending!=null&&pending.id.equals(id)&&pending.ip.equals(ip))pending=null;return new JSONObject().put("ok",true);}
}
