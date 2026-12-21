"""AST builder entries for the preflight parity check: each compiles the
readable source with Bitwig's own compiler and returns the decompiled AST,
so the .nitro files stay the single source of truth."""
from pathlib import Path
import sys
import tempfile

sys.path.insert(0, str(Path(__file__).resolve().parent))
from paths import BLUEPRINT, COMPILER_INPUTS  # noqa: E402

sys.path[:0] = [str(BLUEPRINT / "scripts"), str(BLUEPRINT / "tools/nitro_ast/src")]
import compiler_profiles  # noqa: E402
from bitwig_nitro import decompile_nitrobin  # noqa: E402

HERE = Path(__file__).resolve().parent
INPUTS = COMPILER_INPUTS


def _builder(name):
    def build():
        _, profile = compiler_profiles.validate_inputs(INPUTS)
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp) / f"{name}.nitrobin"
            compiler_profiles.compile_source(HERE / f"{name}.nitro", out, INPUTS)
            return decompile_nitrobin(compiler_profiles.unpack_ast(out.read_bytes(), profile))
    return build


SOURCES = {"shape_trigger.nitro": _builder("shape_trigger"),
           "shape_pos.nitro": _builder("shape_pos"),
           "shape_pick.nitro": _builder("shape_pick"),
           "shape_morph.nitro": _builder("shape_morph"),
           "shape_fxheight.nitro": _builder("shape_fxheight"),
           "shape_lag.nitro": _builder("shape_lag")}
