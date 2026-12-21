"""Where the device build finds polarity/bitwig-devices-blueprint (see ../BUILDING.md).

Set SHAPE_BLUEPRINT to your clone of it. The default is vendor/bitwig-devices-blueprint next to this repository.
"""
import os
from pathlib import Path

BLUEPRINT = Path(os.path.expandvars(os.environ.get(
    "SHAPE_BLUEPRINT", str(Path(__file__).resolve().parents[3] / "vendor" / "bitwig-devices-blueprint"))))
COMPILER_INPUTS = BLUEPRINT / "local/host-tools/windows-x86_64-bitwig-6.1.7/compiler-inputs.json"
