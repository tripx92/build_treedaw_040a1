// treedaw_api.h - плоский C API для внешних оболочек, тестов и CLI.
#pragma once
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct td_engine td_engine;

td_engine* td_create(int load_demo);
void td_destroy(td_engine* e);

void td_process(td_engine* e, float* out_stereo, int frames, const float* in, int in_ch);
void td_cmd(td_engine* e, int op, int a, int b, int c, float f1, float f2);
void td_snapshot(td_engine* e, float* out_snap);

int td_set_clip_audio(td_engine* e, int t, int s, const float* interleaved, int frames, int ch, int rate, float bars);
int td_set_clip_notes(td_engine* e, int t, int s, const float* data, int count, float len_beats);
int td_get_notes(td_engine* e, int t, int s, float* out, int cap_floats);
int td_get_clip_info(td_engine* e, int t, int s, float* out_24);
int td_duplicate_clip(td_engine* e, int t, int s, int t2, int s2);
void td_capture_scene(td_engine* e, int dst);

int td_track_cfg(td_engine* e, int t, float* out_176);
void td_project_cfg(td_engine* e, float* out_64);
int td_set_instrument(td_engine* e, int t, int type);
int td_set_effect(td_engine* e, int t, int slot, int type);
int td_set_instrument_sample(td_engine* e, int t, const float* interleaved, int frames, int ch, int rate, int root);
void td_arm_buffer(td_engine* e, int t);

int td_waveform(td_engine* e, int t, int s, int bins, float* out);
int td_split_stems(td_engine* e, int t, int s, const int* dst4);
int td_set_arrangement(td_engine* e, const float* places, int n_places, const float* lanes, int lane_floats);
int td_poll_arr_events(td_engine* e, float* out, int max_ev);
int td_section_put(td_engine* e, int idx, const char* name, int parent, int variant_of, int flags, float bpm_scale, const float* places, int n_places);
int td_section_delete(td_engine* e, int idx);
int td_section_launch(td_engine* e, int idx, int immediate);
int td_section_branch(td_engine* e, int idx);
int td_section_queue(td_engine* e, int idx);
int td_sections_list(td_engine* e, float* out, int cap);
int td_section_name(td_engine* e, int idx, char* buf, int cap);

void td_analyzer_set_enabled(td_engine* e, int on);
void td_analyzer_stats(td_engine* e, float* out_4);
void td_analyzer_scope(td_engine* e, float* l, float* r, int n);
void td_analyzer_reset(td_engine* e);

int td_export_fd(td_engine* e, int fd, int source, int src_track, int start_scene, double beats, double tail_sec, int pre_fader, int ignore_mute, int bits, int dither, int norm);
int td_bounce(td_engine* e, int source, int src_track, int start_scene, double beats, double tail_sec, int pre_fader, int dst_track, int dst_slot);
void td_cancel_render(td_engine* e);

int td_eval_strudel(const char* code, float* meta_16, float* notes_out, int max_notes, char* err_out, int err_cap);
int td_param_count(int scope);
int td_param_format(int scope, int idx, float value, char* buf, int cap);
const char* td_param_name(int scope, int idx);
const char* td_param_hint(int scope, int idx);

#ifdef __cplusplus
}
#endif
