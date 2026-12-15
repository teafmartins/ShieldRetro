#include <jni.h>
#include <dlfcn.h>
#include <cstdint>
#include <vector>
#include <string>
#include <fstream>
#include <iterator>
#include <algorithm>
#include <map>
#include <android/log.h>
#include <cstdarg>
#include <mutex>
#include <cstdio>
#include <cmath>
static std::map<std::string,std::string> options,requestedOptions,optionDefinitions;
static std::mutex diagnosticMutex; static std::string diagnosticText,definitionsSnapshot;
static void record(const std::string& line){std::lock_guard<std::mutex> lock(diagnosticMutex);diagnosticText+=line+'\n';if(diagnosticText.size()>24000)diagnosticText.erase(0,diagnosticText.size()-24000);}
static void publishOptions(){std::lock_guard<std::mutex> lock(diagnosticMutex);definitionsSnapshot.clear();for(const auto& item:optionDefinitions){definitionsSnapshot+=item.first+'\t'+item.second+'\n';}}
struct Var {const char* key;const char* value;};
struct Game {const char* path; const void* data; size_t size; const char* meta;};
struct Info {const char* name; const char* version; const char* extensions; bool fullpath; bool block_extract;};
struct Geometry {unsigned w,h,mw,mh; float aspect;};
struct AV {Geometry geometry; struct {double fps,rate;} timing;};
using Env=bool(*)(unsigned,void*); using Video=void(*)(const void*,unsigned,unsigned,size_t); using Audio=void(*)(int16_t,int16_t); using Batch=size_t(*)(const int16_t*,size_t); using Poll=void(*)(); using Input=int16_t(*)(unsigned,unsigned,unsigned,unsigned);
static void* lib=nullptr; static bool initialized=false,loaded=false; static std::string systemDir,saveDir,gamePath,corePath; static std::vector<uint8_t> rom; static std::vector<int32_t> pixels; static std::vector<int16_t> pcm; static unsigned width=0,height=0,format=0; static int masks[4]={}; static bool keys[512]={}; using KeyboardEvent=void(*)(bool,unsigned,uint32_t,uint16_t); static KeyboardEvent keyboardEvent=nullptr; static double fps=60,rate=44100; static double displayAspect=0;
static void setGeometry(const Geometry& g){displayAspect=std::isfinite(g.aspect)&&g.aspect>=0.5f&&g.aspect<=3.0f?g.aspect:0;}
template<class T> T sym(const char* n){return reinterpret_cast<T>(dlsym(lib,n));}
// Libretro logging must remain available throughout core initialization and shutdown.
static void coreLog(int level,const char* fmt,...){
 if(!fmt)return;
 int priorities[]={ANDROID_LOG_DEBUG,ANDROID_LOG_INFO,ANDROID_LOG_WARN,ANDROID_LOG_ERROR};
 char buffer[2048];va_list copy;va_start(copy,fmt);vsnprintf(buffer,sizeof(buffer),fmt,copy);va_end(copy);record(buffer);va_list args;va_start(args,fmt);__android_log_vprint(priorities[level>=0&&level<4?level:3],"ShieldRetroCore",fmt,args);va_end(args);
}
static bool env(unsigned cmd,void* d){
 if(!d)return false;
 switch(cmd){case 37:setGeometry(*static_cast<const Geometry*>(d));return true; case 27:{struct LogCallback{void(*log)(int,const char*,...);};static_cast<LogCallback*>(d)->log=coreLog;return true;}
 case 30:*static_cast<const char**>(d)=systemDir.c_str();return true;
 case 2:*static_cast<bool*>(d)=false;return true;
 case 39:*static_cast<unsigned*>(d)=0;return true;
 case 24:*static_cast<uint64_t*>(d)=(1ULL<<1)|(1ULL<<3);return true;case 12:{struct KeyboardCallback{KeyboardEvent callback;};keyboardEvent=static_cast<KeyboardCallback*>(d)->callback;return true;}case 3: *static_cast<bool*>(d)=true;return true;case 9:*static_cast<const char**>(d)=systemDir.c_str();return true;case 10:{auto f=*static_cast<unsigned*>(d);if(f>2)return false;format=f;return true;}case 19:*static_cast<const char**>(d)=corePath.c_str();return true;case 31:*static_cast<const char**>(d)=saveDir.c_str();return true;case 17:*static_cast<bool*>(d)=false;return true;case 15:{auto v=static_cast<Var*>(d);auto it=options.find(v->key);v->value=it==options.end()?nullptr:it->second.c_str();return it!=options.end();}case 16:{auto v=static_cast<const Var*>(d);for(;v&&v->key&&v->value;v++){std::string def(v->value);auto pos=def.find("; ");if(pos!=std::string::npos){def=def.substr(pos+2);optionDefinitions[v->key]=std::string(v->value);auto wanted=requestedOptions.find(v->key);std::string chosen=def.substr(0,def.find("|"));if(wanted!=requestedOptions.end()){std::string choices="|"+def+"|";if(choices.find("|"+wanted->second+"|")!=std::string::npos)chosen=wanted->second;else record("Unsupported option value: "+wanted->first+"="+wanted->second);}options[v->key]=chosen;}}publishOptions();return true;}case 52:*static_cast<unsigned*>(d)=0;return true;case 8:return true;default:return false;}}
