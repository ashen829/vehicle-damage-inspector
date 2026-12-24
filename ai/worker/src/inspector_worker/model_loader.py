"""Loads models only when their type and content are the expected ones."""

import hashlib
import hmac
from pathlib import Path

import onnxruntime as ort


class ModelRejectedError(Exception):
    """A model file is not the one that was approved."""


def load_model(path: Path, expected_sha256: str) -> ort.InferenceSession:
    """Load an ONNX model after checking its SHA-256.

    The checked bytes are the ones that are loaded, so the file cannot be swapped in between.
    """
    if path.suffix != ".onnx":
        message = f"Only .onnx models are allowed: {path.name}"
        raise ModelRejectedError(message)

    content = path.read_bytes()
    actual = hashlib.sha256(content).hexdigest()
    if not hmac.compare_digest(actual, expected_sha256.lower()):
        message = f"Unexpected SHA-256 for {path.name}: {actual}"
        raise ModelRejectedError(message)

    return ort.InferenceSession(content, providers=["CPUExecutionProvider"])
