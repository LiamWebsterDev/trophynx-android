// TrophyNX for Android: a small wrapper over the TrophyNX rules engine.
// It loads the achievement lists, reads a save folder on disk, and remembers what is unlocked.
// Shared by the JNI bridge (the Android app) and tnx_cli (desktop testing).
#pragma once
#include <cstdint>
#include <map>
#include <memory>
#include <string>
#include <vector>

namespace tnx {

struct UnlockInfo {
    uint64_t titleId = 0;
    std::string gameName, id, name, desc, tier;
    int points = 0;
    uint64_t time = 0;
};

struct ScanResult {
    bool known = false;           // a list exists for this title
    std::string status;           // ok | no_save | unreadable | needs_key | no_list
    int total = 0, unlocked = 0;  // save-based achievements of the game
    std::vector<UnlockInfo> newlyUnlocked;
    std::vector<std::string> debug;
};

// "0100F2C0115B6000" and "0100F2C0115B6000_user_<uid>" -> the title id. 0 for anything else, including the
// folders Peanuts keeps beside a save while writing it (<id>.work, <id>.new, <id>.old, <id>_device...).
uint64_t titleIdFromFolderName(const std::string& name);

class Engine {
public:
    // dataDir: writable folder for unlocks.json. keysDir: passwords of encrypted saves (TrophyNX "key_file"),
    // <dataDir>/keys when empty.
    explicit Engine(const std::string& dataDir, const std::string& keysDir = "");
    // Loads every <TITLEID>.json of gamesDir; later calls add to / replace earlier lists. Returns how many loaded.
    int loadDefinitions(const std::string& gamesDir, std::string& errors);
    bool hasDefinition(uint64_t titleId) const;
    std::string gameName(uint64_t titleId) const;
    std::vector<uint64_t> titles() const;

    // Reads the save in saveDir for titleId, unlocks what is met (saved to unlocks.json at once) and returns
    // the achievements unlocked by this call. Unlocks are permanent, as in TrophyNX.
    ScanResult scan(uint64_t titleId, const std::string& saveDir);

    // Forgets the unlocks of one game (titleId 0: every game), so they unlock, and pop up, again. Returns how many.
    int resetUnlocks(uint64_t titleId);

    // Every achievement of a game with its state, as JSON (for the app's game page).
    std::string gameJson(uint64_t titleId) const;
    std::map<std::string, uint64_t> unlocks() const { return store_; }

private:
    void loadStore();
    void saveStore() const;
    std::string dataDir_;
    struct Def;
    std::map<uint64_t, std::shared_ptr<Def>> defs_;
    std::map<std::string, uint64_t> store_;   // "<TITLEID>/<achievement id>" -> unix time
};

std::string scanResultJson(const ScanResult& r);

}  // namespace tnx
