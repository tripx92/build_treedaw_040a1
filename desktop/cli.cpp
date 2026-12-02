#include "treedaw_api.h"
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fcntl.h>
#include <unistd.h>
#include <vector>

static int renderDemo(const char* outPath, double beats) {
    td_engine* e = td_create(1);
    int fd = ::open(outPath, O_CREAT | O_TRUNC | O_WRONLY, 0644);
    if (fd < 0) { std::perror(outPath); td_destroy(e); return 1; }
    int frames = td_export_fd(e, fd, 0, -1, 0, beats, 1.5, 0, 0, 24, 0, 0);
    ::close(fd);
    td_destroy(e);
    std::printf("rendered %d frames (%.2fs @ 48kHz) -> %s\n", frames, frames / 48000.0, outPath);
    return frames > 0 ? 0 : 1;
}

static int runSelfTest() {
    td_engine* e = td_create(1);
    float snap[16 + 128 * 8] = {};
    td_cmd(e, 14, 0, 0, 0, 0.f, 0.f);  // OP_LAUNCH_SCENE(0): запустить сцену демо-сета
    td_cmd(e, 1, 0, 0, 0, 0.f, 0.f);
    std::vector<float> buf(512 * 2);
    for (int i = 0; i < 40; i++) td_process(e, buf.data(), 512, nullptr, 0);
    td_snapshot(e, snap);
    float peak = 0.f;
    for (float x : buf) if (x > peak) peak = x;
    int pc = td_param_count(0);
    char fmt[32] = {}; td_param_format(0, 0, 0.85f, fmt, sizeof(fmt));
    float meta[16] = {}, notes[64 * 6] = {}; char err[128] = {};
    int ok = td_eval_strudel("note(\"f1 ab1 c2 eb2\").s(\"sawtooth\")", meta, notes, 64, err, sizeof(err));
    // Секции: A (корень ветки) + A1 (ребёнок) + A1v (вариант A, ребёнок A1); отказы не меняют дерево
    float sp[4] = {0, 0, 0, 4};
    td_section_put(e, -1, "A", -1, -1, 4, 0.f, sp, 1);
    td_section_put(e, -1, "A1", 0, -1, 0, 0.f, sp, 1);
    td_section_put(e, -1, "A1v", 1, 0, 0, 0.f, sp, 1);
    td_section_put(e, -1, "bad", 0, 0, 0, 0.f, sp, 1);
    td_section_put(e, -1, "bad2", -7, -1, 0, 0.f, sp, 1);
    float sb[128];
    for (int i = 0; i < 4; i++) td_process(e, sb, 64, nullptr, 0);
    float lst[400];
    td_sections_list(e, lst, 400);
    int cnt = (int)lst[1];
    td_section_branch(e, 2);
    for (int i = 0; i < 2; i++) td_process(e, sb, 64, nullptr, 0);
    td_sections_list(e, lst, 400);
    int ab = (int)lst[2];
    td_section_delete(e, 0);
    for (int i = 0; i < 2; i++) td_process(e, sb, 64, nullptr, 0);
    td_sections_list(e, lst, 400);
    int cnt2 = (int)lst[1], p1 = (int)lst[5 + 5 + 1];
    bool secok = (cnt == 3 && ab == 2 && cnt2 == 3 && p1 == -1);
    std::printf("sec=%d(count=%d ab=%d after=%d p1=%d) ", secok, cnt, ab, cnt2, p1);
    td_destroy(e);
    std::printf("beat=%.3f peak=%.3f params=%d 0.85=%s strudel=%d(%d notes)\n",
                snap[0], peak, pc, fmt, ok, (int)meta[12]);
    return (snap[0] > 0.f && peak > 0.001f && pc > 10 && ok == 1 && secok) ? 0 : 1;
}

int main(int argc, char** argv) {
    if (argc >= 2 && std::strcmp(argv[1], "--test") == 0) return runSelfTest();
    if (argc >= 2 && std::strcmp(argv[1], "--render") == 0) {
        const char* out = argc >= 3 ? argv[2] : "treedaw_demo.wav";
        double beats = argc >= 4 ? std::atof(argv[3]) : 16.0;
        return renderDemo(out, beats);
    }
    std::printf("usage: treedaw_cli --test | --render [out.wav] [beats]\n");
    return 0;
}
