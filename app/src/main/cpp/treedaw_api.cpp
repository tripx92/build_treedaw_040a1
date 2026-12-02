// treedaw_api.cpp - реализация плоского C API поверх mdaw::Engine.
#include "treedaw_api.h"
#include "Engine.h"
#include "Params.h"
#include "Strudel.h"
#include <cstdio>
#include <cstring>

struct td_engine { mdaw::Engine eng; };

extern "C" {

td_engine* td_create(int load_demo) {
    auto* e = new td_engine();
    if (load_demo) e->eng.buildDemo();
    return e;
}
void td_destroy(td_engine* e) { delete e; }

void td_process(td_engine* e, float* out, int frames, const float* in, int in_ch) { if (e) e->eng.process(out, frames, in, in_ch); }
void td_cmd(td_engine* e, int op, int a, int b, int c, float f1, float f2) { if (e) e->eng.cmd(op, a, b, c, f1, f2); }
void td_snapshot(td_engine* e, float* out) { if (e) e->eng.snapshot(out); }

int td_set_clip_audio(td_engine* e, int t, int s, const float* d, int f, int ch, int r, float b) { return e && e->eng.setClipAudio(t, s, d, f, ch, r, b); }
int td_set_clip_notes(td_engine* e, int t, int s, const float* d, int c, float l) { return e && e->eng.setClipNotes(t, s, d, c, l); }
int td_get_notes(td_engine* e, int t, int s, float* o, int cap) { return e ? e->eng.getNotes(t, s, o, cap) : 0; }
int td_get_clip_info(td_engine* e, int t, int s, float* o) { return e && e->eng.getClipInfo(t, s, o); }
int td_duplicate_clip(td_engine* e, int t, int s, int t2, int s2) { return e && e->eng.duplicateClip(t, s, t2, s2); }
void td_capture_scene(td_engine* e, int dst) { if (e) e->eng.captureScene(dst); }

int td_track_cfg(td_engine* e, int t, float* o) { return e && e->eng.getTrackCfg(t, o); }
void td_project_cfg(td_engine* e, float* o) { if (e) e->eng.getProjectCfg(o); }
int td_set_instrument(td_engine* e, int t, int type) { return e && e->eng.setInstrument(t, type); }
int td_set_effect(td_engine* e, int t, int slot, int type) { return e && e->eng.setEffect(t, slot, type); }
int td_set_instrument_sample(td_engine* e, int t, const float* d, int f, int ch, int r, int root) { return e && e->eng.setInstrumentSample(t, d, f, ch, r, root); }
void td_arm_buffer(td_engine* e, int t) { if (e) e->eng.armBuffer(t); }

int td_waveform(td_engine* e, int t, int s, int bins, float* o) { return e ? e->eng.waveform(t, s, bins, o) : 0; }
int td_split_stems(td_engine* e, int t, int s, const int* dst4) { return e && e->eng.splitStems(t, s, dst4); }
int td_set_arrangement(td_engine* e, const float* pl, int nP, const float* ln, int lf) { return e && e->eng.setArrangement(pl, nP, ln, lf); }
int td_poll_arr_events(td_engine* e, float* o, int max_ev) { return e ? e->eng.pollArrEvents(o, max_ev) : 0; }

int td_section_put(td_engine* e, int idx, const char* name, int parent, int variant_of, int flags, float bpm_scale, const float* places, int n_places) {
    if (!e || !name) return 0;
    mdaw::SecNode* n = new mdaw::SecNode();
    std::strncpy(n->name, name, 31); n->name[31] = 0;
    n->parent = parent; n->variantOf = variant_of; n->flags = (uint8_t)flags; n->bpmScale = bpm_scale;
    if (places) {
        int k = 0;
        for (int i = 0; i < n_places && k < mdaw::SEC_MAX_PLACE; i++) {
            int t = (int)places[i * 4], s = (int)places[i * 4 + 1];
            float st = places[i * 4 + 2], ln = places[i * 4 + 3];
            if (t < 0 || t >= mdaw::MAX_TRACKS || s < 0 || s >= mdaw::MAX_SCENES || ln <= 0.f || st < 0.f) continue;
            n->pl[k].track = t; n->pl[k].scene = s; n->pl[k].start = st; n->pl[k].len = ln; k++;
        }
        n->nPlace = k;
    }
    e->eng.cmd(mdaw::OP_SEC_PUT, idx, 0, 0, 0.f, 0.f, n);
    return 1;
}
int td_section_delete(td_engine* e, int idx) { if (e) e->eng.cmd(mdaw::OP_SEC_DELETE, idx, 0, 0, 0, 0); return e ? 1 : 0; }
int td_section_launch(td_engine* e, int idx, int immediate) { if (e) e->eng.cmd(mdaw::OP_SEC_LAUNCH, idx, immediate, 0, 0, 0); return e ? 1 : 0; }
int td_section_branch(td_engine* e, int idx) { if (e) e->eng.cmd(mdaw::OP_SEC_BRANCH, idx, 0, 0, 0, 0); return e ? 1 : 0; }
int td_section_queue(td_engine* e, int idx) { if (e) e->eng.cmd(mdaw::OP_SEC_QUEUE, idx, 0, 0, 0, 0); return e ? 1 : 0; }
int td_sections_list(td_engine* e, float* out, int cap) { return e && out ? e->eng.secPack(out, cap) : 0; }
int td_section_name(td_engine* e, int idx, char* buf, int cap) { return e && buf ? e->eng.secName(idx, buf, cap) : 0; }

void td_analyzer_set_enabled(td_engine* e, int on) { if (e) e->eng.analyzerOn.store(on != 0); }
void td_analyzer_stats(td_engine* e, float* o) { if (e) e->eng.analyzerStats(o); }
void td_analyzer_scope(td_engine* e, float* l, float* r, int n) { if (e) e->eng.analyzerScope(l, r, n); }
void td_analyzer_reset(td_engine* e) { if (e) e->eng.analyzerReset(); }

int td_export_fd(td_engine* e, int fd, int src, int st, int ss, double b, double tail, int pre, int ign, int bits, int dith, int norm) {
    if (!e) return -1;
    mdaw::RenderJob j{src, st, ss, b, tail, pre != 0, ign != 0, bits, dith != 0, norm != 0};
    return e->eng.renderToFd(j, fd);
}
int td_bounce(td_engine* e, int src, int st, int ss, double b, double tail, int pre, int dt, int ds) {
    if (!e) return -1;
    mdaw::RenderJob j{src, st, ss, b, tail, pre != 0, false, 24, false, false};
    return e->eng.bounceToClip(j, dt, ds);
}
void td_cancel_render(td_engine* e) { if (e) e->eng.cancel.store(true); }

int td_eval_strudel(const char* code, float* m, float* notes, int max_n, char* err, int err_cap) {
    auto R = strudel::compile(code ? code : "");
    if (m) {
        m[0] = R.ok ? 1.f : 0.f; m[1] = R.lenBeats; m[2] = (float)R.voice; m[3] = (float)R.shape; m[4] = R.gain;
        m[5] = R.lpf; m[6] = R.hpf; m[7] = R.lpfMod ? 1.f : 0.f; m[8] = R.modLo; m[9] = R.modHi; m[10] = R.modCycles; m[11] = (float)R.modShape;
        m[12] = (float)R.notes.size();
    }
    if (notes && max_n > 0) {
        int n = std::min<int>((int)R.notes.size(), max_n);
        for (int i = 0; i < n; i++) {
            notes[i * 6] = R.notes[i].start; notes[i * 6 + 1] = R.notes[i].len; notes[i * 6 + 2] = (float)R.notes[i].pitch;
            notes[i * 6 + 3] = (float)R.notes[i].vel; notes[i * 6 + 4] = (float)R.notes[i].srcS; notes[i * 6 + 5] = (float)R.notes[i].srcE;
        }
    }
    if (err && err_cap > 0) std::snprintf(err, err_cap, "%s", R.error.c_str());
    return R.ok ? 1 : 0;
}

int td_param_count(int scope) { return mdaw::params::count(scope); }
int td_param_format(int scope, int idx, float v, char* buf, int cap) {
    const auto* d = mdaw::params::find(scope, idx);
    return d && buf && cap > 0 ? mdaw::params::format(*d, v, buf, cap) : 0;
}
const char* td_param_name(int scope, int idx) { const auto* d = mdaw::params::find(scope, idx); return d ? d->name : ""; }
const char* td_param_hint(int scope, int idx) { const auto* d = mdaw::params::find(scope, idx); return d ? d->hint : ""; }

}  // extern "C"
