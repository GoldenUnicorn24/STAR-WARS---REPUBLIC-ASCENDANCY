// The bridge between the game and llama.cpp. It reads one model from an open file and writes text. It opens nothing itself, knows no path and no network,
// and it runs in a process of its own without any right, see NpcModelService.
#include <jni.h>
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdio>
#include <mutex>
#include <string>
#include <unistd.h>
#include <vector>
#include "llama.h"

namespace {
struct Engine { llama_model * model = nullptr; llama_context * ctx = nullptr; std::atomic<bool> stop{false}; int64_t first = 0, last = 0; int written = 0, read = 0; std::vector<llama_token> kept; };
std::mutex one;

std::string text(JNIEnv * env, jbyteArray a) { jsize n = env->GetArrayLength(a); std::string s(n, '\0'); env->GetByteArrayRegion(a, 0, n, reinterpret_cast<jbyte *>(&s[0])); return s; }
void quiet(ggml_log_level, const char *, void *) {}
bool halted(void * data) { return static_cast<Engine *>(data)->stop.load(); }
void drop(Engine * e) { if (!e) return; if (e->ctx) llama_free(e->ctx); if (e->model) llama_model_free(e->model); delete e; }
}

extern "C" JNIEXPORT jlong JNICALL Java_ascendancy_app_npc_NativeModel_load(JNIEnv *, jobject, jint fd, jint context, jint threads) {
    std::lock_guard<std::mutex> lock(one);
    static bool ready = false; if (!ready) { llama_log_set(quiet, nullptr); llama_backend_init(); ready = true; }
    FILE * file = fdopen(fd, "rb"); if (!file) { close(fd); return 0; }
    auto * e = new Engine();
    llama_model_params mp = llama_model_default_params(); mp.n_gpu_layers = 0; mp.load_mode = LLAMA_LOAD_MODE_MMAP;
    e->model = llama_model_load_from_file_ptr(file, mp); fclose(file);
    if (!e->model) { drop(e); return 0; }
    llama_context_params cp = llama_context_default_params(); cp.n_ctx = context; cp.n_batch = 256; cp.n_ubatch = 256; cp.n_threads = threads; cp.n_threads_batch = threads;
    e->ctx = llama_init_from_model(e->model, cp);
    if (!e->ctx) { drop(e); return 0; }
    llama_set_abort_callback(e->ctx, halted, e);
    return reinterpret_cast<jlong>(e);
}

/** How likely the model itself finds the token it has just chosen, before temperature and repetition count. */
static double likely(const float * l, int n, llama_token k) { float top = l[0]; for (int i = 1; i < n; i++) if (l[i] > top) top = l[i]; double sum = 0; for (int i = 0; i < n; i++) sum += std::exp((double) (l[i] - top)); return l[k] - top - std::log(sum); }

/**
 * [parts] alternates between marks of the conversation and plain words. Only the marks may become control tokens, so nothing that was typed can pose as an instruction.
 * With [drafts] above one the question is read once and answered several times. The answers come back in the order in which the model itself trusts them, with the sign 0x1E between them. The game takes the first one that it may show.
 */
