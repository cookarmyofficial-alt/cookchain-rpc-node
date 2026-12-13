#include <jni.h>
#include <randomx.h>
#include <stdlib.h>

// Serialized by the synchronized Java entry point. The immutable cache and VM
// live for the lifetime of this testnet JVM. Portable interpreter, no JIT.
JNIEXPORT jbyteArray JNICALL
Java_org_hyperledger_besu_evm_precompile_RandomXPrecompile_hash(
    JNIEnv *env, jclass type, jbyteArray input) {
    static randomx_vm *vm;
    static const char key[] = "Cookchain.RandomX.Testnet.2026120401.v1";
    if (!vm) {
        randomx_cache *cache = randomx_alloc_cache(RANDOMX_FLAG_DEFAULT);
        if (!cache) abort();
        randomx_init_cache(cache, key, sizeof(key)-1);
        vm = randomx_create_vm(RANDOMX_FLAG_DEFAULT, cache, NULL);
        if (!vm) abort();
    }
    jbyte data[32], digest[32];
    (*env)->GetByteArrayRegion(env, input, 0, 32, data);
    if ((*env)->ExceptionCheck(env)) return NULL;
    randomx_calculate_hash(vm, data, sizeof(data), digest);
    jbyteArray result = (*env)->NewByteArray(env, 32);
    if (result) (*env)->SetByteArrayRegion(env, result, 0, 32, digest);
    return result;
}
