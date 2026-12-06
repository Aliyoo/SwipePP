#!/usr/bin/env python3
"""Build the weight-only int8 Chinese-CLIP vision model committed as an app asset.

Requires the offline Python packages `onnx` and `numpy` (not app/build dependencies).
Input is the historical fp16 asset; output keeps fp16 activations but stores large
Conv/Gemm weights as int8 plus DequantizeLinear/Cast nodes.
"""

import argparse
import os

import numpy as np
import onnx
from onnx import TensorProto, helper, numpy_helper


def quantize_model(src: str, out: str) -> None:
    model = onnx.load(src)
    consumers = {}
    for node in model.graph.node:
        for index, input_name in enumerate(node.input):
            consumers.setdefault(input_name, []).append((node, index))

    replacements = []
    initializers = {item.name: item for item in model.graph.initializer}
    for name, initializer in list(initializers.items()):
        uses = consumers.get(name, [])
        is_large_fp16 = initializer.data_type == TensorProto.FLOAT16 and initializer.ByteSize() >= 4096
        is_weight = any(node.op_type in ("Conv", "Gemm") and index == 1 for node, index in uses)
        if not is_large_fp16 or not is_weight:
            continue

        weights = numpy_helper.to_array(initializer).astype(np.float32)
        if weights.ndim < 2:
            continue

        per_channel = weights.ndim == 4
        if per_channel:
            flat = weights.reshape(weights.shape[0], -1)
            scale = np.maximum(np.abs(flat).max(axis=1) / 127.0, 1e-8).astype(np.float32)
            quantized = np.round(flat / scale[:, None]).clip(-127, 127).astype(np.int8).reshape(weights.shape)
        else:
            scale = np.array([max(float(np.abs(weights).max()) / 127.0, 1e-8)], dtype=np.float32)
            quantized = np.round(weights / scale.reshape((1,) * weights.ndim)).clip(-127, 127).astype(np.int8)

        replacements.append((name, quantized, scale, per_channel))

    replacement_names = {name for name, _, _, _ in replacements}
    kept = [item for item in model.graph.initializer if item.name not in replacement_names]
    del model.graph.initializer[:]
    model.graph.initializer.extend(kept)

    inserted_nodes = []
    for name, quantized, scale, per_channel in replacements:
        quantized_name = f"{name}_q8"
        scale_name = f"{name}_scale"
        zero_point_name = f"{name}_zp"
        dequantized_name = f"{name}_dequant_fp32"
        zero_point = np.zeros(scale.shape, dtype=np.int8)
        model.graph.initializer.extend(
            [
                numpy_helper.from_array(quantized, quantized_name),
                numpy_helper.from_array(scale, scale_name),
                numpy_helper.from_array(zero_point, zero_point_name),
            ]
        )
        attributes = {"axis": 0} if per_channel else {}
        inserted_nodes.append(
            helper.make_node(
                "DequantizeLinear",
                [quantized_name, scale_name, zero_point_name],
                [dequantized_name],
                name=f"{name}_dequant",
                **attributes,
            )
        )
        inserted_nodes.append(
            helper.make_node(
                "Cast",
                [dequantized_name],
                [name],
                name=f"{name}_fp16_cast",
                to=TensorProto.FLOAT16,
            )
        )

    for node in reversed(inserted_nodes):
        model.graph.node.insert(0, node)
    del model.graph.value_info[:]
    onnx.save(model, out)
    print(f"quantized weights {len(replacements)} size {os.path.getsize(out) / 1e6:.1f} MB")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("src", help="historical cnclip_vision_fp16.onnx")
    parser.add_argument("out", help="output cnclip_vision_w8.onnx")
    args = parser.parse_args()
    quantize_model(args.src, args.out)


if __name__ == "__main__":
    main()
