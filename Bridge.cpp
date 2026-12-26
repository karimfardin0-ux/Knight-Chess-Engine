#include <jni.h>
#include "Uci.h"
extern "C" JNIEXPORT jlong JNICALL Java_dev_knight_Native_open(JNIEnv* env,jobject){
    try{return reinterpret_cast<jlong>(new UciConnector());}
    catch(...){env->ThrowNew(env->FindClass("java/lang/OutOfMemoryError"),"Engine allocation");return 0;}
}
extern "C" JNIEXPORT void JNICALL Java_dev_knight_Native_close(JNIEnv*,jobject,jlong handle){
    delete reinterpret_cast<UciConnector*>(handle);
}
extern "C" JNIEXPORT jstring JNICALL Java_dev_knight_Native_send(JNIEnv* env,jobject,jlong handle,jstring input){
    if(!handle||!input){env->ThrowNew(env->FindClass("java/lang/IllegalStateException"),"Closed engine");return nullptr;}
    auto chars=env->GetStringUTFChars(input,nullptr);
    if(!chars)return nullptr;
    try{
        auto answer=reinterpret_cast<UciConnector*>(handle)->request(chars);
        env->ReleaseStringUTFChars(input,chars);
        return env->NewStringUTF(answer.c_str());
    }catch(const std::exception& e){
        env->ReleaseStringUTFChars(input,chars);
        env->ThrowNew(env->FindClass("java/lang/IllegalArgumentException"),e.what());
    }catch(...){
        env->ReleaseStringUTFChars(input,chars);
        env->ThrowNew(env->FindClass("java/lang/IllegalStateException"),"Engine failure");
    }
    return nullptr;
}
