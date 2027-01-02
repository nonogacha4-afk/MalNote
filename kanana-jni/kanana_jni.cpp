#include <jni.h>
#include <dlfcn.h>
#include <android/log.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"
#include "onnxruntime_c_api.h"

#define LOG_TAG "MalNoteKanana"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr int kSampleRate = 16000;
constexpr int kNfft = 400;
constexpr int kHop = 160;
constexpr int kFreqBins = kNfft / 2 + 1; // 201
constexpr int kMelBins = 128;
constexpr int kFramesPerToken = 8;
constexpr int kMaxFrames = 3000; // 30s
constexpr int kEmbdDim = 1280;
constexpr int kCtxSize = 2048;
constexpr double kPi = 3.14159265358979323846;

// Exact Kanana-2-o-1.3b ASR prompt token ids from audio_pack/prompt.json
const llama_token kPrefixTokens[] = {128009, 3043, 198, 128035};
const llama_token kSuffixTokens[] = {
    128037, 119429, 267, 9449, 301, 2785, 687, 267, 44499, 13,
    128010, 198, 128009, 105309, 198, 128032, 273, 128033, 273
};
constexpr llama_token kEosTokenId = 128010;

// Shared DFT cos/sin tables weighted by periodic Hann window for exact PyTorch torch.stft parity
struct MelExtractor {
    std::vector<float> filters; // [kFreqBins * kMelBins] row-major (201, 128)
    std::vector<float> cosW;    // [kFreqBins * kNfft]
    std::vector<float> sinW;    // [kFreqBins * kNfft]

    bool init(const std::string &filtersPath) {
        std::ifstream ifs(filtersPath, std::ios::binary | std::ios::ate);
        if (!ifs) {
            LOGE("Cannot open mel_filters: %s", filtersPath.c_str());
            return false;
        }
        const std::streamsize sz = ifs.tellg();
        const std::streamsize expected = static_cast<std::streamsize>(kFreqBins * kMelBins * sizeof(float));
        if (sz != expected) {
            LOGE("mel_filters size mismatch: got %lld expected %lld",
                 static_cast<long long>(sz), static_cast<long long>(expected));
            return false;
        }
        ifs.seekg(0, std::ios::beg);
        filters.resize(kFreqBins * kMelBins);
        ifs.read(reinterpret_cast<char *>(filters.data()), expected);
        if (!ifs) return false;

        std::vector<double> hann(kNfft);
        for (int n = 0; n < kNfft; ++n) {
            hann[n] = 0.5 - 0.5 * std::cos(2.0 * kPi * n / static_cast<double>(kNfft));
        }
        cosW.resize(kFreqBins * kNfft);
        sinW.resize(kFreqBins * kNfft);
        for (int k = 0; k < kFreqBins; ++k) {
            for (int n = 0; n < kNfft; ++n) {
                const double angle = 2.0 * kPi * k * n / static_cast<double>(kNfft);
                cosW[k * kNfft + n] = static_cast<float>(hann[n] * std::cos(angle));
                sinW[k * kNfft + n] = static_cast<float>(-hann[n] * std::sin(angle));
            }
        }
        return true;
    }