extern "C" JNIEXPORT jbyteArray JNICALL Java_ascendancy_app_npc_NativeModel_write(JNIEnv * env, jobject, jlong handle, jobjectArray parts, jint limit, jint seed, jint drafts) {
    std::lock_guard<std::mutex> lock(one);
    auto * e = reinterpret_cast<Engine *>(handle); if (!e) return nullptr;
    e->stop = false; e->written = 0; e->first = e->last = 0;
    const llama_vocab * vocab = llama_model_get_vocab(e->model); const int size = llama_vocab_n_tokens(vocab);
    std::vector<llama_token> tokens;
    for (jsize i = 0; i < env->GetArrayLength(parts); i++) {
        auto part = static_cast<jbyteArray>(env->GetObjectArrayElement(parts, i)); std::string s = text(env, part); env->DeleteLocalRef(part);
        std::vector<llama_token> some(s.size() + 8);
        int n = llama_tokenize(vocab, s.data(), (int32_t) s.size(), some.data(), (int32_t) some.size(), i == 0, i % 2 == 0); if (n < 0) return nullptr;
        tokens.insert(tokens.end(), some.begin(), some.begin() + n);
    }
    const int room = (int) llama_n_ctx(e->ctx); if (tokens.empty() || (int) tokens.size() + limit >= room) return nullptr;
    // The person has not changed since the last question, and most of the talk has not either. What is still in the memory from last time is not read again.
    auto memory = llama_get_memory(e->ctx); size_t same = 0; while (same + 1 < tokens.size() && same < e->kept.size() && tokens[same] == e->kept[same]) same++;
    e->kept.clear(); if (same == 0 || !llama_memory_seq_rm(memory, 0, (llama_pos) same, -1)) { llama_memory_clear(memory, true); same = 0; }
    e->read = (int) (tokens.size() - same);
    const int64_t start = llama_time_us();
    for (size_t at = same; at < tokens.size(); at += 256) { const int n = (int) std::min<size_t>(256, tokens.size() - at);
        if (e->stop || llama_decode(e->ctx, llama_batch_get_one(tokens.data() + at, n)) != 0) return nullptr; }
    e->kept = tokens;
    std::vector<std::pair<double, std::string>> all;
    for (int draft = 0; draft < std::max(1, (int) drafts) && !e->stop; draft++) {
        // Better one answer now than the best of three later: a slow phone writes as many as fit into six seconds.
        if (draft > 0 && llama_time_us() - start > 6000000) break;
        // Back to the end of the question. Only its last token is read again.
        if (draft > 0) { if (!llama_memory_seq_rm(memory, 0, (llama_pos) tokens.size() - 1, -1) || llama_decode(e->ctx, llama_batch_get_one(&tokens.back(), 1)) != 0) break; }
        llama_sampler * chain = llama_sampler_chain_init(llama_sampler_chain_default_params());
        llama_sampler_chain_add(chain, llama_sampler_init_penalties(size, 64, 1.1f, 0.0f, 0.0f));
        llama_sampler_chain_add(chain, llama_sampler_init_top_k(40)); llama_sampler_chain_add(chain, llama_sampler_init_top_p(0.9f, 1));
        llama_sampler_chain_add(chain, llama_sampler_init_temp(0.5f)); llama_sampler_chain_add(chain, llama_sampler_init_dist((uint32_t) (seed + draft * 7919)));
        std::string out; double trust = 0; int count = 0;
        while (count < limit && !e->stop) {
            llama_token next = llama_sampler_sample(chain, e->ctx, -1); if (e->first == 0) e->first = llama_time_us() - start;
            if (drafts > 1) trust += likely(llama_get_logits_ith(e->ctx, -1), size, next);
            count++; if (llama_vocab_is_eog(vocab, next)) break;
            char piece[256]; int n = llama_token_to_piece(vocab, next, piece, sizeof piece, 0, false); if (n > 0) out.append(piece, n);
            e->written++; if (llama_decode(e->ctx, llama_batch_get_one(&next, 1)) != 0) break;
        }
        llama_sampler_free(chain); all.emplace_back(trust / std::max(1, count), out);
    }
    e->last = llama_time_us() - start; if (e->stop) { e->kept.clear(); return nullptr; }
    std::stable_sort(all.begin(), all.end(), [](const auto & a, const auto & b) { return a.first > b.first; });
    std::string out; for (auto & a : all) { if (!out.empty()) out += '\x1e'; out += a.second; }
    jbyteArray result = env->NewByteArray((jsize) out.size()); env->SetByteArrayRegion(result, 0, (jsize) out.size(), reinterpret_cast<const jbyte *>(out.data())); return result;
}

/** Tokens read, tokens written, milliseconds to the first one, milliseconds altogether. */
extern "C" JNIEXPORT jlongArray JNICALL Java_ascendancy_app_npc_NativeModel_figures(JNIEnv * env, jobject, jlong handle) {
    auto * e = reinterpret_cast<Engine *>(handle); jlong v[4] = {0, 0, 0, 0}; if (e) { v[0] = e->read; v[1] = e->written; v[2] = e->first / 1000; v[3] = e->last / 1000; }
    jlongArray a = env->NewLongArray(4); env->SetLongArrayRegion(a, 0, 4, v); return a;
}
extern "C" JNIEXPORT void JNICALL Java_ascendancy_app_npc_NativeModel_stop(JNIEnv *, jobject, jlong handle) { if (auto * e = reinterpret_cast<Engine *>(handle)) e->stop = true; }
extern "C" JNIEXPORT void JNICALL Java_ascendancy_app_npc_NativeModel_free(JNIEnv *, jobject, jlong handle) { std::lock_guard<std::mutex> lock(one); drop(reinterpret_cast<Engine *>(handle)); }
