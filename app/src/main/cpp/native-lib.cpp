// native-lib.cpp - аудиопоток Oboe (ввод/вывод 48 кГц) и JNI-мост.
#include <jni.h>
#include <oboe/Oboe.h>
#include <android/log.h>
#include <atomic>
#include <memory>
#include <mutex>
#include <vector>
#include "Engine.h"
#include "Strudel.h"

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "MiniDAW", __VA_ARGS__)

namespace {

using namespace mdaw;

class AudioIO : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    Engine eng;
    std::shared_ptr<oboe::AudioStream> out, in;
    std::unique_ptr<oboe::LatencyTuner> tuner;
    std::mutex ioMx;
    std::vector<float> inBuf;
    int inCh = 1;
    std::atomic<bool> wantIn{false};
    std::atomic<int> inErrs{0};

    void openInputLocked() {
        if (in) return;
        oboe::AudioStreamBuilder ib;
        ib.setDirection(oboe::Direction::Input)->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Shared)->setFormat(oboe::AudioFormat::Float)
            ->setSampleRate(SR)->setChannelCount(1);
        if (ib.openStream(in) == oboe::Result::OK) {
            inCh = in->getChannelCount();
            inBuf.assign(4096 * std::max(1, inCh), 0.f);
            in->requestStart();
            LOGI("Input stream opened: ch=%d", inCh);
        } else {
            in.reset();
        }
    }

    void closeInputLocked() {
        if (!in) return;
        in->requestStop(); in->close(); in.reset();
        LOGI("Input stream closed");
    }

    void setInputEnabled(bool on) {
        wantIn.store(on, std::memory_order_release);
        std::lock_guard<std::mutex> lk(ioMx);
        if (on) openInputLocked(); else closeInputLocked();
    }

    bool start(bool /*canRec*/) {
        std::lock_guard<std::mutex> lk(ioMx);
        if (out) return true;
        oboe::AudioStreamBuilder ob;
        ob.setDirection(oboe::Direction::Output)->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(oboe::SharingMode::Shared)->setFormat(oboe::AudioFormat::Float)
            ->setSampleRate(SR)->setChannelCount(2)->setDataCallback(this)->setErrorCallback(this);
        auto r = ob.openStream(out);
        if (r != oboe::Result::OK) { LOGI("Out open failed: %s", oboe::convertToText(r)); return false; }
        int burst = out->getFramesPerBurst();
        out->setBufferSizeInFrames(burst * 4);
        tuner = std::make_unique<oboe::LatencyTuner>(*out);
        LOGI("Out stream: sr=%d burst=%d buf=%d", out->getSampleRate(), burst, out->getBufferSizeInFrames());
        if (wantIn.load(std::memory_order_acquire)) openInputLocked();
        return out->requestStart() == oboe::Result::OK;
    }

    void stop() {
        std::lock_guard<std::mutex> lk(ioMx);
        closeInputLocked();
        if (out) { out->requestStop(); out->close(); out.reset(); }
    }

    void ensureInput() {
        if (!wantIn.load(std::memory_order_acquire)) return;
        std::lock_guard<std::mutex> lk(ioMx);
        if (in && in->getState() == oboe::StreamState::Disconnected) closeInputLocked();
        if (!in && wantIn.load(std::memory_order_acquire)) openInputLocked();
    }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream*, void* audioData, int32_t frames) override {
        if (tuner) tuner->tune();
        const float* inPtr = nullptr;
        if (in && wantIn.load(std::memory_order_acquire) && in->getState() == oboe::StreamState::Started) {
            int need = frames * inCh;
            if ((int)inBuf.size() >= need) {
                auto rr = in->read(inBuf.data(), frames, 0);
                if (rr && rr.value() > 0) {
                    if (rr.value() < frames) std::memset(inBuf.data() + rr.value() * inCh, 0, sizeof(float) * (frames - rr.value()) * inCh);
                    inPtr = inBuf.data();
                } else if (!rr) {
                    inErrs.fetch_add(1, std::memory_order_relaxed);
                }
            }
        }
        eng.process((float*)audioData, frames, inPtr, inCh);
        return oboe::DataCallbackResult::Continue;
    }

    void onErrorAfterClose(oboe::AudioStream*, oboe::Result) override { start(false); }
};

