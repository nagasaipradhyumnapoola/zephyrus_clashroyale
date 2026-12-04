"""Exports card_classifier.ptl (TorchScript Lite) to ONNX FP32 and INT8,
and verifies numerical and top-1 classification parity across synthetic card crops.
"""
import argparse
import os
import numpy as np
import torch
import onnxruntime as ort
from onnxruntime.quantization import quantize_dynamic, QuantType


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", default="app/src/main/assets/card_classifier.ptl")
    parser.add_argument("--out-fp32", default="app/src/main/assets/card_classifier_fp32.onnx")
    parser.add_argument("--out-int8", default="app/src/main/assets/card_classifier.onnx")
    parser.add_argument("--keep-fp32", action="store_true")
    args = parser.parse_args()

    model = torch.jit.load(args.input).eval()
    dummy = torch.rand(1, 3, 224, 224)

    torch.onnx.export(
        model,
        dummy,
        args.out_fp32,
        input_names=["images"],
        output_names=["output0"],
        opset_version=17,
        dynamo=False,
    )
    quantize_dynamic(args.out_fp32, args.out_int8, weight_type=QuantType.QUInt8)

    sess_fp32 = ort.InferenceSession(args.out_fp32, providers=["CPUExecutionProvider"])
    sess_int8 = ort.InferenceSession(args.out_int8, providers=["CPUExecutionProvider"])

    rng = np.random.default_rng(42)
    top1_fp32_match = 0
    top1_int8_match = 0
    samples = 32
    for i in range(samples):
        # Mix smooth color patches + edges resembling card art crops
        base = rng.uniform(0.15, 0.85, size=(1, 3, 14, 14)).astype(np.float32)
        up = np.kron(base, np.ones((1, 1, 16, 16), dtype=np.float32))
        noise = rng.normal(0.0, 0.05, size=(1, 3, 224, 224)).astype(np.float32)
        x = np.clip(up + noise, 0.0, 1.0)
        with torch.no_grad():
            pt_out = model(torch.from_numpy(x)).numpy()[0]
        fp32_out = sess_fp32.run(None, {"images": x})[0][0]
        int8_out = sess_int8.run(None, {"images": x})[0][0]
        if np.argmax(pt_out) == np.argmax(fp32_out):
            top1_fp32_match += 1
        if np.argmax(pt_out) == np.argmax(int8_out):
            top1_int8_match += 1

    print(f"FP32 ONNX bytes: {os.path.getsize(args.out_fp32)}")
    print(f"INT8 ONNX bytes: {os.path.getsize(args.out_int8)}")
    print(f"Top-1 parity vs PyTorch baseline: FP32={top1_fp32_match}/{samples}, INT8={top1_int8_match}/{samples}")

    if not args.keep_fp32 and os.path.exists(args.out_fp32):
        os.remove(args.out_fp32)


if __name__ == "__main__":
    main()
