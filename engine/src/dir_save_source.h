// A save that is a plain folder on disk (Peanuts gives each game a folder: saves/<title ID>/...).
#pragma once
#include "rules.h"

namespace tnx {

class DirSaveSource : public SaveSource {
public:
    explicit DirSaveSource(std::string root) : root_(std::move(root)) {}
    bool open(uint64_t titleId) override;
    void close() override {}
    std::string lastError() override { return err_; }
    bool readAll(const std::string& rel, std::vector<uint8_t>& out) override;
    void listSaveFiles(std::vector<std::pair<std::string, uint64_t>>& out) override;

private:
    std::string root_, err_;
};

}  // namespace tnx
