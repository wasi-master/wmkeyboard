// Lets go of a model file's pages once its weights have been copied.
//
// The CPU backend repacks most weights into buffers of its own, which run
// faster, but the mapped file they came from stays resident beside them: Gemma
// 3 270M took 623 MB for a 292 MB file. The mapping is shared and read-only,
// so its pages are dropped from this process without losing anything. The
// kernel may keep them cached, and reading a weight that was not copied maps
// its page again.

#pragma once

#include <cinttypes>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <string>

#include <sys/mman.h>
#include <sys/stat.h>
#ifdef __linux__
#include <sys/sysmacros.h>
#else
#include <sys/types.h>
#endif

namespace wm {

// Drops the resident pages of every shared, read-only mapping of the file at
// `path`. It is found by its device and inode: Android has more than one path
// to an app's files, and /proc/self/maps can name another than the app does.
// A failure leaves them resident, and so does a system with no such file.
inline void release_mapped_file(const std::string & path) {
    struct stat wanted {};
    if (path.empty() || stat(path.c_str(), &wanted) != 0) return;
    std::FILE * maps = std::fopen("/proc/self/maps", "re");
    if (maps == nullptr) return;
    char line[4352];
    while (std::fgets(line, sizeof line, maps) != nullptr) {
        uintptr_t start = 0;
        uintptr_t end = 0;
        char mode[5] = {};
        unsigned dev_major = 0;
        unsigned dev_minor = 0;
        uint64_t inode = 0;
        // start-end mode offset major:minor inode   path
        if (std::sscanf(line, "%" SCNxPTR "-%" SCNxPTR " %4s %*s %x:%x %" SCNu64,
                        &start, &end, mode, &dev_major, &dev_minor, &inode) != 6) continue;
        if (inode != static_cast<uint64_t>(wanted.st_ino) || dev_major != static_cast<unsigned>(major(wanted.st_dev)) ||
            dev_minor != static_cast<unsigned>(minor(wanted.st_dev))) continue;
        // Anything written to would lose its changes: only r--s will do.
        if (std::strcmp(mode, "r--s") == 0) madvise(reinterpret_cast<void *>(start), end - start, MADV_DONTNEED);
    }
    std::fclose(maps);
}

}  // namespace wm