AudioIO g;

}  // namespace
extern "C" {

#define JNI_FN(name) JNIEXPORT JNICALL Java_com_minidaw_app_Native_##name

jboolean JNI_FN(nativeStart)(JNIEnv*, jclass, jboolean rec) { return g.start(rec) ? JNI_TRUE : JNI_FALSE; }
void JNI_FN(nativeStop)(JNIEnv*, jclass) { g.stop(); }
void JNI_FN(nativeSetInput)(JNIEnv*, jclass, jboolean on) { g.setInputEnabled(on); }
void JNI_FN(nativeCheckInput)(JNIEnv*, jclass) { g.ensureInput(); }
jint JNI_FN(nativeXRuns)(JNIEnv*, jclass) { auto s = g.out; return s ? s->getXRunCount().value() : 0; }
jint JNI_FN(nativeScrubs)(JNIEnv*, jclass) { return g.eng.scrubCount.load(); }
void JNI_FN(buildDemo)(JNIEnv*, jclass) { g.eng.buildDemo(); }

void JNI_FN(cmd)(JNIEnv*, jclass, jint op, jint a, jint b, jint c, jfloat f1, jfloat f2) { g.eng.cmd(op, a, b, c, f1, f2); }

void JNI_FN(snapshot)(JNIEnv* env, jclass, jfloatArray arr) {
    jfloat* p = env->GetFloatArrayElements(arr, nullptr);
    if (p) { g.eng.snapshot(p); env->ReleaseFloatArrayElements(arr, p, 0); }
}

jboolean JNI_FN(setClipAudio)(JNIEnv* env, jclass, jint t, jint s, jfloatArray data, jint frames, jint ch, jint rate, jfloat bars) {
    jfloat* p = env->GetFloatArrayElements(data, nullptr);
    bool ok = p && g.eng.setClipAudio(t, s, p, frames, ch, rate, bars);
    if (p) env->ReleaseFloatArrayElements(data, p, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

jboolean JNI_FN(setClipNotes)(JNIEnv* env, jclass, jint t, jint s, jfloatArray data, jint count, jfloat len) {
    jfloat* p = data ? env->GetFloatArrayElements(data, nullptr) : nullptr;
    bool ok = g.eng.setClipNotes(t, s, p, count, len);
    if (p) env->ReleaseFloatArrayElements(data, p, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

jint JNI_FN(getNotes)(JNIEnv* env, jclass, jint t, jint s, jfloatArray out) {
    jsize cap = env->GetArrayLength(out);
    jfloat* p = env->GetFloatArrayElements(out, nullptr);
    int n = p ? g.eng.getNotes(t, s, p, cap) : 0;
    if (p) env->ReleaseFloatArrayElements(out, p, 0);
    return n;
}

jboolean JNI_FN(getClipInfo)(JNIEnv* env, jclass, jint t, jint s, jfloatArray out) {
    jfloat* p = env->GetFloatArrayElements(out, nullptr);
    bool ok = p && g.eng.getClipInfo(t, s, p);
    if (p) env->ReleaseFloatArrayElements(out, p, 0);
    return ok ? JNI_TRUE : JNI_FALSE;
}

jboolean JNI_FN(duplicateClip)(JNIEnv*, jclass, jint t, jint s, jint t2, jint s2) { return g.eng.duplicateClip(t, s, t2, s2) ? JNI_TRUE : JNI_FALSE; }
void JNI_FN(captureScene)(JNIEnv*, jclass, jint dst) { g.eng.captureScene(dst); }

jboolean JNI_FN(trackCfg)(JNIEnv* env, jclass, jint t, jfloatArray out) {
    jfloat* p = env->GetFloatArrayElements(out, nullptr);
    bool ok = p && g.eng.getTrackCfg(t, p);
    if (p) env->ReleaseFloatArrayElements(out, p, 0);
    return ok ? JNI_TRUE : JNI_FALSE;
}

void JNI_FN(projectCfg)(JNIEnv* env, jclass, jfloatArray out) {
    jfloat* p = env->GetFloatArrayElements(out, nullptr);
    if (p) { g.eng.getProjectCfg(p); env->ReleaseFloatArrayElements(out, p, 0); }
}

jboolean JNI_FN(setInstrument)(JNIEnv*, jclass, jint t, jint type) { return g.eng.setInstrument(t, type) ? JNI_TRUE : JNI_FALSE; }
jboolean JNI_FN(setEffect)(JNIEnv*, jclass, jint t, jint slot, jint type) { return g.eng.setEffect(t, slot, type) ? JNI_TRUE : JNI_FALSE; }

jboolean JNI_FN(setInstrumentSample)(JNIEnv* env, jclass, jint t, jfloatArray data, jint frames, jint ch, jint rate, jint root) {
    jfloat* p = env->GetFloatArrayElements(data, nullptr);
    bool ok = p && g.eng.setInstrumentSample(t, p, frames, ch, rate, root);
    if (p) env->ReleaseFloatArrayElements(data, p, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

void JNI_FN(armBuffer)(JNIEnv*, jclass, jint t) { g.eng.armBuffer(t); }

jint JNI_FN(exportToFd)(JNIEnv*, jclass, jint fd, jint source, jint srcTrack, jint startScene, jdouble beats, jdouble tailSec, jboolean preFader, jboolean ignoreMute, jint bits, jboolean dither, jboolean norm) {
    RenderJob j{source, srcTrack, startScene, beats, tailSec, preFader == JNI_TRUE, ignoreMute == JNI_TRUE, bits, dither == JNI_TRUE, norm == JNI_TRUE};
    return g.eng.renderToFd(j, fd);
}

jint JNI_FN(bounce)(JNIEnv*, jclass, jint source, jint srcTrack, jint startScene, jdouble beats, jdouble tailSec, jboolean preFader, jint dstTrack, jint dstSlot) {
    RenderJob j{source, srcTrack, startScene, beats, tailSec, preFader == JNI_TRUE, false, 24, false, false};
    return g.eng.bounceToClip(j, dstTrack, dstSlot);
}

void JNI_FN(cancelRender)(JNIEnv*, jclass) { g.eng.cancel.store(true); }

jstring JNI_FN(evalStrudel)(JNIEnv* env, jclass, jstring jcode, jfloatArray meta, jfloatArray notesOut) {
    const char* c = env->GetStringUTFChars(jcode, nullptr);
    std::string code = c ? c : "";
    if (c) env->ReleaseStringUTFChars(jcode, c);
    auto R = strudel::compile(code);
    jfloat* m = env->GetFloatArrayElements(meta, nullptr);
    if (m) {
        m[0] = R.ok ? 1.f : 0.f; m[1] = R.lenBeats; m[2] = (float)R.voice; m[3] = (float)R.shape; m[4] = R.gain;
        m[5] = R.lpf; m[6] = R.hpf; m[7] = R.lpfMod ? 1.f : 0.f; m[8] = R.modLo; m[9] = R.modHi; m[10] = R.modCycles; m[11] = (float)R.modShape;
        m[12] = (float)R.notes.size();
        env->ReleaseFloatArrayElements(meta, m, 0);
    }
    jsize cap = env->GetArrayLength(notesOut) / 6;
    jfloat* np = env->GetFloatArrayElements(notesOut, nullptr);
    if (np) {
        int n = std::min<int>((int)R.notes.size(), cap);
        for (int i = 0; i < n; i++) {
            np[i * 6] = R.notes[i].start; np[i * 6 + 1] = R.notes[i].len; np[i * 6 + 2] = (float)R.notes[i].pitch;
            np[i * 6 + 3] = (float)R.notes[i].vel; np[i * 6 + 4] = (float)R.notes[i].srcS; np[i * 6 + 5] = (float)R.notes[i].srcE;
        }
        env->ReleaseFloatArrayElements(notesOut, np, 0);
    }
    return env->NewStringUTF(R.error.c_str());
}

void JNI_FN(analyzerSetEnabled)(JNIEnv*, jclass, jboolean on) { g.eng.analyzerOn.store(on == JNI_TRUE, std::memory_order_relaxed); }

void JNI_FN(analyzerStats)(JNIEnv* env, jclass, jfloatArray out) {
    jfloat* p = env->GetFloatArrayElements(out, nullptr);
    if (p) { g.eng.analyzerStats(p); env->ReleaseFloatArrayElements(out, p, 0); }
}
void JNI_FN(analyzerScope)(JNIEnv* env, jclass, jfloatArray l, jfloatArray r, jint n) {
    jfloat* lp = env->GetFloatArrayElements(l, nullptr); jfloat* rp = env->GetFloatArrayElements(r, nullptr);
    if (lp && rp) g.eng.analyzerScope(lp, rp, n);
    if (lp) env->ReleaseFloatArrayElements(l, lp, 0); if (rp) env->ReleaseFloatArrayElements(r, rp, 0);
}
void JNI_FN(analyzerReset)(JNIEnv*, jclass) { g.eng.analyzerReset(); }

jboolean JNI_FN(splitStems)(JNIEnv* env, jclass, jint t, jint s, jintArray dst) {
    jint* p = env->GetIntArrayElements(dst, nullptr);
    bool ok = p && g.eng.splitStems(t, s, p);
    if (p) env->ReleaseIntArrayElements(dst, p, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}
jint JNI_FN(waveform)(JNIEnv* env, jclass, jint t, jint s, jint bins, jfloatArray out) {
    jfloat* p = env->GetFloatArrayElements(out, nullptr);
    int n = p ? g.eng.waveform(t, s, bins, p) : 0;
    if (p) env->ReleaseFloatArrayElements(out, p, 0);
    return n;
}
jboolean JNI_FN(setArrangement)(JNIEnv* env, jclass, jfloatArray pl, jint nP, jfloatArray ln, jint lf) {
    jfloat* pp = env->GetFloatArrayElements(pl, nullptr); jfloat* lp = env->GetFloatArrayElements(ln, nullptr);
    bool ok = pp && lp && g.eng.setArrangement(pp, nP, lp, lf);
    if (pp) env->ReleaseFloatArrayElements(pl, pp, JNI_ABORT); if (lp) env->ReleaseFloatArrayElements(ln, lp, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}
void JNI_FN(setArrExportStart)(JNIEnv*, jclass, jdouble b) { g.eng.arrExportStart.store(b); }
jint JNI_FN(pollArrEvents)(JNIEnv* env, jclass, jfloatArray out) {
    jfloat* p = env->GetFloatArrayElements(out, nullptr);
    int n = p ? g.eng.pollArrEvents(p, env->GetArrayLength(out) / 3) : 0;
    if (p) env->ReleaseFloatArrayElements(out, p, 0);
    return n;
}

jboolean JNI_FN(sectionPut)(JNIEnv* env, jclass, jint idx, jstring name, jint parent, jint variantOf, jint flags, jfloat bpmScale, jfloatArray pl, jint nP) {
    if (!name) return JNI_FALSE;
    const char* nm = env->GetStringUTFChars(name, nullptr);
    jfloat* pp = pl ? env->GetFloatArrayElements(pl, nullptr) : nullptr;
    if (nm) {
        SecNode* n = new SecNode();
        std::strncpy(n->name, nm, 31);
        n->parent = parent; n->variantOf = variantOf; n->flags = (uint8_t)flags; n->bpmScale = bpmScale;
        if (pp) {
            int k = 0, m = nP < 0 ? 0 : nP;
            for (int i = 0; i < m && k < SEC_MAX_PLACE; i++) {
                int t = (int)pp[i * 4], s = (int)pp[i * 4 + 1];
                float st = pp[i * 4 + 2], ln = pp[i * 4 + 3];
                if (t < 0 || t >= MAX_TRACKS || s < 0 || s >= MAX_SCENES || ln <= 0.f || st < 0.f) continue;
                n->pl[k].track = t; n->pl[k].scene = s; n->pl[k].start = st; n->pl[k].len = ln; k++;
            }
            n->nPlace = k;
        }
        g.eng.cmd(OP_SEC_PUT, idx, 0, 0, 0.f, 0.f, n);
    }
    if (nm) env->ReleaseStringUTFChars(name, nm);
    if (pp) env->ReleaseFloatArrayElements(pl, pp, JNI_ABORT);
    return nm ? JNI_TRUE : JNI_FALSE;
}
jboolean JNI_FN(sectionDelete)(JNIEnv*, jclass, jint idx) { g.eng.cmd(OP_SEC_DELETE, idx, 0, 0, 0, 0); return JNI_TRUE; }
jboolean JNI_FN(sectionLaunch)(JNIEnv*, jclass, jint idx, jboolean imm) { g.eng.cmd(OP_SEC_LAUNCH, idx, imm ? 1 : 0, 0, 0, 0); return JNI_TRUE; }
jboolean JNI_FN(sectionBranch)(JNIEnv*, jclass, jint idx) { g.eng.cmd(OP_SEC_BRANCH, idx, 0, 0, 0, 0); return JNI_TRUE; }
jboolean JNI_FN(sectionQueue)(JNIEnv*, jclass, jint idx) { g.eng.cmd(OP_SEC_QUEUE, idx, 0, 0, 0, 0); return JNI_TRUE; }
jint JNI_FN(sectionsList)(JNIEnv* env, jclass, jfloatArray out) {
    jfloat* p = env->GetFloatArrayElements(out, nullptr);
    int n = p ? g.eng.secPack(p, env->GetArrayLength(out)) : 0;
    if (p) env->ReleaseFloatArrayElements(out, p, 0);
    return n;
}
jint JNI_FN(sectionName)(JNIEnv* env, jclass, jint idx, jbyteArray buf) {
    char tmp[32];
    int n = g.eng.secName(idx, tmp, 32);
    if (n > 0 && env->GetArrayLength(buf) > 0) {
        int m = std::min(n + 1, env->GetArrayLength(buf));
        env->SetByteArrayRegion(buf, 0, m, (const jbyte*)tmp);
    }
    return n;
}

}  // extern "C"
