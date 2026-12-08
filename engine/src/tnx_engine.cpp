#include "tnx_engine.h"
#include "cJSON.h"
#include "dir_save_source.h"
#include "platform.h"
#include "rules.h"
#include <cctype>
#include <cstdio>
#include <ctime>

namespace tnx {

struct Engine::Def { GameDef d; };

static std::string hexId(uint64_t id) {
    char b[17];
    snprintf(b, sizeof(b), "%016llX", (unsigned long long)id);
    return b;
}

uint64_t titleIdFromFolderName(const std::string& name) {
    if (name.size() < 16) return 0;
    uint64_t id = 0;
    for (int i = 0; i < 16; i++) {
        char c = name[i];
        if (!isxdigit((unsigned char)c)) return 0;
        id = id * 16 + (uint64_t)(isdigit((unsigned char)c) ? c - '0' : (tolower(c) - 'a' + 10));
    }
    if (name.size() == 16) return id;
    // Peanuts (SaveStore.java): <id>_user_<uid> is another user's save. Everything else beside a save is
    // Peanuts' own bookkeeping (<id>.work, .new, .old, .re, .restore, .lock, .pendN, _device, -work...).
    static const char kUser[] = "_user_";
    if (name.compare(16, sizeof(kUser) - 1, kUser) != 0 || name.size() == 16 + sizeof(kUser) - 1) return 0;
    for (size_t i = 16 + sizeof(kUser) - 1; i < name.size(); i++)
        if (!isxdigit((unsigned char)name[i])) return 0;
    return id;
}

Engine::Engine(const std::string& dataDir, const std::string& keysDir) : dataDir_(dataDir) {
    std::string keys = keysDir.empty() ? dataDir_ + "/keys" : keysDir;
    makeDirs(dataDir_);
    makeDirs(keys);
    setSaveKeyDir(keys);   // encrypted saves: the player puts the password file here
    loadStore();
}

int Engine::loadDefinitions(const std::string& gamesDir, std::string& errors) {
    std::map<uint64_t, GameDef> defs;
    std::vector<std::string> loaded;
    loadGameDefs(gamesDir, defs, errors, loaded);
    for (auto& kv : defs) {
        auto def = std::make_shared<Def>();
        def->d = std::move(kv.second);
        defs_[kv.first] = def;
    }
    return (int)loaded.size();
}

bool Engine::hasDefinition(uint64_t id) const { return defs_.count(id) != 0; }

std::string Engine::gameName(uint64_t id) const {
    auto it = defs_.find(id);
    return it == defs_.end() ? std::string() : it->second->d.name;
}

std::vector<uint64_t> Engine::titles() const {
    std::vector<uint64_t> out;
    for (auto& kv : defs_) out.push_back(kv.first);
    return out;
}

static const char* statusName(SaveStatus s) {
    switch (s) {
        case SaveStatus::Ok: return "ok";
        case SaveStatus::NoSave: return "no_save";
        case SaveStatus::Unreadable: return "unreadable";
        case SaveStatus::NeedsKey: return "needs_key";
        default: return "none";
    }
}

static std::string defaultTier(const Achievement& a) {
    if (!a.tier.empty()) return a.tier;
    return a.points >= 50 ? "gold" : a.points >= 25 ? "silver" : "bronze";
}

ScanResult Engine::scan(uint64_t titleId, const std::string& saveDir) {
    ScanResult r;
    auto it = defs_.find(titleId);
    if (it == defs_.end()) { r.status = "no_list"; return r; }
    r.known = true;

    Game g;
    g.id = titleId;
    g.name = it->second->d.name;
    applyGameDef(g, it->second->d);
    g.sdSaveDir.clear();   // PC-port lists point at a Switch SD folder; on Android the save is the folder we were given
    DirSaveSource src(saveDir);
    evaluateSave(g, src);
    r.status = statusName(g.saveStatus);
    r.debug = g.debug;

    const std::string prefix = hexId(titleId) + "/";
    bool changed = false;
    for (const Achievement& a : g.achs) {
        if (!isSaveRule(a.rule.type)) continue;   // play log and live memory rules can't be evaluated here
        r.total++;
        const std::string key = prefix + a.id;
        if (store_.count(key)) { r.unlocked++; continue; }
        if (g.saveStatus != SaveStatus::Ok || a.value + 1e-9 < a.rule.target) continue;
        uint64_t now = (uint64_t)time(nullptr);
        store_[key] = now;
        changed = true;
        r.unlocked++;
        UnlockInfo u;
        u.titleId = titleId;
        u.gameName = g.name;
        u.id = a.id;
        u.name = a.name;
        u.desc = a.desc;
        u.tier = defaultTier(a);
        u.points = a.points;
        u.time = now;
        r.newlyUnlocked.push_back(u);
    }
    if (changed) saveStore();
    return r;
}

int Engine::resetUnlocks(uint64_t titleId) {
    const std::string prefix = titleId ? hexId(titleId) + "/" : "";
    int n = 0;
    for (auto it = store_.begin(); it != store_.end();) {
        if (it->first.compare(0, prefix.size(), prefix) == 0) { it = store_.erase(it); n++; }
        else ++it;
    }
    if (n) saveStore();
    return n;
}

std::string Engine::gameJson(uint64_t titleId) const {
    cJSON* root = cJSON_CreateObject();
    auto it = defs_.find(titleId);
    cJSON_AddStringToObject(root, "title_id", hexId(titleId).c_str());
    if (it != defs_.end()) {
        cJSON_AddStringToObject(root, "name", it->second->d.name.c_str());
        cJSON* arr = cJSON_AddArrayToObject(root, "achievements");
        const std::string prefix = hexId(titleId) + "/";
        for (const Achievement& a : it->second->d.achs) {
            if (!isSaveRule(a.rule.type)) continue;
            auto u = store_.find(prefix + a.id);
            cJSON* o = cJSON_CreateObject();
            cJSON_AddStringToObject(o, "id", a.id.c_str());
            cJSON_AddStringToObject(o, "name", a.name.c_str());
            bool showDesc = !a.hidden || u != store_.end();
            cJSON_AddStringToObject(o, "desc", showDesc ? a.desc.c_str() : "");
            cJSON_AddStringToObject(o, "tier", defaultTier(a).c_str());
            cJSON_AddNumberToObject(o, "points", a.points);
            cJSON_AddBoolToObject(o, "unlocked", u != store_.end());
            cJSON_AddNumberToObject(o, "time", u != store_.end() ? (double)u->second : 0);
            cJSON_AddItemToArray(arr, o);
        }
    }
    char* s = cJSON_PrintUnformatted(root);
    std::string out = s ? s : "{}";
    cJSON_free(s);
    cJSON_Delete(root);
    return out;
}

void Engine::loadStore() {
    std::vector<uint8_t> buf;
    if (!readFile(dataDir_ + "/unlocks.json", buf)) return;
    buf.push_back(0);
    cJSON* root = cJSON_Parse((const char*)buf.data());
    if (!root) return;
    for (cJSON* e = root->child; e; e = e->next)
        if (cJSON_IsNumber(e) && e->string) store_[e->string] = (uint64_t)e->valuedouble;
    cJSON_Delete(root);
}

void Engine::saveStore() const {
    cJSON* root = cJSON_CreateObject();
    for (auto& kv : store_) cJSON_AddNumberToObject(root, kv.first.c_str(), (double)kv.second);
    char* s = cJSON_Print(root);
    // Write a temp file then rename, so a crash mid-write never loses the unlocks.
    std::string tmp = dataDir_ + "/unlocks.json.tmp";
    if (s && writeFile(tmp, s)) rename(tmp.c_str(), (dataDir_ + "/unlocks.json").c_str());
    cJSON_free(s);
    cJSON_Delete(root);
}

std::string scanResultJson(const ScanResult& r) {
    cJSON* root = cJSON_CreateObject();
    cJSON_AddBoolToObject(root, "known", r.known);
    cJSON_AddStringToObject(root, "status", r.status.c_str());
    cJSON_AddNumberToObject(root, "total", r.total);
    cJSON_AddNumberToObject(root, "unlocked", r.unlocked);
    cJSON* arr = cJSON_AddArrayToObject(root, "new");
    for (const UnlockInfo& u : r.newlyUnlocked) {
        cJSON* o = cJSON_CreateObject();
        cJSON_AddStringToObject(o, "title_id", hexId(u.titleId).c_str());
        cJSON_AddStringToObject(o, "game", u.gameName.c_str());
        cJSON_AddStringToObject(o, "id", u.id.c_str());
        cJSON_AddStringToObject(o, "name", u.name.c_str());
        cJSON_AddStringToObject(o, "desc", u.desc.c_str());
        cJSON_AddStringToObject(o, "tier", u.tier.c_str());
        cJSON_AddNumberToObject(o, "points", u.points);
        cJSON_AddNumberToObject(o, "time", (double)u.time);
        cJSON_AddItemToArray(arr, o);
    }
    cJSON* dbg = cJSON_AddArrayToObject(root, "debug");
    for (const std::string& d : r.debug) cJSON_AddItemToArray(dbg, cJSON_CreateString(d.c_str()));
    char* s = cJSON_PrintUnformatted(root);
    std::string out = s ? s : "{}";
    cJSON_free(s);
    cJSON_Delete(root);
    return out;
}

}  // namespace tnx
