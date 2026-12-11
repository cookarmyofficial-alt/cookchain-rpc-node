#include "randomx.h"
#include <cstdio>
#include <cstring>
int main() {
    const char key[] = "Cookchain.RandomX.Testnet.2026120401.v1";
    auto cache = randomx_alloc_cache(RANDOMX_FLAG_DEFAULT);
    if (!cache) return 1;
    randomx_init_cache(cache, key, sizeof(key)-1);
    auto vm = randomx_create_vm(RANDOMX_FLAG_DEFAULT, cache, nullptr);
    if (!vm) return 2;
    char line[128];
    while (std::fgets(line,sizeof(line),stdin)) {
        if (std::strcspn(line,"\r\n") != 64) return 3;
        unsigned char input[32], output[32];
        for (int i=0;i<32;++i) {
            unsigned int byte;
            if (std::sscanf(line+2*i,"%2x",&byte)!=1) return 4;
            input[i]=static_cast<unsigned char>(byte);
        }
        randomx_calculate_hash(vm,input,sizeof(input),output);
        for (auto byte:output) std::printf("%02x",byte);
        std::puts(""); std::fflush(stdout);
    }
    randomx_destroy_vm(vm); randomx_release_cache(cache);
    return 0;
}
