"""
Download official OpenCV Zoo Apache-2.0 ONNX models (YuNet + SFace) for LexPunch face-service.
"""
import hashlib
import os
import urllib.request
from pathlib import Path

MODELS = [
    {
        "filename": "face_detection_yunet_2023mar.onnx",
        "url": "https://github.com/opencv/opencv_zoo/raw/main/models/face_detection_yunet/face_detection_yunet_2023mar.onnx",
        "sha256": "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4",
    },
    {
        "filename": "face_recognition_sface_2021dec.onnx",
        "url": "https://github.com/opencv/opencv_zoo/raw/main/models/face_recognition_sface/face_recognition_sface_2021dec.onnx",
        "sha256": "0ba9fbfa01b5270c96627c4ef784da859931e02f04419c829e83484087c34e79",
    },
]


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def download_all(target_dir: Path) -> None:
    target_dir.mkdir(parents=True, exist_ok=True)
    for item in MODELS:
        dest = target_dir / item["filename"]
        if dest.exists():
            digest = sha256_file(dest)
            if digest == item["sha256"]:
                print(f"[OK] {dest.name} already present and verified.")
                continue
            print(f"[WARN] {dest.name} hash mismatch ({digest}), re-downloading...")
        print(f"[DL] Downloading {item['filename']} from {item['url']} ...")
        urllib.request.urlretrieve(item["url"], dest)
        digest = sha256_file(dest)
        print(f"[HASH] {dest.name} sha256={digest}")
        if digest != item["sha256"]:
            raise RuntimeError(
                f"SHA256 mismatch for {dest.name}: expected {item['sha256']}, got {digest}"
            )
    print("All required OpenCV Zoo ONNX models are ready.")


if __name__ == "__main__":
    models_dir = Path(os.environ.get("FACE_MODELS_DIR", "./models")).resolve()
    download_all(models_dir)
