#include <jni.h>
#include "puzzle.h"
JNIEXPORT jintArray JNICALL Java_dev_puzzle_applock_Core_drawNative(JNIEnv *e,jobject o,jintArray portraits,jintArray items,jintArray offsets){
    jint p=(*e)->GetArrayLength(e,portraits), n=(*e)->GetArrayLength(e,items);
    if(p%9 || p<9 || n<2 || (*e)->GetArrayLength(e,offsets)!=PUZZLE_OFFSETS) return NULL;
    jint in[PUZZLE_OFFSETS],out[9];
    (*e)->GetIntArrayRegion(e,offsets,0,PUZZLE_OFFSETS,in);
    jint *pp=(*e)->GetIntArrayElements(e,portraits,NULL);
    if(!pp)return NULL;
    jint *ip=(*e)->GetIntArrayElements(e,items,NULL);
    if(!ip){(*e)->ReleaseIntArrayElements(e,portraits,pp,JNI_ABORT);return NULL;}
    int ok=puzzle_draw(p/9,pp,n,ip,in,out);
    (*e)->ReleaseIntArrayElements(e,portraits,pp,JNI_ABORT);
    (*e)->ReleaseIntArrayElements(e,items,ip,JNI_ABORT);
    if(!ok)return NULL;
    jintArray result=(*e)->NewIntArray(e,9);
    if(result)(*e)->SetIntArrayRegion(e,result,0,9,out);
    return result;
}
JNIEXPORT jint JNICALL Java_dev_puzzle_applock_Core_answer(JNIEnv *e,jobject o,jintArray categories,jintArray indices){
    jint n=(*e)->GetArrayLength(e,categories), idx[9];
    if((*e)->GetArrayLength(e,indices)!=9)return -1;
    (*e)->GetIntArrayRegion(e,indices,0,9,idx);
    for(int i=0;i<9;i++)if(idx[i]<0||idx[i]>=n)return -1;
    jint *cat=(*e)->GetIntArrayElements(e,categories,NULL);
    if(!cat)return -1;
    int a=puzzle_answer(cat,idx);
    (*e)->ReleaseIntArrayElements(e,categories,cat,JNI_ABORT);return a;
}
JNIEXPORT jboolean JNICALL Java_dev_puzzle_applock_Core_matches(JNIEnv *e,jobject o,jint a,jint b){return puzzle_matches(a,b)?JNI_TRUE:JNI_FALSE;}
JNIEXPORT jint JNICALL Java_dev_puzzle_applock_Core_edge(JNIEnv *e,jobject o,jint length,jint edge){return puzzle_edge(length,edge);}
