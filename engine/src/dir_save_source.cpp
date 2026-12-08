#include "dir_save_source.h"
#include "platform.h"   // readFile, listFilesRecursive, pathExists (TrophyNX fileutil.cpp)

namespace tnx {

bool DirSaveSource::open(uint64_t) {
    if (!pathExists(root_)) { err_ = "save folder not found: " + root_; return false; }
    err_.clear();
    return true;
}

bool DirSaveSource::readAll(const std::string& rel, std::vector<uint8_t>& out) {
    std::string path = root_;
    if (!path.empty() && path.back() != '/') path += '/';
    path += (!rel.empty() && rel[0] == '/') ? rel.substr(1) : rel;
    if (readFile(path, out)) return true;
    err_ = "cannot read " + path;
    return false;
}

void DirSaveSource::listSaveFiles(std::vector<std::pair<std::string, uint64_t>>& out) {
    out.clear();
    std::string root = root_;
    if (!root.empty() && root.back() != '/') root += '/';   // listFilesRecursive joins root + rel
    listFilesRecursive(root, "", out);
}

}  // namespace tnx
