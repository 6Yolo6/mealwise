import base64
import hashlib
import io
import json
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from urllib.request import urlopen

import numpy as np
import onnxruntime as ort
from PIL import Image, ImageOps
from tokenizers import Tokenizer
from vision_foods import EXTRA_FOODS


CACHE = Path(__file__).resolve().parents[1] / ".local"
SOURCE = "https://huggingface.co/onnx-community/tinyclip-vit-8m-16-text-3m-yfcc15m-ONNX/resolve/main/"
FOODS = [
    ("eggs", "鸡蛋", "个"), ("potatoes", "土豆", "个"), ("cucumbers", "黄瓜", "根"),
    ("milk", "牛奶", "毫升"), ("table salt", "盐", "克"), ("uncooked rice", "大米", "克"),
    ("raw pork", "猪肉", "克"), ("chicken breast", "鸡胸肉", "克"), ("raw beef", "牛肉", "克"),
    ("carrots", "胡萝卜", "根"), ("broccoli", "西兰花", "颗"), ("scallions", "小葱", "根"),
    ("ginger root", "生姜", "块"), ("garlic", "大蒜", "头"), ("green peppers", "青椒", "个"),
    ("onions", "洋葱", "个"), ("lettuce", "生菜", "颗"), ("spinach", "菠菜", "把"),
    ("napa cabbage", "白菜", "颗"), ("green cabbage", "包菜", "颗"), ("shiitake mushrooms", "香菇", "克"),
    ("corn on the cob", "玉米", "根"), ("tofu", "豆腐", "块"), ("noodles", "面条", "克"),
    ("cooked rice", "米饭", "克"), ("bread", "面包", "片"), ("shrimp", "虾", "只"),
    ("whole fish", "鱼", "只"), ("salmon fillets", "三文鱼", "克"), ("chicken drumsticks", "鸡腿", "只"),
    ("yogurt", "酸奶", "盒"), ("apples", "苹果", "个"), ("bananas", "香蕉", "根"),
    ("oranges", "橙子", "个"), ("strawberries", "草莓", "颗"), ("soy sauce", "酱油", "毫升"),
    ("cooking oil", "食用油", "毫升"), ("white sugar", "白糖", "克"), ("eggplants", "茄子", "根"),
    ("pumpkins", "南瓜", "个"), ("sweet potatoes", "红薯", "个"), ("tomatoes", "西红柿", "个"),
] + EXTRA_FOODS


def asset(filename, remote, digest):
    path = CACHE / filename
    if path.is_file():
        data = path.read_bytes()
    else:
        with urlopen(SOURCE + remote, timeout=90) as response:
            data = response.read()
    if hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(f"SHA-256 mismatch: {path}")
    if not path.exists():
        CACHE.mkdir(exist_ok=True)
        path.write_bytes(data)
    return str(path)


class TinyClip:
    def __init__(self):
        model = asset("clip.onnx", "onnx/model_quantized.onnx",
                      "10921310ddef06557ec1598d1260470a0a4db53f70ffe0deb60b946dcad6d27a")
        tokenizer = Tokenizer.from_file(asset("tokenizer.json", "tokenizer.json",
                                              "6d9109cc838977f3ca94a379eec36aecc7c807e1785cd729660ca2fc0171fb35"))
        tokenizer.enable_padding(pad_id=49407, pad_token="<|endoftext|>")
        encoded = tokenizer.encode_batch([f"a photo of {label}" for label, _, _ in FOODS])
        self.text = {
            "input_ids": np.array([item.ids for item in encoded], dtype=np.int64),
            "attention_mask": np.array([item.attention_mask for item in encoded], dtype=np.int64),
        }
        options = ort.SessionOptions()
        options.intra_op_num_threads = 2
        self.session = ort.InferenceSession(model, options, providers=["CPUExecutionProvider"])

    def classify(self, data):
        with Image.open(io.BytesIO(data), formats=["JPEG", "PNG", "WEBP"]) as image:
            if image.width * image.height > 25_000_000:
                raise ValueError("Image too large")
            rgb = ImageOps.exif_transpose(image).convert("RGB")
            crop = ImageOps.fit(rgb, (224, 224), Image.Resampling.BICUBIC)
        pixels = np.asarray(crop, dtype=np.float32) / 255
        pixels -= [0.48145466, 0.4578275, 0.40821073]
        pixels /= [0.26862954, 0.26130258, 0.27577711]
        inputs = {**self.text, "pixel_values": pixels.transpose(2, 0, 1)[None, ...]}
        logits = self.session.run(["logits_per_image"], inputs)[0][0]
        weights = np.exp(logits - logits.max())
        best = int(weights.argmax())
        confidence = float(weights[best] / weights.sum())
        if confidence < 0.5:
            return []
        _, name, unit = FOODS[best]
        return [{"name": name, "quantity": None, "unit": unit, "confidence": round(confidence, 6)}]


def image_bytes(request):
    for message in request["messages"]:
        if not isinstance(message["content"], list):
            continue
        for part in message["content"]:
            if part["type"] == "image_url":
                header, payload = part["image_url"]["url"].split(",", 1)
                if header in ("data:image/jpeg;base64", "data:image/png;base64", "data:image/webp;base64"):
                    return base64.b64decode(payload, validate=True)
    raise ValueError("Expected an inline image")


class VisionHandler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != "/v1/chat/completions":
            self.send_error(404)
            return
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= 15 * 1024 * 1024:
                self.send_error(413)
                return
            request = json.loads(self.rfile.read(size))
            candidates = self.server.clip.classify(image_bytes(request))
        except (KeyError, TypeError, ValueError, OSError, Image.DecompressionBombError):
            self.send_error(400, "Expected a valid inline JPEG, PNG or WebP image")
            return
        message = {"role": "assistant", "content": json.dumps(candidates, ensure_ascii=False)}
        body = json.dumps({"choices": [{"message": message}]}, ensure_ascii=False).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


if __name__ == "__main__":
    with HTTPServer(("127.0.0.1", 19020), VisionHandler) as server:
        server.clip = TinyClip()
        print("TinyCLIP (single food) ready at http://127.0.0.1:19020/v1", flush=True)
        server.serve_forever()
