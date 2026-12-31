#include <jni.h>
#include <string.h>
#include "tinyasr.h"
#define FN(n) Java_org_qingyu_ime_Asr_##n
// Each bound service owns one recognizer. All native calls run on its worker.
static tinyasr_models *model;
static tinyasr_session *session;
JNIEXPORT void JNICALL FN(free)(JNIEnv *e,jobject self){
    tinyasr_session_free(session); session=NULL;
    tinyasr_free(model); model=NULL;
}
JNIEXPORT jboolean JNICALL FN(load)(JNIEnv *e,jobject self,jstring path,jstring vad,jboolean en){
    FN(free)(e,self);
    const char *a=(*e)->GetStringUTFChars(e,path,NULL),*b=(*e)->GetStringUTFChars(e,vad,NULL);
    char err[256];
    model=tinyasr_load_file(a,b,err,sizeof err);
    (*e)->ReleaseStringUTFChars(e,path,a);
    (*e)->ReleaseStringUTFChars(e,vad,b);
    if(!model)return JNI_FALSE;
    tinyasr_set_threads(model,2);
    session=tinyasr_session_new(model,en?"en":"zh",NULL,0,0,err,sizeof err);
    if(!session){FN(free)(e,self);return JNI_FALSE;}
    return JNI_TRUE;
}
JNIEXPORT jbyteArray JNICALL FN(push)(JNIEnv *e,jobject self,jshortArray samples){
    if(!session)return NULL;
    const char *s;
    if(samples){
        jsize n=(*e)->GetArrayLength(e,samples);
        if(n<1||n>3200)return NULL;
        jshort pcm[3200];float wave[3200];
        (*e)->GetShortArrayRegion(e,samples,0,n,pcm);
        for(int i=0;i<n;i++)wave[i]=pcm[i]/32768.f;
        s=tinyasr_session_push(session,wave,n);
    }else s=tinyasr_session_finish(session);
    if(!s)return NULL;
    jsize n=strlen(s);
    jbyteArray out=(*e)->NewByteArray(e,n);
    if(out)(*e)->SetByteArrayRegion(e,out,0,n,(const jbyte*)s);
    return out;
}