static void video(const void* data,unsigned w,unsigned h,size_t pitch){if(!data||data==(void*)-1||w>2048||h>2048)return;width=w;height=h;pixels.resize(w*h);for(unsigned y=0;y<h;y++){auto row=(const uint8_t*)data+y*pitch;for(unsigned x=0;x<w;x++){uint32_t r,g,b;if(format==1){uint32_t v;__builtin_memcpy(&v,row+x*4,4);r=v>>16&255;g=v>>8&255;b=v&255;}else{uint16_t v;__builtin_memcpy(&v,row+x*2,2);r=(v>>(format==2?11:10)&31)*255/31;g=(v>>5&(format==2?63:31))*255/(format==2?63:31);b=(v&31)*255/31;}pixels[y*w+x]=0xff000000|(r<<16)|(g<<8)|b;}}}
static void audio(int16_t l,int16_t r){if(pcm.size()<192000){pcm.push_back(l);pcm.push_back(r);}} static size_t batch(const int16_t* p,size_t n){if(n<96000 && pcm.size()+n*2<192000)pcm.insert(pcm.end(),p,p+n*2);return n;} static void poll(){} static int16_t input(unsigned p,unsigned dev,unsigned idx,unsigned id){if((dev&255)==1&&p<4&&id<16)return (masks[p]>>id)&1;if((dev&255)==3&&id<512)return keys[id];return 0;}
static void closeCore(){if(lib){if(loaded)sym<void(*)()>("retro_unload_game")();if(initialized)sym<void(*)()>("retro_deinit")();dlclose(lib);}lib=nullptr;loaded=initialized=false;pixels.clear();pcm.clear();width=height=0;format=0;displayAspect=0;rom.clear();options.clear();requestedOptions.clear();optionDefinitions.clear();keyboardEvent=nullptr;std::fill(std::begin(keys),std::end(keys),false);}
static std::string str(JNIEnv* e,jstring s){auto p=e->GetStringUTFChars(s,nullptr);std::string r(p);e->ReleaseStringUTFChars(s,p);return r;}
#define JNI_METHOD(n) Java_net_shieldretro_Engine_##n
extern "C" JNIEXPORT jstring JNICALL JNI_METHOD(open)(JNIEnv* e,jclass,jstring core,jstring game,jstring bios,jstring saves,jobjectArray overrides){closeCore();{std::lock_guard<std::mutex> lock(diagnosticMutex);diagnosticText.clear();definitionsSnapshot.clear();}if(overrides){for(jsize i=0;i+1<e->GetArrayLength(overrides);i+=2){auto k=(jstring)e->GetObjectArrayElement(overrides,i);auto v=(jstring)e->GetObjectArrayElement(overrides,i+1);if(k&&v)requestedOptions[str(e,k)]=str(e,v);if(k)e->DeleteLocalRef(k);if(v)e->DeleteLocalRef(v);}}corePath=str(e,core);gamePath=str(e,game);systemDir=str(e,bios);saveDir=str(e,saves);lib=dlopen(corePath.c_str(),RTLD_NOW|RTLD_LOCAL);if(!lib)return e->NewStringUTF(dlerror());const char* required[]={"retro_init","retro_deinit","retro_api_version","retro_get_system_info","retro_get_system_av_info","retro_set_environment","retro_set_video_refresh","retro_set_audio_sample","retro_set_audio_sample_batch","retro_set_input_poll","retro_set_input_state","retro_load_game","retro_unload_game","retro_run","retro_set_controller_port_device"};for(auto s:required)if(!dlsym(lib,s)){closeCore();return e->NewStringUTF("Missing core symbol");}if(sym<unsigned(*)()>("retro_api_version")()!=1){closeCore();return e->NewStringUTF("Unsupported API");}sym<void(*)(Env)>("retro_set_environment")(env);sym<void(*)(Video)>("retro_set_video_refresh")(video);sym<void(*)(Audio)>("retro_set_audio_sample")(audio);sym<void(*)(Batch)>("retro_set_audio_sample_batch")(batch);sym<void(*)(Poll)>("retro_set_input_poll")(poll);sym<void(*)(Input)>("retro_set_input_state")(input);__android_log_print(ANDROID_LOG_INFO,"ShieldRetroCore","Initializing core: %s",corePath.c_str());sym<void(*)()>("retro_init")();initialized=true;__android_log_print(ANDROID_LOG_INFO,"ShieldRetroCore","Core initialized");Info info{};sym<void(*)(Info*)>("retro_get_system_info")(&info);if(!info.fullpath){std::ifstream f(gamePath,std::ios::binary|std::ios::ate);std::streamoff bytes=f.tellg();if(!f||bytes<=0||bytes>std::streamoff(256LL*1024*1024)){closeCore();return e->NewStringUTF("This core needs an in-memory ROM of no more than 256 MiB");}f.seekg(0);rom.assign(std::istreambuf_iterator<char>(f),{});}Game g{gamePath.c_str(),rom.empty()?nullptr:rom.data(),rom.size(),nullptr};__android_log_print(ANDROID_LOG_INFO,"ShieldRetroCore","Loading game: %s",gamePath.c_str());loaded=sym<bool(*)(const Game*)>("retro_load_game")(&g);if(!loaded){closeCore();return e->NewStringUTF("Core rejected game; check BIOS and format");}AV av{};sym<void(*)(AV*)>("retro_get_system_av_info")(&av);setGeometry(av.geometry);fps=av.timing.fps>1?av.timing.fps:60;rate=av.timing.rate>1000?av.timing.rate:44100;for(unsigned i=0;i<4;i++)sym<void(*)(unsigned,unsigned)>("retro_set_controller_port_device")(i,1);return nullptr;}
extern "C" JNIEXPORT jintArray JNICALL JNI_METHOD(step)(JNIEnv* e,jclass,jintArray m,jbooleanArray k){e->GetIntArrayRegion(m,0,4,masks);jboolean b[512];e->GetBooleanArrayRegion(k,0,512,b);bool previousKeys[512];std::copy(std::begin(keys),std::end(keys),previousKeys);for(unsigned i=0;i<512;i++)keys[i]=b[i];for(unsigned i=0;i<512;i++){if(previousKeys[i]!=keys[i]&&keyboardEvent){uint16_t mods=(keys[303]||keys[304]?1:0)|(keys[305]||keys[306]?2:0)|(keys[307]||keys[308]?4:0);uint32_t ch=i>=32&&i<=126?i:0;if((mods&1)&&ch>='a'&&ch<='z')ch-=32;keyboardEvent(keys[i],i,keys[i]?ch:0,mods);}}if(loaded)sym<void(*)()>("retro_run")();if(pixels.empty())return nullptr;auto a=e->NewIntArray(pixels.size()+2);jint wh[]={jint(width),jint(height)};e->SetIntArrayRegion(a,0,2,wh);e->SetIntArrayRegion(a,2,pixels.size(),pixels.data());return a;}
extern "C" JNIEXPORT jshortArray JNICALL JNI_METHOD(audio)(JNIEnv* e,jclass){auto a=e->NewShortArray(pcm.size());e->SetShortArrayRegion(a,0,pcm.size(),pcm.data());pcm.clear();return a;}
extern "C" JNIEXPORT jdouble JNICALL JNI_METHOD(aspect)(JNIEnv*,jclass){return displayAspect;}
extern "C" JNIEXPORT jdouble JNICALL JNI_METHOD(fps)(JNIEnv*,jclass){return fps;}
extern "C" JNIEXPORT jint JNICALL JNI_METHOD(rate)(JNIEnv*,jclass){return rate;}
extern "C" JNIEXPORT void JNICALL JNI_METHOD(close)(JNIEnv*,jclass){closeCore();}

extern "C" JNIEXPORT jstring JNICALL JNI_METHOD(diagnostics)(JNIEnv* e,jclass){std::lock_guard<std::mutex> lock(diagnosticMutex);std::string safe=diagnosticText;for(char& c:safe)if((unsigned char)c>=128)c='?';return e->NewStringUTF(safe.c_str());}
extern "C" JNIEXPORT jstring JNICALL JNI_METHOD(optionDefinitions)(JNIEnv* e,jclass){std::lock_guard<std::mutex> lock(diagnosticMutex);std::string safe=definitionsSnapshot;for(char& c:safe)if((unsigned char)c>=128)c='?';return e->NewStringUTF(safe.c_str());}
