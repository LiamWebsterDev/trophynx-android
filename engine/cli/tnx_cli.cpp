// Desktop test tool for the engine, the same code the Android app runs.
//   tnx_cli <lists dir> <data dir> <saves root>          scan every <TITLEID>... folder in <saves root>
//   tnx_cli <lists dir> <data dir> <save folder> <TITLEID> scan one folder as that game
// Add -v for the engine's debug lines.
#include "platform.h"
#include "tnx_engine.h"
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>

static void report(tnx::Engine& e, uint64_t id, const std::string& dir, bool verbose) {
    tnx::ScanResult r = e.scan(id, dir);
    printf("%016llX %-40s %-10s %d/%d unlocked  (%s)\n", (unsigned long long)id,
           r.known ? e.gameName(id).c_str() : "(no list)", r.status.c_str(), r.unlocked, r.total, dir.c_str());
    for (auto& u : r.newlyUnlocked) printf("    NEW  [%s] %s - %s\n", u.tier.c_str(), u.name.c_str(), u.desc.c_str());
    if (verbose)
        for (auto& d : r.debug) printf("    | %s\n", d.c_str());
}

int main(int argc, char** argv) {
    bool verbose = false;
    std::vector<std::string> args;
    for (int i = 1; i < argc; i++) {
        if (!strcmp(argv[i], "-v")) verbose = true;
        else args.push_back(argv[i]);
    }
    if (args.size() < 3) {
        fprintf(stderr, "usage: tnx_cli [-v] <lists dir> <data dir> <saves root | save folder TITLEID>\n");
        return 2;
    }
    tnx::Engine e(args[1]);
    std::string errors;
    int n = e.loadDefinitions(args[0], errors);
    printf("loaded %d achievement lists\n", n);
    if (!errors.empty()) fprintf(stderr, "list errors:\n%s", errors.c_str());

    if (args.size() >= 4) {
        uint64_t id = strtoull(args[3].c_str(), nullptr, 16);
        report(e, id, args[2], verbose);
        return 0;
    }
    int seen = 0;
    for (const std::string& name : listDir(args[2])) {
        uint64_t id = tnx::titleIdFromFolderName(name);
        if (!id) continue;
        seen++;
        report(e, id, args[2] + "/" + name, verbose);
    }
    if (!seen) printf("no <TITLEID> folders in %s\n", args[2].c_str());
    return 0;
}
