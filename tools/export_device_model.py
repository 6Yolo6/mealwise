import hashlib
import json
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT / ".local/model-tools"), str(ROOT / ".local/vision")]

import numpy as np
import onnx
import onnxruntime as ort
from onnx import TensorProto, helper, numpy_helper, utils
from local_vision import FOODS, TinyClip

OUTPUT = ROOT / ".local/device-model"


def export():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    clip = TinyClip()
    sample = np.zeros((1, 3, 224, 224), dtype=np.float32)
    embeddings = clip.session.run(["text_embeds"], {**clip.text, "pixel_values": sample})[0]
    source = ROOT / ".local/clip.onnx"
    image_path = OUTPUT / "image-quant.onnx"
    utils.extract_model(str(source), str(image_path), ["pixel_values"], ["image_embeds"])
    model = onnx.load(image_path)
    graph = model.graph
    producers = {output: node for node in graph.node for output in node.output}
    consumers = {}
    for node in graph.node:
        for name in node.input:
            consumers.setdefault(name, []).append(node)
    weights = {value.name: numpy_helper.to_array(value) for value in graph.initializer}
    replacements = {}
    for node in graph.node:
        if node.op_type not in ("MatMulInteger", "ConvInteger"):
            continue
        quantizer = producers[node.input[0]]
        cast = consumers[node.output[0]][0]
        scaled = next(item for item in consumers[cast.output[0]] if item.op_type == "Mul")
        name = node.input[1] + "_float"
        value = (weights[node.input[1]].astype(np.float32) - weights[node.input[3]]) * weights[node.input[1].removesuffix("_quantized") + "_scale"]
        graph.initializer.append(numpy_helper.from_array(value.astype(np.float32), name))
        replacement = helper.make_node(
            "Conv" if node.op_type == "ConvInteger" else "MatMul",
            [quantizer.input[0], name], list(scaled.output), name=node.name + "_float",
        )
        replacement.attribute.extend(node.attribute)
        replacements[scaled.output[0]] = replacement
    nodes = [replacements.get(node.output[0], node) for node in graph.node]
    del graph.node[:]
    graph.node.extend(nodes)
    model = utils.Extractor(model).extract_model(["pixel_values"], ["image_embeds"])
    full = onnx.load(source)
    scale = next(numpy_helper.to_array(value).item() for value in full.graph.initializer if value.name == "/Cast_1_output_0")
    model.graph.initializer.append(numpy_helper.from_array((embeddings.T * scale).astype(np.float32), "food_text"))
    model.graph.node.append(helper.make_node("MatMul", ["image_embeds", "food_text"], ["logits"]))
    del model.graph.output[:]
    model.graph.output.append(helper.make_tensor_value_info("logits", TensorProto.FLOAT, [1, len(FOODS)]))
    shape = model.graph.input[0].type.tensor_type.shape
    for dimension, value in zip(shape.dim, (1, 3, 224, 224)):
        dimension.dim_value = value
    model = onnx.shape_inference.infer_shapes(model)
    onnx.checker.check_model(model)
    path = OUTPUT / "food-vision.onnx"
    onnx.save(model, path)
    session = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
    assert session.run(None, {"pixel_values": sample})[0].shape == (1, len(FOODS))
    data = path.read_bytes()
    license_path = ROOT / "mealwise-server/mealwise-app/src/main/resources/licenses/tinyclip.txt"
    notice = license_path.read_text(encoding="utf-8")
    shutil.copyfile(license_path, OUTPUT / "LICENSE.txt")
    manifest = {
        "version": hashlib.sha256(data).hexdigest()[:16],
        "bytes": len(data),
        "md5": hashlib.md5(data).hexdigest(),
        "sha256": hashlib.sha256(data).hexdigest(),
        "labels": [{"name": name, "unit": unit} for _, name, unit in FOODS],
        "license": "MIT",
        "licenseNotice": notice,
        "source": "onnx-community/TinyCLIP-ViT-8M-16-Text-3M-YFCC15M-ONNX",
    }
    (OUTPUT / "manifest.json").write_text(json.dumps(manifest, ensure_ascii=False), encoding="utf-8")
    print(json.dumps({key: value for key, value in manifest.items() if key not in ("labels", "licenseNotice")}, ensure_ascii=False))
    print("labels", len(FOODS), "operators", sorted({node.op_type for node in model.graph.node}))


if __name__ == "__main__":
    export()
