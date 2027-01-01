#include <jni.h>
#include <string.h>
#include <stdio.h>
#include "rime_api.h"
// Only the single engine worker calls this API. Keep Java text in ordinary UTF-8.
static RimeApi *api;
static RimeSessionId sid;
static int running;
static int configured;
static int nine;
static const char *modules[]={"default","lua",NULL};
#define FN(n) Java_org_qingyu_ime_Rime_##n
static void put(JNIEnv *e,jobjectArray a,int i,const char *s) {
    if (!s) return;
    jsize n=(jsize)strlen(s);
    jbyteArray bytes=(*e)->NewByteArray(e,n);
    if (!bytes) return;
    (*e)->SetByteArrayRegion(e,bytes,0,n,(const jbyte*)s);
    (*e)->SetObjectArrayElement(e,a,i,bytes);
    (*e)->DeleteLocalRef(e,bytes);
}
JNIEXPORT void JNICALL FN(close)(JNIEnv *e,jobject thiz){
    if (sid) api->destroy_session(sid);
    sid=0;
    if(running) api->finalize();
    running=0;
}
JNIEXPORT jboolean JNICALL FN(open)(JNIEnv *e,jobject thiz,jstring src,jstring data,jboolean deploy){
    if (running) FN(close)(e,thiz);
    api=rime_get_api();
    RIME_STRUCT(RimeTraits,t);
    t.shared_data_dir=(*e)->GetStringUTFChars(e,src,NULL);
    t.user_data_dir=(*e)->GetStringUTFChars(e,data,NULL);
    t.app_name="rime.qingyu"; t.modules=modules; t.min_log_level=3; t.log_dir="";
    if(!configured){api->setup(&t);configured=1;}
    api->initialize(&t);
    running=1;
    (*e)->ReleaseStringUTFChars(e,src,t.shared_data_dir);
    (*e)->ReleaseStringUTFChars(e,data,t.user_data_dir);
    if(!api->find_module("lua"))return JNI_FALSE;
    if(deploy){api->start_maintenance(True);api->join_maintenance_thread();}
    return JNI_TRUE;
}
JNIEXPORT jboolean JNICALL FN(reset)(JNIEnv *e,jobject thiz,jboolean active,jboolean t9){
    if(sid)api->destroy_session(sid);
    sid=0;
    if(!active||!running)return JNI_FALSE;
    sid=api->create_session();
    nine=t9;
    if(!sid||!api->select_schema(sid,nine?"t9":"rime_ice"))return JNI_FALSE;
    api->set_option(sid,"ascii_mode",False);
    return JNI_TRUE;
}
// Restrict a numeric spelling to a specific reading without committing it.
JNIEXPORT jboolean JNICALL FN(refine)(JNIEnv *e,jobject thiz,jstring text){
    if(!sid || !nine || !text || !RIME_API_AVAILABLE(api,set_input))return JNI_FALSE;
    const char *raw=(*e)->GetStringUTFChars(e,text,NULL);
    if(!raw)return JNI_FALSE;
    Bool ok=api->set_input(sid,raw);
    if(ok)api->set_caret_pos(sid,strlen(raw));
    (*e)->ReleaseStringUTFChars(e,text,raw);
    return ok;
}
// Positive = X11 keysym, -1 = select, -2 = clear, -3 = refresh, -4 = commit current.
JNIEXPORT jobjectArray JNICALL FN(step)(JNIEnv *e,jobject thiz,jint key,jint index,jint limit,jint caret){
    if(!sid||index<0||limit<0||limit>80)return NULL;
    // Rime indexes the ASCII input, not the formatted preedit (which can contain spaces).
    // Apply the cursor and key atomically on the engine thread. Candidate lookup must
    // include the suffix even if the last edit was in the middle of a syllable.
    if(caret>=0){
        const char *raw=api->get_input(sid);
        if(!raw || (size_t)caret>strlen(raw))return NULL;
        api->set_caret_pos(sid,(size_t)caret);
    }
    if(key>0) api->process_key(sid,key,0);
    else if(key==-1)api->select_candidate(sid,index);
    else if(key==-2)api->clear_composition(sid);
    else if(key==-4)api->commit_composition(sid);
    size_t pos=api->get_caret_pos(sid);
    const char *raw=api->get_input(sid);
    if(caret>=0 && raw && pos<strlen(raw))api->set_caret_pos(sid,strlen(raw));
    jobjectArray result=(*e)->NewObjectArray(e,(nine?2:1)*limit+4,(*e)->FindClass(e,"[B"),NULL);
    char offset[32];
    snprintf(offset,sizeof(offset),"%zu",pos);
    put(e,result,3,offset);
    RIME_STRUCT(RimeCommit,c);
    if(api->get_commit(sid,&c)){put(e,result,0,c.text);api->free_commit(&c);}
    put(e,result,1,api->get_input(sid));
    RIME_STRUCT(RimeContext,ctx);
    if(api->get_context(sid,&ctx)){
        put(e,result,2,ctx.composition.preedit);
        api->free_context(&ctx);
    }
    RimeCandidateListIterator it={0};
    if(limit && api->candidate_list_begin(sid,&it)){
        for(int i=0;i<limit && api->candidate_list_next(&it);i++){
            put(e,result,i+4,it.candidate.text);
            if(nine)put(e,result,limit+i+4,it.candidate.comment);
        }
        api->candidate_list_end(&it);
    }
    return result;
}
// ART looks up JNI_OnLoad through the dependency tree. Do not run the host
// application's loader, which resolves Java classes absent from this front end.
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm,void *reserved){
    return JNI_VERSION_1_6;
}
