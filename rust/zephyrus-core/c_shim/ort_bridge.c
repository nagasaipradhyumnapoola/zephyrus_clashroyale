#include <dlfcn.h>
#include <stdint.h>
#include <string.h>
#include "onnxruntime_c_api.h"

static void* g_ort_dl = NULL;
static const OrtApi* g_ort = NULL;
static OrtEnv* g_env = NULL;
static OrtSession* g_session = NULL;
static OrtMemoryInfo* g_mem_info = NULL;

typedef const OrtApiBase* (*OrtGetApiBaseFn)(void);
void zephyrus_ort_release(void);

int32_t zephyrus_ort_init(const char* model_path) {
    if (model_path == NULL) return -1;
    if (g_session != NULL) return 0;

    g_ort_dl = dlopen("libonnxruntime.so", RTLD_LAZY);
    if (g_ort_dl == NULL) return -2;

    OrtGetApiBaseFn get_base = (OrtGetApiBaseFn)dlsym(g_ort_dl, "OrtGetApiBase");
    if (get_base == NULL) {
        zephyrus_ort_release();
        return -3;
    }

    const OrtApiBase* base = get_base();
    if (base == NULL) {
        zephyrus_ort_release();
        return -4;
    }

    g_ort = base->GetApi(ORT_API_VERSION);
    if (g_ort == NULL) {
        zephyrus_ort_release();
        return -5;
    }

    OrtStatus* st = g_ort->CreateEnv(ORT_LOGGING_LEVEL_ERROR, "zephyrus_vision", &g_env);
    if (st != NULL) {
        g_ort->ReleaseStatus(st);
        zephyrus_ort_release();
        return -6;
    }

    OrtSessionOptions* opts = NULL;
    st = g_ort->CreateSessionOptions(&opts);
    if (st != NULL) {
        g_ort->ReleaseStatus(st);
        zephyrus_ort_release();
        return -7;
    }
    OrtStatus* s_threads = g_ort->SetIntraOpNumThreads(opts, 2);
    if (s_threads != NULL) g_ort->ReleaseStatus(s_threads);
    OrtStatus* s_opt = g_ort->SetSessionGraphOptimizationLevel(opts, ORT_ENABLE_BASIC);
    if (s_opt != NULL) g_ort->ReleaseStatus(s_opt);

    st = g_ort->CreateSession(g_env, model_path, opts, &g_session);
    g_ort->ReleaseSessionOptions(opts);
    if (st != NULL) {
        g_ort->ReleaseStatus(st);
        g_session = NULL;
        zephyrus_ort_release();
        return -8;
    }

    st = g_ort->CreateCpuMemoryInfo(OrtArenaAllocator, OrtMemTypeDefault, &g_mem_info);
    if (st != NULL) {
        g_ort->ReleaseStatus(st);
        zephyrus_ort_release();
        return -9;
    }

    return 0;
}

int32_t zephyrus_ort_classify(const float* chw_rgb_224, float* out_probs, int32_t max_classes) {
    if (g_ort == NULL || g_session == NULL || g_mem_info == NULL) return -1;
    if (chw_rgb_224 == NULL || out_probs == NULL || max_classes <= 0) return -2;

    const int64_t input_shape[4] = {1, 3, 224, 224};
    const size_t input_bytes = (size_t)(3 * 224 * 224) * sizeof(float);

    OrtValue* input_tensor = NULL;
    OrtStatus* st = g_ort->CreateTensorWithDataAsOrtValue(
        g_mem_info,
        (void*)chw_rgb_224,
        input_bytes,
        input_shape,
        4,
        ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT,
        &input_tensor
    );
    if (st != NULL) {
        g_ort->ReleaseStatus(st);
        return -3;
    }

    const char* input_names[1] = {"images"};
    const char* output_names[1] = {"output0"};
    OrtValue* output_tensor = NULL;

    st = g_ort->Run(
        g_session,
        NULL,
        input_names,
        (const OrtValue* const*)&input_tensor,
        1,
        output_names,
        1,
        &output_tensor
    );
    g_ort->ReleaseValue(input_tensor);

    if (st != NULL) {
        g_ort->ReleaseStatus(st);
        return -4;
    }

    float* out_data = NULL;
    st = g_ort->GetTensorMutableData(output_tensor, (void**)&out_data);
    if (st != NULL || out_data == NULL) {
        if (st != NULL) g_ort->ReleaseStatus(st);
        g_ort->ReleaseValue(output_tensor);
        return -5;
    }

    OrtTensorTypeAndShapeInfo* shape_info = NULL;
    size_t elem_count = 0;
    OrtStatus* s_shape = g_ort->GetTensorTypeAndShape(output_tensor, &shape_info);
    if (s_shape == NULL && shape_info != NULL) {
        OrtStatus* s_cnt = g_ort->GetDimensionsCount(shape_info, &elem_count);
        if (s_cnt != NULL) {
            g_ort->ReleaseStatus(s_cnt);
            elem_count = 0;
        }
        int64_t dims[4] = {0, 0, 0, 0};
        if (elem_count > 0 && elem_count <= 4) {
            OrtStatus* s_dims = g_ort->GetDimensions(shape_info, dims, elem_count);
            if (s_dims == NULL) {
                int64_t count = (elem_count >= 2) ? dims[1] : dims[0];
                if (count > max_classes) count = max_classes;
                if (count > 0) memcpy(out_probs, out_data, (size_t)count * sizeof(float));
                g_ort->ReleaseTensorTypeAndShapeInfo(shape_info);
                g_ort->ReleaseValue(output_tensor);
                return (int32_t)count;
            }
            g_ort->ReleaseStatus(s_dims);
        }
        g_ort->ReleaseTensorTypeAndShapeInfo(shape_info);
    } else if (s_shape != NULL) {
        g_ort->ReleaseStatus(s_shape);
    }

    g_ort->ReleaseValue(output_tensor);
    return -6;
}

void zephyrus_ort_release(void) {
    if (g_ort != NULL) {
        if (g_mem_info != NULL) {
            g_ort->ReleaseMemoryInfo(g_mem_info);
            g_mem_info = NULL;
        }
        if (g_session != NULL) {
            g_ort->ReleaseSession(g_session);
            g_session = NULL;
        }
        if (g_env != NULL) {
            g_ort->ReleaseEnv(g_env);
            g_env = NULL;
        }
    }
    if (g_ort_dl != NULL) {
        dlclose(g_ort_dl);
        g_ort_dl = NULL;
    }
    g_ort = NULL;
}
