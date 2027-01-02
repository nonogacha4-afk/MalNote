#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

#define LOG_TAG "MalNoteLLM"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr int kBatchSize = 256;
constexpr int kRepeatWindow = 64;
constexpr float kRepeatPenalty = 1.08f;

struct LlmHandle {
    std::mutex mu;
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    int nCtx = 4096;

    bool init(const std::string &modelPath, int numThreads, int ctxSize) {
        llama_log_set([](ggml_log_level level, const char *msg, void *) {
            if (level >= GGML_LOG_LEVEL_ERROR) {
                LOGE("llama: %s", msg);
            }
        }, nullptr);
        llama_backend_init();

        auto mp = llama_model_default_params();
        mp.n_gpu_layers = 0;
        model = llama_model_load_from_file(modelPath.c_str(), mp);
        if (!model) {
            LOGE("Failed to load LLM GGUF: %s", modelPath.c_str());
            return false;
        }

        nCtx = std::clamp(ctxSize, 1024, 8192);
        auto cp = llama_context_default_params();
        cp.n_ctx = static_cast<uint32_t>(nCtx);
        cp.n_batch = kBatchSize;
        cp.n_ubatch = kBatchSize;
        cp.n_threads = numThreads;
        cp.n_threads_batch = numThreads;
        ctx = llama_init_from_model(model, cp);
        if (!ctx) {
            LOGE("llama_init_from_model failed (nCtx=%d)", nCtx);
            llama_model_free(model);
            model = nullptr;
            return false;
        }
        LOGI("Kanana-nano LLM initialized (threads=%d, nCtx=%d, path=%s)",
             numThreads, nCtx, modelPath.c_str());
        return true;
    }

    bool decodeTokens(const llama_token *tokens, int count) {
        int pos = 0;
        while (pos < count) {
            const int n = std::min(count - pos, kBatchSize);
            llama_batch batch{};
            batch.n_tokens = n;
            batch.token = const_cast<llama_token *>(tokens + pos);
            if (llama_decode(ctx, batch) != 0) {
                LOGE("llama_decode failed at pos=%d n=%d", pos, n);
                return false;
            }
            pos += n;
        }
        return true;
    }

    std::string generate(const std::string &prompt, int maxTokens) {
        std::lock_guard<std::mutex> lock(mu);
        if (!model || !ctx || prompt.empty()) return "";

        const auto *vocab = llama_model_get_vocab(model);
        const int maxPromptTokens = std::max(128, nCtx - maxTokens - 16);

        // First measure token count
        int nTokens = -llama_tokenize(
            vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
            nullptr, 0, false, true);
        if (nTokens <= 0) {
            LOGE("llama_tokenize failed");
            return "";
        }
        std::vector<llama_token> tokens(static_cast<size_t>(nTokens));
        const int got = llama_tokenize(
            vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
            tokens.data(), nTokens, false, true);
        if (got < 0) return "";
        tokens.resize(static_cast<size_t>(got));

        // Safely truncate middle if prompt exceeds remaining context window
        if (static_cast<int>(tokens.size()) > maxPromptTokens) {
            const int keepHead = maxPromptTokens / 4;
            const int keepTail = maxPromptTokens - keepHead;
            std::vector<llama_token> trimmed;
            trimmed.reserve(static_cast<size_t>(maxPromptTokens));
            trimmed.insert(trimmed.end(), tokens.begin(), tokens.begin() + keepHead);
            trimmed.insert(trimmed.end(), tokens.end() - keepTail, tokens.end());
            tokens.swap(trimmed);
            LOGI("Prompt truncated to %d tokens (limit=%d)", static_cast<int>(tokens.size()), maxPromptTokens);
        }

        llama_memory_clear(llama_get_memory(ctx), false);
        if (!decodeTokens(tokens.data(), static_cast<int>(tokens.size()))) {
            return "";
        }

        const int nVocab = llama_vocab_n_tokens(vocab);
        std::vector<float> logitsCopy(static_cast<size_t>(nVocab));
        std::vector<llama_token> recent;
        recent.reserve(kRepeatWindow);
        std::string output;
        output.reserve(1024);

        const int genLimit = std::min(maxTokens, nCtx - static_cast<int>(tokens.size()) - 4);
        for (int i = 0; i < genLimit; ++i) {
            const float *logits = llama_get_logits_ith(ctx, -1);
            if (!logits) break;

            std::memcpy(logitsCopy.data(), logits, static_cast<size_t>(nVocab) * sizeof(float));
            // Apply mild repeat penalty over last kRepeatWindow generated tokens
            for (llama_token prev : recent) {
                if (prev >= 0 && prev < nVocab) {
                    if (logitsCopy[prev] > 0.0f) logitsCopy[prev] /= kRepeatPenalty;
                    else logitsCopy[prev] *= kRepeatPenalty;
                }
            }

            const llama_token nextId = static_cast<llama_token>(
                std::max_element(logitsCopy.begin(), logitsCopy.end()) - logitsCopy.begin());
            if (llama_vocab_is_eog(vocab, nextId)) break;

            char piece[512];
            const int nPiece = llama_token_to_piece(vocab, nextId, piece, sizeof(piece), 0, false);
            if (nPiece > 0) output.append(piece, nPiece);

            if (static_cast<int>(recent.size()) >= kRepeatWindow) {
                recent.erase(recent.begin());
            }
            recent.push_back(nextId);

            if (!decodeTokens(&nextId, 1)) break;
        }
        return output;
    }

    ~LlmHandle() {
        if (ctx) llama_free(ctx);
        if (model) llama_model_free(model);
    }
};

std::string jstringToUtf8(JNIEnv *env, jstring jstr) {
    if (!jstr) return "";
    const char *chars = env->GetStringUTFChars(jstr, nullptr);
    if (!chars) return "";
    std::string out(chars);
    env->ReleaseStringUTFChars(jstr, chars);
    return out;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_malnote_app_llm_LocalLlmBridge_nativeInit(
    JNIEnv *env, jobject /*thiz*/, jstring jModelPath, jint numThreads, jint nCtx) {
    const std::string path = jstringToUtf8(env, jModelPath);
    const int threads = std::clamp(static_cast<int>(numThreads), 1, 8);
    auto *handle = new LlmHandle();
    if (!handle->init(path, threads, static_cast<int>(nCtx))) {
        delete handle;
        return 0L;
    }
    return reinterpret_cast<jlong>(handle);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_malnote_app_llm_LocalLlmBridge_nativeGenerate(
    JNIEnv *env, jobject /*thiz*/, jlong handlePtr, jstring jPrompt, jint maxTokens) {
    if (!handlePtr || !jPrompt) return env->NewStringUTF("");
    auto *handle = reinterpret_cast<LlmHandle *>(handlePtr);
    const std::string prompt = jstringToUtf8(env, jPrompt);
    const int limit = std::clamp(static_cast<int>(maxTokens), 64, 1536);
    const std::string result = handle->generate(prompt, limit);
    return env->NewStringUTF(result.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_malnote_app_llm_LocalLlmBridge_nativeRelease(
    JNIEnv * /*env*/, jobject /*thiz*/, jlong handlePtr) {
    if (!handlePtr) return;
    delete reinterpret_cast<LlmHandle *>(handlePtr);
}
