package net.shieldretro;

import java.io.*;
import java.util.*;
import org.json.*;

/** Shared library statistics and emulator information for Android and the web manager. */
final class SystemInfo {
 static final String[] SYSTEMS={"","ZX Spectrum","Commodore Amiga","Nintendo NES","Super Nintendo","Sega Mega Drive","Game Boy Advance","PlayStation","IBM PC / MS-DOS","Other"};
 static final String[] CORES={"","fuse","puae","nestopia","snes9x","genesis_plus_gx","mgba","pcsx_rearmed","dosbox_pure",""};
 static final String[] ENGINES={"All installed Libretro cores","Fuse","PUAE","Nestopia","Snes9x","Genesis Plus GX","mGBA","PCSX ReARMed / SwanStation","DOSBox Pure","Manual core selection"};
 static final String[] FORMATS={"All supported library formats","TAP, TZX, SNA, Z80, SZX","ADF, ADZ, LHA, HDF, IPF, DMS","NES, FDS, UNF, UNIF","SFC, SMC, FIG, SWC, BS","MD, GEN, SMD, BIN (detected Sega), SMS, GG","GBA, GB, GBC","CHD, PBP, ISO, IMG, CUE (with tracks)","DOSZ, EXE, COM, BAT, IMA, VHD","Unclassified formats, including ambiguous BIN files"};
 static final String[] NOTES={
  "Totals cover all library categories. Emulator binaries, BIOS, saves and unrelated files are not included.",
  "Models: 48K, 128K, +2, +2A and +3 can be selected per game. Keyboard and gamepad are supported. Tape loading and sound options are available through the game profile.",
  "Amiga computer emulation. Choose the appropriate machine profile and compatible Kickstart ROM where required. Keyboard and gamepad controls are supported.",
  "Nintendo NES and Famicom software. Famicom Disk System titles may require system firmware.",
  "Super Nintendo / Super Famicom. Use the gamepad and per-game display or compatibility settings.",
  "Mega Drive / Genesis, Master System and Game Gear. BIN files are recognized as Sega when the ROM header identifies them.",
  "Game Boy Advance, Game Boy and Game Boy Color. Gamepad controls; compatible BIOS can be configured where required.",
  "PlayStation games. Compatible BIOS and game profiles may be needed. CUE and BIN tracks must stay together; unclassified BIN tracks can appear under Other.",
  "MS-DOS programs. DOSZ archives preserve the game directory structure. Keyboard, mouse and gamepad controls; CPU and memory are configurable per game.",
  "No automatic emulator is assigned to these files. Choose a compatible installed core manually. Some PlayStation tracks may be listed here."
 };
 static int category(RetroService s,String game){String core=s.recommended(game);for(int i=1;i<CORES.length-1;i++)if(CORES[i].equals(core))return i;return SYSTEMS.length-1;}
 static String bytes(long value){String[] units={"B","KiB","MiB","GiB","TiB","PiB"};double n=value;int i=0;while(n>=1024&&i<units.length-1){n/=1024;i++;}return i==0?value+" B":String.format(Locale.US,"%.1f %s",n,units[i]);}
 static JSONObject get(RetroService s,String system)throws Exception{
  int index=Arrays.asList(SYSTEMS).indexOf(system==null?"":system);if(index<0)throw new IOException("Unknown system");
  String title=index==0?"All systems":SYSTEMS[index];long rom=0,art=0,session=0,largest=0;int count=0,withCover=0,temporaryCount=0;String largestName="";
  Set<String> legacyCounted=new HashSet<>();
  // Measure actual files in the local library, including both permanent and session copies.
  for(String name:s.library.games()){
   if(index!=0&&category(s,name)!=index)continue;
   File game=s.library.resolve(name);if(!game.isFile())continue;count++;
   boolean hasArt=false;
   for(File dir:new File[]{s.games,s.library.temporary}){
    File local=s.safe(dir,name);if(local.isFile()){long length=local.length();rom+=length;if(dir==s.library.temporary)session+=length;if(length>largest){largest=length;largestName=name;}}
    File cover=s.safe(dir,name+LibraryImport.COVER_SUFFIX);if(cover.isFile()){long length=cover.length();art+=length;hasArt=true;if(dir==s.library.temporary)session+=length;}
   }
   if(s.library.temporary(name))temporaryCount++;
   File old=s.legacyCover(name);if(old.isFile()){hasArt=true;if(legacyCounted.add(old.getPath()))art+=old.length();}
   if(hasArt)withCover++;
  }
  JSONArray installed=new JSONArray();ArrayList<String> coreNames=new ArrayList<>();for(String core:s.availableCores()){
   if(index==0||index==SYSTEMS.length-1||core.contains(CORES[index]+"_libretro")||index==7&&core.contains("swanstation_libretro")){
    installed.put(core);coreNames.add(core.replace("_libretro_android.so","").replace("_libretro.so",""));
   }
  }
  long free=s.games.getUsableSpace(),capacity=s.games.getTotalSpace();String backend=s.library.backend();String storage=backend.equals("s3")?"S3-compatible bucket":backend.equals("folder")?"External folder":"Local only";
  StringBuilder summary=new StringBuilder("EMULATOR\n").append(ENGINES[index]).append("\nInstalled: ").append(coreNames.isEmpty()?"No matching core installed":String.join(", ",coreNames)).append("\n\nSupported files\n").append(FORMATS[index]).append("\n\n").append(NOTES[index]);
  summary.append("\n\nLOCAL LIBRARY\n").append("Games / files: ").append(count).append("\nWith covers: ").append(withCover).append(" / ").append(count).append("\nGame files: ").append(bytes(rom)).append("\nCover images: ").append(bytes(art)).append("\nTotal occupied: ").append(bytes(rom+art)).append("\nTemporary files: ").append(bytes(session)).append(" (").append(temporaryCount).append(" session-only games)");
  if(!largestName.isEmpty())summary.append("\nLargest game file: ").append(largestName).append(" · ").append(bytes(largest));
  summary.append("\n\nDEVICE STORAGE\nAvailable: ").append(bytes(free)).append(" / ").append(bytes(capacity)).append("\nBackup: ").append(storage).append("\n\nSizes refer to local library files and matching covers, not bucket usage. Multi-file games may count as multiple entries.");
  return new JSONObject().put("system",title).put("engine",ENGINES[index]).put("installedCores",installed).put("formats",FORMATS[index]).put("games",count).put("withCovers",withCover).put("gameBytes",rom).put("coverBytes",art).put("totalBytes",rom+art).put("temporaryBytes",session).put("availableBytes",free).put("capacityBytes",capacity).put("backup",storage).put("summary",summary.toString());
 }
 private SystemInfo(){}
}
