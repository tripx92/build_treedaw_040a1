// Sections.cpp - дерево секций аранжировки: валидация, команды, упаковка для UI. Без аллокаций в аудио-потоке.
#include "Engine.h"
#include <cstring>

namespace mdaw {

// глубина узла по цепочке родителей (корень = 0); -1 = брак (цикл или битая ссылка)
static int secNodeDepth(const SecTree& T, int idx) {
    int d = 0, cur = idx, guard = 0;
    while (cur >= 0) {
        if (++guard > SEC_MAX_DEPTH + 2) return -1;
        cur = T.nodes[cur].parent;
        if (cur >= 0) {
            if (cur >= SEC_MAX || !(T.busy[cur >> 5] & (1u << (cur & 31)))) return -1;
            d++;
        }
    }
    return d;
}

// является ли who предком of
static bool secIsAncestor(const SecTree& T, int who, int of) {
    int cur = of, guard = 0;
    while (cur >= 0) {
        if (cur == who) return true;
        if (++guard > SEC_MAX_DEPTH + 2) return true;
        cur = T.nodes[cur].parent;
    }
    return false;
}

static int secCount(const SecTree& T) {
    int mx = 0;
    for (int i = 0; i < SEC_MAX; i++) if (T.busy[i >> 5] & (1u << (i & 31))) mx = i + 1;
    return mx;
}

void Engine::secPut(const SecNode& src, int idx) {
    SecTree& T = secTree;
    bool occ[SEC_MAX];
    for (int i = 0; i < SEC_MAX; i++) occ[i] = (T.busy[i >> 5] & (1u << (i & 31))) != 0;
    int firstFree = -1;
    for (int i = 0; i < SEC_MAX; i++) if (!occ[i]) { firstFree = i; break; }
    if (idx < 0) idx = firstFree;
    if (idx < 0 || idx >= SEC_MAX) return;
    if (!occ[idx] && (firstFree < 0 || idx > firstFree)) return;   // дырок нет: перезапись или добавка в конец
    if (src.parent == idx) return;                                 // сам себе родитель
    if (src.parent >= 0 && (src.parent >= SEC_MAX || !occ[src.parent])) return;
    if (src.variantOf >= 0) {
        if (src.variantOf >= SEC_MAX || !occ[src.variantOf] || src.variantOf == idx) return;
        if (src.parent >= 0 && secIsAncestor(T, src.variantOf, src.parent)) return;   // вариант не может быть предком
    }
    int newDepth = (src.parent < 0 ? 0 : secNodeDepth(T, src.parent) + 1);
    if (newDepth < 0 || newDepth > SEC_MAX_DEPTH) return;
    if (occ[idx]) {   // перезапись: поддерево не должно выйти за лимит глубины
        int oldD = secNodeDepth(T, idx), delta = newDepth - oldD;
        if (delta > 0) {
            for (int j = 0; j < SEC_MAX; j++) {
                if (!occ[j]) continue;
                bool inSub = (j == idx) || secIsAncestor(T, idx, j);
                if (inSub && secNodeDepth(T, j) + delta > SEC_MAX_DEPTH) return;
            }
        }
    }
    SecNode& d = T.nodes[idx];
    std::memset(d.name, 0, sizeof d.name);
    std::strncpy(d.name, src.name, 31); d.name[31] = 0;
    d.parent = src.parent; d.variantOf = src.variantOf; d.flags = src.flags;
    d.bpmScale = src.bpmScale; d.nPlace = src.nPlace;
    for (int i = 0; i < d.nPlace; i++) d.pl[i] = src.pl[i];
    if (!occ[idx]) T.busy[idx >> 5] |= (1u << (idx & 31));
    T.count = secCount(T);
    T.rev++;
}

void Engine::secDelete(int idx) {
    SecTree& T = secTree;
    if (idx < 0 || idx >= SEC_MAX || !(T.busy[idx >> 5] & (1u << (idx & 31)))) return;
    int up = T.nodes[idx].parent;
    for (int j = 0; j < SEC_MAX; j++) {
        if (!(T.busy[j >> 5] & (1u << (j & 31)))) continue;
        if (T.nodes[j].parent == idx) T.nodes[j].parent = up;   // дети корня становятся корнями
        if (T.nodes[j].variantOf == idx) T.nodes[j].variantOf = -1;
    }
    T.busy[idx >> 5] &= ~(1u << (idx & 31));
    if (T.active == idx) T.active = -1;
    if (T.queued == idx) T.queued = -1;
    if (T.activeBranch == idx) T.activeBranch = 0;
    if (T.active < 0) T.secOn = false;
    T.count = secCount(T);
    T.rev++;
}

void Engine::secLaunch(int idx, int immediate) {
    SecTree& T = secTree;
    if (idx < 0 || idx >= SEC_MAX || !(T.busy[idx >> 5] & (1u << (idx & 31)))) return;
    if (immediate) { T.active = idx; T.activeBranch = idx; T.queued = -1; } else T.queued = idx;
    T.secOn = true; arrOn = false; T.rev++;
}

void Engine::secBranch(int idx) {
    SecTree& T = secTree;
    if (idx < 0 || idx >= SEC_MAX || !(T.busy[idx >> 5] & (1u << (idx & 31)))) return;
    T.active = idx; T.activeBranch = idx; T.queued = -1;
    T.secOn = true; arrOn = false; T.rev++;
}

void Engine::secQueue(int idx) {
    SecTree& T = secTree;
    if (idx < 0 || idx >= SEC_MAX || !(T.busy[idx >> 5] & (1u << (idx & 31)))) return;
    T.queued = idx; T.rev++;
}

int Engine::secPack(float* o, int cap) const {
    const SecTree& T = secTree;
    if (cap < 5 + SEC_MAX * 5) return 0;
    o[0] = (float)T.rev; o[1] = (float)T.count; o[2] = (float)T.activeBranch; o[3] = (float)T.active; o[4] = T.secOn ? 1.f : 0.f;
    int n = 5;
    for (int i = 0; i < SEC_MAX; i++) {
        bool on = (T.busy[i >> 5] & (1u << (i & 31))) != 0;
        o[n] = on ? 1.f : 0.f; o[n + 1] = (float)T.nodes[i].parent; o[n + 2] = (float)T.nodes[i].variantOf;
        o[n + 3] = (float)T.nodes[i].flags; o[n + 4] = T.nodes[i].bpmScale;
        n += 5;
    }
    return n;
}

int Engine::secName(int idx, char* buf, int cap) const {
    const SecTree& T = secTree;
    if (idx < 0 || idx >= SEC_MAX || !(T.busy[idx >> 5] & (1u << (idx & 31)))) return 0;
    if (!buf || cap < 1) return 0;
    int n = (int)std::strlen(T.nodes[idx].name);
    int m = std::min(n, cap - 1);
    std::memcpy(buf, T.nodes[idx].name, (size_t)m); buf[m] = 0;
    return m;
}

}  // namespace mdaw
