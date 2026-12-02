// Demo.cpp - встроенный демо-сет (175 BPM, F minor, Neurofunk / DnB по референсу)
#include "Engine.h"

namespace mdaw {

namespace {
using V = std::vector<float>;
constexpr double DEMO_BPM = 175.0;
constexpr double SPB = 60.0 / DEMO_BPM;
constexpr int LOOP8 = (int)(8.0 * SPB * SR);
constexpr int LOOP16 = (int)(16.0 * SPB * SR);

inline void addAt(V& b, long long i, float x) {
    if (b.empty()) return;
    long long n = (long long)b.size();
    b[(size_t)(((i % n) + n) % n)] += x;
}
inline int beatFr(double beats) { return (int)std::lround(beats * SPB * SR); }

void kick(V& b, double at, float a) {
    int st = beatFr(at); float ph = 0;
    for (int i = 0; i < SR / 3; i++) {
        float t = (float)i / SR, f = 52.f + 165.f * std::exp(-t * 42.f); ph += f / SR;
        float click = (i < 90) ? 0.35f * (1.f - i / 90.f) : 0.f;
        addAt(b, st + i, (std::tanh(std::sin(TWO_PI_F * ph) * 1.4f) * std::exp(-t * 9.5f) * 0.95f + click) * a);
    }
}

void snare(V& b, double at, float a, Rng& r) {
    int st = beatFr(at); float lp = 0, ph = 0; Biquad bp; bp.set(BQ_BP, 1800.f, 1.4f);
    for (int i = 0; i < SR / 4; i++) {
        float t = (float)i / SR, n = r.next(); lp += (n - lp) * 0.6f; ph += (210.f + 90.f * std::exp(-t * 35.f)) / SR;
        float body = std::sin(TWO_PI_F * ph) * std::exp(-t * 24.f) * 0.65f;
        float snap = bp.proc(n - lp) * std::exp(-t * 18.f) * 0.9f;
        addAt(b, st + i, std::tanh((body + snap) * 1.3f) * a);
    }
}

void hat(V& b, double at, float a, float dec, Rng& r) {
    int st = beatFr(at); float prev = 0;
    int n = (int)(dec * 6.f * SR);
    for (int i = 0; i < n; i++) {
        float t = (float)i / SR, x = r.next(), y = x - prev; prev = x;
        addAt(b, st + i, y * std::exp(-t / dec) * a * 0.48f);
    }
}

void metallicFx(V& b, double at, double lenB, float a, Rng& r) {
    int st = beatFr(at), n = beatFr(lenB); Biquad bp1, bp2;
    for (int i = 0; i < n; i++) {
        float t = (float)i / SR, prog = (float)i / std::max(1, n);
        if ((i & 31) == 0) {
            float f = 600.f + prog * 3400.f + 400.f * std::sin(t * 28.f);
            bp1.set(BQ_BP, f, 6.f); bp2.set(BQ_BP, f * 1.49f, 5.f);
        }
        float nz = r.next();
        float s = (bp1.proc(nz) + bp2.proc(nz) * 0.7f) * (0.2f + 0.8f * prog * prog);
        addAt(b, st + i, std::tanh(s * 2.f) * a * 0.35f);
    }
}

void reeseBass(V& b, double at, double lenB, int midi, float cutBase, float cutEnv, float a) {
    int st = beatFr(at), n = beatFr(lenB);
    float hz = midiToHz((float)midi), ph1 = 0, ph2 = 0, ph3 = 0, subPh = 0;
    Biquad f1, f2;
    for (int i = 0; i < n + 1500; i++) {
        float t = (float)i / SR, dt = hz / SR;
        ph1 += dt; if (ph1 >= 1.f) ph1 -= 1.f;
        ph2 += dt * 1.007f; if (ph2 >= 1.f) ph2 -= 1.f;
        ph3 += dt * 0.993f; if (ph3 >= 1.f) ph3 -= 1.f;
        subPh += dt * 0.5f; if (subPh >= 1.f) subPh -= 1.f;
        if ((i & 15) == 0) {
            float lfo = 0.5f + 0.5f * std::sin(TWO_PI_F * t * 5.8f);
            float cut = cutBase + cutEnv * (0.4f * std::exp(-t * 6.f) + 0.6f * lfo);
            f1.set(BQ_LP, cut, 4.2f); f2.coefs(f1);
        }
        float saw = (2.f * ph1 - 1.f - polyBlep(ph1, dt)) * 0.4f
                  + (2.f * ph2 - 1.f - polyBlep(ph2, dt * 1.007f)) * 0.3f
                  + (2.f * ph3 - 1.f - polyBlep(ph3, dt * 0.993f)) * 0.3f;
        float mid = f2.proc(f1.proc(std::tanh(saw * 2.4f)));
        float sub = std::sin(TWO_PI_F * subPh) * 0.55f;
        float env = i < n ? std::min(1.f, t / 0.005f) : std::exp(-(float)(i - n) / 400.f);
        addAt(b, st + i, (mid * 0.7f + sub) * env * a);
    }
}
void darkPad(V& l, V& r, double at, double lenB, const int* notes, int cnt, float cut, float a) {
    int st = beatFr(at), n = beatFr(lenB);
    for (int k = 0; k < cnt; k++) for (int d = 0; d < 3; d++) {
        float hz = midiToHz((float)notes[k]) * std::pow(2.f, (d - 1) * 11.f / 1200.f);
        float ph = (float)(k * 0.27 + d * 0.19); Biquad f; f.set(BQ_LP, cut, 1.1f);
        float pan = (d - 1) * 0.7f;
        for (int i = 0; i < n + SR / 3; i++) {
            float t = (float)i / SR; ph += hz / SR; if (ph >= 1.f) ph -= 1.f;
            float env = std::min(1.f, t / 0.35f) * (i < n ? 1.f : std::exp(-(float)(i - n) / 6000.f));
            float s = f.proc(2.f * ph - 1.f) * env * a;
            addAt(l, st + i, s * (1.f - 0.5f * pan) * 0.5f);
            addAt(r, st + i, s * (1.f + 0.5f * pan) * 0.5f);
        }
    }
}

void norm(V& v, float peak) {
    float m = 1e-6f; for (float x : v) m = std::max(m, std::fabs(x));
    for (float& x : v) x *= peak / m;
}

void putAudio(Engine& e, int t, int s, const V* l, const V* r, float lenBeats) {
    int n = (int)l->size(); std::vector<float> il((size_t)n * 2);
    for (int i = 0; i < n; i++) { il[(size_t)i * 2] = (*l)[i]; il[(size_t)i * 2 + 1] = r ? (*r)[i] : (*l)[i]; }
    e.setClipAudio(t, s, il.data(), n, 2, SR, lenBeats / 4.f);
}
void notes(Engine& e, int t, int s, const std::vector<float>& d, float len) {
    e.setClipNotes(t, s, d.data(), (int)d.size() / 4, len);
}
}  // namespace

void Engine::buildDemo() {
    Rng r; r.seed(175);
    cmd(OP_TRK_CREATE, 7, TT_GROUP, -1, 0, 0);
    for (int t = 0; t < 4; t++) cmd(OP_TRK_CREATE, t, TT_AUDIO, (t < 2) ? 7 : -1, 0, 0);
    for (int t = 4; t < 7; t++) cmd(OP_TRK_CREATE, t, TT_INST, -1, 0, 0);

    // 3 сцены в F minor (175 BPM): 0 = Intro / Metallic, 1 = Build / Break, 2 = Neurofunk Drop
    for (int s = 0; s < 3; s++) {
        V d(LOOP8, 0.f), h(LOOP8, 0.f), b(LOOP8, 0.f);
        if (s == 0) {
            metallicFx(d, 0.0, 8.0, 0.8f, r);
            kick(d, 0.0, 0.7f); kick(d, 4.0, 0.7f);
        } else if (s == 1) {
            for (int bar = 0; bar < 2; bar++) {
                double o = bar * 4.0;
                kick(d, o + 0.0, 0.9f); kick(d, o + 2.5, 0.85f);
                snare(d, o + 1.0, 0.85f, r); snare(d, o + 3.0, 0.85f, r);
            }
            metallicFx(d, 4.0, 4.0, 1.0f, r);
            for (int q = 0; q < 8; q++) snare(d, 6.0 + q * 0.25, 0.45f + 0.07f * q, r);
        } else {
            for (int bar = 0; bar < 2; bar++) {
                double o = bar * 4.0;
                kick(d, o + 0.0, 1.0f); kick(d, o + 2.5, 0.95f);
                if (bar == 1) kick(d, o + 3.75, 0.65f);
                snare(d, o + 1.0, 1.0f, r); snare(d, o + 3.0, 1.0f, r);
                snare(d, o + 1.75, 0.35f, r); snare(d, o + 2.25, 0.4f, r);
            }
        }
        norm(d, 0.88f); putAudio(*this, 0, s, &d, nullptr, 8);

        for (int k = 0; k < 32; k++) {
            double at = k * 0.25;
            if (s == 0 && k % 2 == 0) hat(h, at, 0.45f, 0.015f, r);
            else if (s >= 1) {
                float vel = (k % 4 == 0) ? 0.85f : (k % 2 == 0 ? 0.6f : 0.35f);
                hat(h, at, vel, (k % 8 == 6) ? 0.06f : 0.014f, r);
            }
        }
        norm(h, 0.55f); putAudio(*this, 1, s, &h, nullptr, 8);

        if (s == 0) {
            reeseBass(b, 0.0, 7.5, 29, 140.f, 450.f, 0.75f);
        } else if (s == 1) {
            reeseBass(b, 0.0, 3.5, 29, 220.f, 900.f, 0.8f);
            reeseBass(b, 4.0, 3.5, 32, 260.f, 1100.f, 0.85f);
        } else {
            reeseBass(b, 0.0, 1.75, 29, 320.f, 1800.f, 0.9f);
            reeseBass(b, 2.0, 1.25, 32, 380.f, 2100.f, 0.9f);
            reeseBass(b, 3.25, 0.75, 34, 420.f, 2200.f, 0.85f);
            reeseBass(b, 4.0, 1.75, 29, 340.f, 1900.f, 0.9f);
            reeseBass(b, 6.0, 1.0, 37, 450.f, 2400.f, 0.9f);
            reeseBass(b, 7.0, 0.85, 36, 400.f, 2000.f, 0.85f);
        }
        norm(b, 0.85f); putAudio(*this, 2, s, &b, nullptr, 8);

        V pl(LOOP16, 0.f), pr(LOOP16, 0.f);
        static const int ch[4][3] = {{53, 56, 60}, {49, 53, 56}, {56, 60, 63}, {51, 55, 58}};
        for (int c = 0; c < 4; c++) {
            int nn[3]; for (int k = 0; k < 3; k++) nn[k] = ch[c][k] + (s == 2 ? 12 : 0);
            darkPad(pl, pr, c * 4.0, 4.0, nn, 3, 650.f + 750.f * s, 0.28f);
        }
        norm(pl, 0.65f); norm(pr, 0.65f); putAudio(*this, 3, s, &pl, &pr, 16);
    }

    // MIDI-клипы в F minor
    { std::vector<float> n0, n1, n2;
      for (int k = 0; k < 8; k++) n0.insert(n0.end(), {k * 2.0f, 1.5f, 29.f, 105.f});
      for (int k = 0; k < 16; k++) { int p = (k % 4 == 2) ? 32 : 29; n1.insert(n1.end(), {k * 1.0f, 0.75f, (float)p, 110.f}); }
      static const int bassSeq[8] = {29, 29, 32, 34, 29, 36, 37, 39};
      for (int k = 0; k < 32; k++) n2.insert(n2.end(), {k * 0.5f, 0.4f, (float)bassSeq[k % 8], k % 2 == 0 ? 120.f : 90.f});
      notes(*this, 4, 0, n0, 16); notes(*this, 4, 1, n1, 16); notes(*this, 4, 2, n2, 16); }

    { std::vector<float> a, b, c;
      for (int k = 0; k < 16; k++) if (k % 4 == 0) a.insert(a.end(), {k * 1.0f, 0.25f, 36.f, 110.f});
      for (int bar = 0; bar < 4; bar++) {
          float o = bar * 4.0f;
          b.insert(b.end(), {o + 0.0f, 0.25f, 36.f, 120.f}); b.insert(b.end(), {o + 2.5f, 0.25f, 36.f, 115.f});
          b.insert(b.end(), {o + 1.0f, 0.25f, 38.f, 115.f}); b.insert(b.end(), {o + 3.0f, 0.25f, 38.f, 115.f});
      }
      for (int bar = 0; bar < 4; bar++) {
          float o = bar * 4.0f;
          c.insert(c.end(), {o + 0.0f, 0.25f, 36.f, 125.f}); c.insert(c.end(), {o + 2.5f, 0.25f, 36.f, 120.f});
          c.insert(c.end(), {o + 1.0f, 0.25f, 38.f, 120.f}); c.insert(c.end(), {o + 3.0f, 0.25f, 38.f, 120.f});
          for (int q = 0; q < 8; q++) c.insert(c.end(), {o + q * 0.5f, 0.12f, 42.f, q % 2 == 0 ? 105.f : 70.f});
      }
      notes(*this, 5, 0, a, 16); notes(*this, 5, 1, b, 16); notes(*this, 5, 2, c, 16); }

    { static const int ch[4][4] = {{53, 56, 60, 65}, {49, 53, 56, 61}, {56, 60, 63, 68}, {51, 55, 58, 63}};
      for (int s = 0; s < 3; s++) {
          std::vector<float> a;
          for (int k = 0; k < 64; k++) {
              int c = k / 16, i = (s == 0) ? (k % 4) : ((k % 8 < 4) ? k % 4 : 3 - k % 4);
              a.insert(a.end(), {k * 0.25f, 0.2f, (float)(ch[c][i] + (s == 2 ? 12 : 0)), k % 4 == 0 ? 105.f : 80.f});
          }
          notes(*this, 6, s, a, 16);
      }
    }

    setInstrument(4, 1); setInstrument(5, 4); setInstrument(6, 3);
    cmd(OP_INST_SET, 4, 7, 0, 0.45f, 0); cmd(OP_INST_SET, 4, 15, 0, 0.8f, 0);
    cmd(OP_INST_SET, 6, 15, 0, 0.6f, 0);
    setEffect(7, 0, 1); setEffect(7, 1, 3); cmd(OP_FX_SET, 7, 1, 0, 0.22f, 0); cmd(OP_FX_SET, 7, 1, 4, 0.45f, 0);
    setEffect(2, 0, 0); cmd(OP_FX_SET, 2, 0, 0, 0.65f, 0);
    cmd(OP_MOD_SET, 2, 0, 0, 1, 0); cmd(OP_MOD_SET, 2, 0, 1, 0.35f, 0); cmd(OP_MOD_SET, 2, 0, 3, 1, 0);
    cmd(OP_ROUTE_SET, 2, 0, 0 | (6 << 2) | (0 << 5) | (0 << 7), 0.32f, 0);
    setEffect(3, 0, 5); setEffect(3, 1, 12); cmd(OP_FX_SET, 3, 1, 1, 0.4f, 0);
    cmd(OP_TRK_SET, 3, 2, 0, 0.4f, 0); cmd(OP_TRK_SET, 1, 3, 0, 0.25f, 0); cmd(OP_TRK_SET, 6, 3, 0, 0.3f, 0);
    cmd(OP_TRK_SET, 3, 0, 0, 0.7f, 0); cmd(OP_TRK_SET, 4, 0, 0, 0.75f, 0); cmd(OP_TRK_SET, 6, 0, 0, 0.7f, 0); cmd(OP_TRK_SET, 5, 0, 0, 0.85f, 0);
    cmd(OP_BPM, 0, 0, 0, 175.f, 0);
    sceneCount = 5;
    cmd(OP_CLIP_SET, 1, 0, 9, (float)ACT_NEXT, 0); cmd(OP_CLIP_SET, 1, 0, 12, 2.f, 0);
    cmd(OP_CLIP_SET, 3, 0, 7, (float)LG_SYNCED, 0);
}

}  // namespace mdaw