    // Output layout: [kMelBins, paddedFrames] row-major (C-contiguous for ONNX [1, 128, T])
    int compute(const float *waveform, int numSamples, std::vector<float> &outMel) const {
        if (numSamples < 400) return 0;
        const int pad = kNfft / 2; // 200
        const int maxSamples = kMaxFrames * kHop;
        if (numSamples > maxSamples) numSamples = maxSamples;

        // torch.stft center=True, pad_mode='reflect'
        const int paddedLen = numSamples + 2 * pad;
        std::vector<float> padded(paddedLen);
        for (int i = 0; i < pad; ++i) {
            const int src = std::min(pad - i, numSamples - 1);
            padded[i] = waveform[src];
        }
        std::memcpy(padded.data() + pad, waveform, static_cast<size_t>(numSamples) * sizeof(float));
        for (int i = 0; i < pad; ++i) {
            const int src = std::max(0, numSamples - 2 - i);
            padded[pad + numSamples + i] = waveform[src];
        }

        // stft[..., :-1] drops final frame -> numFrames = numSamples / kHop
        const int numFrames = std::min(numSamples / kHop, kMaxFrames);
        if (numFrames <= 0) return 0;
        const int paddedFrames = ((numFrames + kFramesPerToken - 1) / kFramesPerToken) * kFramesPerToken;

        std::vector<float> logSpec(static_cast<size_t>(kMelBins) * numFrames, 0.0f);
        std::vector<float> frameMax(numFrames, -1e30f);
        std::vector<float> mag(kFreqBins);

        for (int f = 0; f < numFrames; ++f) {
            const float *win = padded.data() + f * kHop;
            for (int k = 0; k < kFreqBins; ++k) {
                const float *cw = cosW.data() + k * kNfft;
                const float *sw = sinW.data() + k * kNfft;
                float re = 0.0f;
                float im = 0.0f;
                for (int n = 0; n < kNfft; ++n) {
                    const float x = win[n];
                    re += x * cw[n];
                    im += x * sw[n];
                }
                mag[k] = re * re + im * im;
            }
            // mel_filters.T @ mag : for m in 0..127, sum_k filters[k*128 + m] * mag[k]
            float fmax = -1e30f;
            for (int m = 0; m < kMelBins; ++m) {
                float acc = 0.0f;
                for (int k = 0; k < kFreqBins; ++k) {
                    acc += filters[k * kMelBins + m] * mag[k];
                }
                const float val = std::log10(std::max(acc, 1e-10f));
                logSpec[static_cast<size_t>(m) * numFrames + f] = val;
                if (val > fmax) fmax = val;
            }
            frameMax[f] = fmax;
        }

        // floor = cummax(log_spec.max(dim=0)) - 8.0
        // out = (max(log_spec, floor) + 4.0) / 4.0
        outMel.assign(static_cast<size_t>(kMelBins) * paddedFrames, 0.0f);
        float runMax = -1e30f;
        for (int f = 0; f < numFrames; ++f) {
            if (frameMax[f] > runMax) runMax = frameMax[f];
            const float floorVal = runMax - 8.0f;
            for (int m = 0; m < kMelBins; ++m) {
                const float v = std::max(logSpec[static_cast<size_t>(m) * numFrames + f], floorVal);
                outMel[static_cast<size_t>(m) * paddedFrames + f] = (v + 4.0f) * 0.25f;
            }
        }
        return paddedFrames;
    }
};

struct KananaHandle {
    std::mutex mu;
    MelExtractor mel;

    // ORT dynamic API
    const OrtApi *ort = nullptr;
    OrtEnv *ortEnv = nullptr;
    OrtSession *ortSession = nullptr;
    OrtMemoryInfo *memInfo = nullptr;

    // llama.cpp decoder
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;

