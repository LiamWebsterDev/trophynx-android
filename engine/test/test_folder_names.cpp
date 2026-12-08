// Which folder names count as a save: only <id> and <id>_user_<uid> (Peanuts' SaveStore siblings don't).
#include "tnx_engine.h"
#include <cstdio>

int main() {
    const uint64_t SMO = 0x0100000000010000ULL;
    struct { const char* name; uint64_t want; } cases[] = {
        {"0100000000010000", SMO},
        {"0100000000010000_user_2", SMO},
        {"0100000000010000_user_0123abcd", SMO},
        {"0100000000010000.work", 0},
        {"0100000000010000.new", 0},
        {"0100000000010000.old", 0},
        {"0100000000010000.re", 0},
        {"0100000000010000.restore", 0},
        {"0100000000010000.lock", 0},
        {"0100000000010000.pend1", 0},
        {"0100000000010000_device", 0},
        {"0100000000010000-work", 0},
        {"0100000000010000_user_", 0},
        {"0100000000010000_user_2.work", 0},
        {"PeanutsSaves", 0},
        {"010000000001000", 0},
    };
    int bad = 0;
    for (auto& c : cases) {
        uint64_t got = tnx::titleIdFromFolderName(c.name);
        if (got != c.want) { printf("FAIL %s -> %016llX\n", c.name, (unsigned long long)got); bad++; }
    }
    printf(bad ? "%d failures\n" : "PASS: folder names (%d cases)\n", bad ? bad : (int)(sizeof(cases) / sizeof(cases[0])));
    return bad != 0;
}
