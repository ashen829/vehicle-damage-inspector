import hashlib
from pathlib import Path

import numpy as np
import onnx
import pytest
from onnx import TensorProto, helper

from inspector_worker.model_loader import ModelRejectedError, load_model


@pytest.fixture
def model_path(tmp_path: Path) -> Path:
    """Build a tiny model that doubles its input, so that no model file is kept in Git."""
    graph = helper.make_graph(
        nodes=[helper.make_node("Add", ["x", "x"], ["y"])],
        name="double",
        inputs=[helper.make_tensor_value_info("x", TensorProto.FLOAT, [3])],
        outputs=[helper.make_tensor_value_info("y", TensorProto.FLOAT, [3])],
    )
    model = helper.make_model(graph, opset_imports=[helper.make_opsetid("", 21)], ir_version=10)
    path = tmp_path / "double.onnx"
    onnx.save(model, path)
    return path


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def test_loads_a_model_with_the_expected_hash(model_path: Path) -> None:
    session = load_model(model_path, sha256(model_path))

    (result,) = session.run(["y"], {"x": np.array([1, 2, 3], dtype=np.float32)})

    assert np.asarray(result).tolist() == [2, 4, 6]


def test_accepts_an_upper_case_hash(model_path: Path) -> None:
    load_model(model_path, sha256(model_path).upper())


def test_refuses_a_changed_file_before_opening_it(tmp_path: Path) -> None:
    # Not a valid model: reaching the runtime would raise a different error.
    path = tmp_path / "changed.onnx"
    path.write_bytes(b"changed")

    with pytest.raises(ModelRejectedError, match="SHA-256"):
        load_model(path, "0" * 64)


@pytest.mark.parametrize("name", ["model.pt", "model.pkl", "model.onnx.zip", "model"])
def test_refuses_other_file_types_even_with_the_right_hash(tmp_path: Path, name: str) -> None:
    path = tmp_path / name
    path.write_bytes(b"anything")

    with pytest.raises(ModelRejectedError, match=r"\.onnx"):
        load_model(path, sha256(path))