    bool init(const std::string &encoderPath,
              const std::string &filtersPath,
              const std::string &decoderPath,
              int numThreads) {
        if (!mel.init(filtersPath)) return false;

        void *ortLib = dlopen("libonnxruntime.so", RTLD_NOW | RTLD_NOLOAD);
        if (!ortLib) ortLib = dlopen("libonnxruntime.so", RTLD_NOW);
        if (!ortLib) {
            LOGE("dlopen(libonnxruntime.so) failed: %s", dlerror());
            return false;
        }
        using GetApiBaseFn = const OrtApiBase *(*)();
        auto getApiBase = reinterpret_cast<GetApiBaseFn>(dlsym(ortLib, "OrtGetApiBase"));
        if (!getApiBase) {
            LOGE("dlsym(OrtGetApiBase) failed");
            return false;
        }
        ort = getApiBase()->GetApi(ORT_API_VERSION);
        if (!ort) {
            LOGE("OrtApi v%d unavailable", ORT_API_VERSION);
            return false;
        }

        OrtStatus *st = ort->CreateEnv(ORT_LOGGING_LEVEL_WARNING, "MalNoteKanana", &ortEnv);
        if (st) { LOGE("CreateEnv: %s", ort->GetErrorMessage(st)); ort->ReleaseStatus(st); return false; }

        OrtSessionOptions *opts = nullptr;
        st = ort->CreateSessionOptions(&opts);
        if (st) { LOGE("CreateSessionOptions: %s", ort->GetErrorMessage(st)); ort->ReleaseStatus(st); return false; }
        st = ort->SetIntraOpNumThreads(opts, numThreads);
        if (st) { ort->ReleaseStatus(st); }
        st = ort->SetSessionGraphOptimizationLevel(opts, ORT_ENABLE_BASIC);
        if (st) { ort->ReleaseStatus(st); }

        st = ort->CreateSession(ortEnv, encoderPath.c_str(), opts, &ortSession);
        ort->ReleaseSessionOptions(opts);
        if (st) { LOGE("CreateSession(%s): %s", encoderPath.c_str(), ort->GetErrorMessage(st)); ort->ReleaseStatus(st); return false; }

        st = ort->CreateCpuMemoryInfo(OrtArenaAllocator, OrtMemTypeDefault, &memInfo);
        if (st) { LOGE("CreateCpuMemoryInfo: %s", ort->GetErrorMessage(st)); ort->ReleaseStatus(st); return false; }

        // Initialize llama.cpp decoder
        llama_log_set([](ggml_log_level level, const char *msg, void *) {
            if (level >= GGML_LOG_LEVEL_ERROR) {
                LOGE("llama: %s", msg);
            }
        }, nullptr);
        llama_backend_init();

        auto mp = llama_model_default_params();
        mp.n_gpu_layers = 0;
        model = llama_model_load_from_file(decoderPath.c_str(), mp);
        if (!model || llama_model_n_embd_inp(model) != kEmbdDim) {
            LOGE("Failed to load decoder.gguf or unexpected embd dim: %s", decoderPath.c_str());
            return false;
        }
        auto cp = llama_context_default_params();
        cp.n_ctx = kCtxSize;
        cp.n_batch = cp.n_ubatch = 128;
        cp.n_threads = cp.n_threads_batch = numThreads;
        ctx = llama_init_from_model(model, cp);
        if (!ctx) {
            LOGE("llama_init_from_model failed");
            return false;
        }
        LOGI("Kanana 2.0 initialized (threads=%d, enc=%s, dec=%s)",
             numThreads, encoderPath.c_str(), decoderPath.c_str());
        return true;
    }

    bool feed(const llama_token *tokens, const float *audio, int count) {
        while (count > 0) {
            llama_batch batch{};
            const int n = std::min(count, 128);
            batch.n_tokens = n;
            batch.token = const_cast<llama_token *>(tokens);
            batch.embd = const_cast<float *>(audio);
            if (llama_decode(ctx, batch) != 0) {
                LOGE("llama_decode failed");
                return false;
            }
            count -= n;
            if (tokens) tokens += n;
            if (audio) audio += static_cast<size_t>(n) * kEmbdDim;
        }
        return true;
    }

