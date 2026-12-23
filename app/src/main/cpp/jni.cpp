#include <jni.h>
#include "infra.h"
extern "C" JNIEXPORT jintArray JNICALL Java_com_thousandlabs_telecommande_Infra_coder(JNIEnv *e, jclass, jstring s) {
  const char *c = e->GetStringUTFChars(s, 0); std::vector<int32_t> v = coder(c); e->ReleaseStringUTFChars(s, c);
  jintArray r = e->NewIntArray((jsize)v.size()); if (!v.empty()) e->SetIntArrayRegion(r, 0, (jsize)v.size(), (const jint *)v.data()); return r;
}
extern "C" JNIEXPORT jstring JNICALL Java_com_thousandlabs_telecommande_Infra_capacites(JNIEnv *e, jclass, jint p, jint m) { return e->NewStringUTF(capacites(p, m).c_str()); }
