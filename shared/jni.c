#include <jni.h>
#include "puzzle.h"
JNIEXPORT jintArray JNICALL Java_dev_puzzle_applock_Core_draw(JNIEnv *e,jobject o,jint count,jintArray offsets){
    if((*e)->GetArrayLength(e,offsets)!=9) return NULL;
    jint in[9],out[9];(*e)->GetIntArrayRegion(e,offsets,0,9,in);
    if(!puzzle_draw(count,in,out))return NULL;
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