    std::string transcribe(const float *samples, int numSamples, int maxTokens) {
        std::lock_guard<std::mutex> lock(mu);
        if (!ortSession || !ctx || !model || numSamples < 400) return "";

        std::vector<float> melBuf;
        const int paddedFrames = mel.compute(samples, numSamples, melBuf);
        if (paddedFrames <= 0) return "";

        const int64_t inShape[3] = {1, kMelBins, paddedFrames};
        OrtValue *inTensor = nullptr;
        OrtStatus *st = ort->CreateTensorWithDataAsOrtValue(
            memInfo, melBuf.data(), melBuf.size() * sizeof(float),
            inShape, 3, ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT, &inTensor);
        if (st) {
            LOGE("CreateTensorWithDataAsOrtValue: %s", ort->GetErrorMessage(st));
            ort->ReleaseStatus(st);
            return "";
        }

        const char *inNames[] = {"mel"};
        const char *outNames[] = {"embeds"};
        OrtValue *outTensor = nullptr;
        st = ort->Run(ortSession, nullptr, inNames, &inTensor, 1, outNames, 1, &outTensor);
        ort->ReleaseValue(inTensor);
        if (st) {
            LOGE("ORT Run failed: %s", ort->GetErrorMessage(st));
            ort->ReleaseStatus(st);
            return "";
        }

        OrtTensorTypeAndShapeInfo *info = nullptr;
        st = ort->GetTensorTypeAndShape(outTensor, &info);
        if (st) {
            ort->ReleaseStatus(st);
            ort->ReleaseValue(outTensor);
            return "";
        }
        int64_t outShape[2] = {0, 0};
        ort->GetDimensions(info, outShape, 2);
        ort->ReleaseTensorTypeAndShapeInfo(info);
        const int rows = static_cast<int>(outShape[0]);
        if (rows <= 0 || outShape[1] != kEmbdDim) {
            LOGE("Unexpected encoder output shape [%lld, %lld]",
                 static_cast<long long>(outShape[0]), static_cast<long long>(outShape[1]));
            ort->ReleaseValue(outTensor);
            return "";
        }

        float *embData = nullptr;
        st = ort->GetTensorMutableData(outTensor, reinterpret_cast<void **>(&embData));
        if (st || !embData) {
            if (st) ort->ReleaseStatus(st);
            ort->ReleaseValue(outTensor);
            return "";
        }

        const int np = static_cast<int>(sizeof(kPrefixTokens) / sizeof(kPrefixTokens[0]));
        const int ns = static_cast<int>(sizeof(kSuffixTokens) / sizeof(kSuffixTokens[0]));
        const int maxGen = std::min(maxTokens, kCtxSize - np - rows - ns - 1);
        if (maxGen <= 0) {
            LOGE("Context overflow: rows=%d", rows);
            ort->ReleaseValue(outTensor);
            return "";
        }

        llama_memory_clear(llama_get_memory(ctx), false);
        bool ok = feed(kPrefixTokens, nullptr, np)
            && feed(nullptr, embData, rows)
            && feed(kSuffixTokens, nullptr, ns);
        ort->ReleaseValue(outTensor);
        if (!ok) return "";

        const auto *vocab = llama_model_get_vocab(model);
        const int nVocab = llama_vocab_n_tokens(vocab);
        std::string result;
        result.reserve(512);

        for (int i = 0; i < maxGen; ++i) {
            const float *logits = llama_get_logits_ith(ctx, -1);
            if (!logits) break;
            const llama_token id = static_cast<llama_token>(
                std::max_element(logits, logits + nVocab) - logits);
            if (id == kEosTokenId || llama_vocab_is_eog(vocab, id)) break;
            char piece[512];
            const int n = llama_token_to_piece(vocab, id, piece, sizeof(piece), 0, false);
            if (n > 0) result.append(piece, n);
            if (!feed(&id, nullptr, 1)) break;
        }
        return result;
    }

    ~KananaHandle() {
        if (ctx) llama_free(ctx);
        if (model) llama_model_free(model);
        if (ort) {
            if (ortSession) ort->ReleaseSession(ortSession);
            if (memInfo) ort->ReleaseMemoryInfo(memInfo);
            if (ortEnv) ort->ReleaseEnv(ortEnv);
        }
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
Java_com_malnote_app_audio_KananaAsrBridge_nativeInit(
    JNIEnv *env, jobject /*thiz*/,
    jstring jEncoderPath, jstring jFiltersPath, jstring jDecoderPath, jint numThreads) {
    const std::string enc = jstringToUtf8(env, jEncoderPath);
    const std::string flt = jstringToUtf8(env, jFiltersPath);
    const std::string dec = jstringToUtf8(env, jDecoderPath);
    const int threads = std::clamp(static_cast<int>(numThreads), 1, 8);
    auto *handle = new KananaHandle();
    if (!handle->init(enc, flt, dec, threads)) {
        delete handle;
        return 0L;
    }
    return reinterpret_cast<jlong>(handle);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_malnote_app_audio_KananaAsrBridge_nativeTranscribe(
    JNIEnv *env, jobject /*thiz*/,
    jlong handlePtr, jfloatArray jSamples, jint maxTokens) {
    if (!handlePtr || !jSamples) return env->NewStringUTF("");
    auto *handle = reinterpret_cast<KananaHandle *>(handlePtr);
    const jsize n = env->GetArrayLength(jSamples);
    if (n < 400) return env->NewStringUTF("");
    jfloat *ptr = env->GetFloatArrayElements(jSamples, nullptr);
    if (!ptr) return env->NewStringUTF("");
    const std::string text = handle->transcribe(ptr, static_cast<int>(n),
                                                std::clamp(static_cast<int>(maxTokens), 32, 1024));
    env->ReleaseFloatArrayElements(jSamples, ptr, JNI_ABORT);
    return env->NewStringUTF(text.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_malnote_app_audio_KananaAsrBridge_nativeRelease(
    JNIEnv * /*env*/, jobject /*thiz*/, jlong handlePtr) {
    if (!handlePtr) return;
    delete reinterpret_cast<KananaHandle *>(handlePtr);
}
