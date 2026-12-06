// The say-it model's bridge to llama.cpp. One model, one conversation slot: the instructions are
// read once when the model loads ("prime") and kept, so each sentence only costs its own few words.
#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <cstdio>
#include <atomic>
#include <string>
#include <vector>
#include "llama.h"

#define TAG "GoSay"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)

namespace {

struct Session {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    llama_batch_ext * batch = nullptr;
    const llama_vocab * vocab = nullptr;
    int n_prefix = 0;   // tokens of the instructions held in memory
    int n_batch = 256;
};

std::atomic<bool> g_cancel{false};
std::atomic<bool> g_backend{false};

void quiet(enum ggml_log_level level, const char * text, void *) {
    if (level == GGML_LOG_LEVEL_ERROR) __android_log_print(ANDROID_LOG_ERROR, TAG, "%s", text);
}

std::vector<llama_token> tokens(const Session * s, const std::string & text) {
    int n = -llama_tokenize(s->vocab, text.c_str(), (int32_t) text.size(), nullptr, 0, false, true);
    std::vector<llama_token> out(std::max(n, 0));
    if (n > 0 && llama_tokenize(s->vocab, text.c_str(), (int32_t) text.size(), out.data(), (int32_t) out.size(), false, true) < 0) out.clear();
    return out;
}

// Runs tokens through the model at consecutive positions from pos0, asking for an answer after the last.
// Reading the instructions is never abandoned half way ([stoppable] false): it is paid for once and kept.
bool run(Session * s, const std::vector<llama_token> & toks, int pos0, bool stoppable = true) {
    for (size_t i = 0; i < toks.size(); i += s->n_batch) {
        if (stoppable && g_cancel.load()) return false;
        const size_t n = std::min(toks.size() - i, (size_t) s->n_batch);
        llama_batch_ext_clear(s->batch);
        for (size_t j = 0; j < n; j++) {
            const int32_t idx = llama_batch_ext_add_token(s->batch, 0, toks[i + j]);
            const llama_pos pos = pos0 + (llama_pos) (i + j);
            llama_batch_ext_set_pos(s->batch, idx, &pos);
        }
        if (i + n == toks.size()) llama_batch_ext_set_output_logits(s->batch, (int32_t) n - 1, true);
        if (llama_process(s->ctx, LLAMA_PROCESS_TYPE_DECODE, s->batch) != 0) return false;
    }
    return true;
}

void release(Session * s) {
    if (!s) return;
    if (s->batch) llama_batch_ext_free(s->batch);
    if (s->ctx) llama_free(s->ctx);
    if (s->model) llama_model_free(s->model);
    delete s;
}

std::string str(JNIEnv * env, jstring j) {
    if (!j) return "";
    const char * c = env->GetStringUTFChars(j, nullptr);
    std::string out(c ? c : "");
    if (c) env->ReleaseStringUTFChars(j, c);
    return out;
}

} // namespace

extern "C" {

// Loads the model file. Returns a handle, or 0 if it couldn't be loaded.
JNIEXPORT jlong JNICALL
Java_com_gostupid_launcher_sayit_Llama_load(JNIEnv * env, jobject, jstring jpath, jint threads, jint context) {
    if (!g_backend.exchange(true)) { llama_log_set(quiet, nullptr); llama_backend_init(); }
    const std::string path = str(env, jpath);

    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    auto * s = new Session();
    s->model = llama_model_load_from_file(path.c_str(), mp);
    if (!s->model) { LOGW("couldn't load %s", path.c_str()); release(s); return 0; }
    s->vocab = llama_model_get_vocab(s->model);

    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = (uint32_t) context;
    cp.n_batch = (uint32_t) s->n_batch;
    cp.n_threads = threads;
    cp.n_threads_batch = threads;
    cp.no_perf = true;
    s->ctx = llama_init_from_model(s->model, cp);
    if (!s->ctx) { LOGW("couldn't start a context"); release(s); return 0; }
    s->batch = llama_batch_ext_init(s->ctx);
    if (!s->batch) { release(s); return 0; }
    LOGI("loaded, %d threads, context %d", threads, context);
    return (jlong) (intptr_t) s;
}

// Reads the instructions and keeps them. Reading takes a while, so the result is saved to [jcache]
// and brought straight back next time, as long as the instructions are word for word the same.
// Returns how many tokens they were, or -1.
JNIEXPORT jint JNICALL
Java_com_gostupid_launcher_sayit_Llama_prime(JNIEnv * env, jobject, jlong handle, jstring jprefix, jstring jcache) {
    auto * s = (Session *) (intptr_t) handle;
    if (!s) return -1;
    llama_memory_clear(llama_get_memory(s->ctx), true);
    s->n_prefix = 0;
    const auto toks = tokens(s, str(env, jprefix));
    if (toks.empty() || (int) toks.size() + 160 > (int) llama_n_ctx(s->ctx)) return -1;
    const std::string cache = str(env, jcache);

    FILE * have = cache.empty() ? nullptr : fopen(cache.c_str(), "rb");
    if (have) {
        fclose(have);
        std::vector<llama_token> saved(toks.size() + 1);
        size_t n_saved = 0;
        const size_t read = llama_state_seq_load_file(s->ctx, cache.c_str(), 0, saved.data(), saved.size(), &n_saved);
        if (read > 0 && n_saved == toks.size() && std::equal(toks.begin(), toks.end(), saved.begin())) {
            s->n_prefix = (int) toks.size();
            LOGI("instructions restored, %d tokens", s->n_prefix);
            return s->n_prefix;
        }
        llama_memory_clear(llama_get_memory(s->ctx), true);
    }

    if (!run(s, toks, 0, false)) { llama_memory_clear(llama_get_memory(s->ctx), true); return -1; }
    s->n_prefix = (int) toks.size();
    if (!cache.empty() && llama_state_seq_save_file(s->ctx, cache.c_str(), 0, toks.data(), toks.size()) == 0) LOGW("couldn't save the instructions");
    LOGI("instructions read, %d tokens", s->n_prefix);
    return s->n_prefix;
}

// Answers one sentence: the instructions stay, the last sentence is dropped, this one is read and
// the answer is written under the grammar. Returns the answer, or "" if cancelled or it failed.
JNIEXPORT jstring JNICALL
Java_com_gostupid_launcher_sayit_Llama_ask(JNIEnv * env, jobject, jlong handle, jstring jsuffix, jstring jgrammar, jint max_tokens) {
    auto * s = (Session *) (intptr_t) handle;
    if (!s || s->n_prefix <= 0) return env->NewStringUTF("");
    g_cancel.store(false);
    llama_memory_seq_rm(llama_get_memory(s->ctx), 0, s->n_prefix, -1);

    const auto toks = tokens(s, str(env, jsuffix));
    if (toks.empty() || s->n_prefix + (int) toks.size() + max_tokens >= (int) llama_n_ctx(s->ctx)) return env->NewStringUTF("");
    if (!run(s, toks, s->n_prefix)) return env->NewStringUTF("");

    llama_sampler * chain = llama_sampler_chain_init(llama_sampler_chain_default_params());
    const std::string grammar = str(env, jgrammar);
    llama_sampler * rules = llama_sampler_init_grammar(s->vocab, grammar.c_str(), "root");
    if (!rules) { LOGW("the grammar didn't parse"); llama_sampler_free(chain); return env->NewStringUTF(""); }
    llama_sampler_chain_add(chain, rules);
    llama_sampler_chain_add(chain, llama_sampler_init_greedy());

    std::string out;
    int pos = s->n_prefix + (int) toks.size();
    for (int i = 0; i < max_tokens && !g_cancel.load(); i++) {
        const llama_token t = llama_sampler_sample(chain, s->ctx, -1);
        if (llama_vocab_is_eog(s->vocab, t)) break;
        char buf[256];
        const int n = llama_token_to_piece(s->vocab, t, buf, sizeof(buf), 0, false);
        if (n > 0) out.append(buf, n);
        if (!run(s, std::vector<llama_token>{t}, pos++)) { out.clear(); break; }
    }
    llama_sampler_free(chain);
    if (g_cancel.load()) out.clear();
    return env->NewStringUTF(out.c_str());
}

// Stops whatever is being read or written, from any thread.
JNIEXPORT void JNICALL
Java_com_gostupid_launcher_sayit_Llama_cancel(JNIEnv *, jobject) { g_cancel.store(true); }

JNIEXPORT void JNICALL
Java_com_gostupid_launcher_sayit_Llama_free(JNIEnv *, jobject, jlong handle) { release((Session *) (intptr_t) handle); }

} // extern "C"
