#!/usr/bin/env bash
# One-time setup on the Stage 1 GPU instance (Ubuntu, NVIDIA driver preinstalled by the image
# or installed by the account administrator). Orchestration only: no financial logic.
# Usage: bash setup_instance.sh [venv_dir]
set -euo pipefail
VENV="${1:-$HOME/enc-venv}"
OUT="${ENC_RECEIPTS:-$HOME/enc-receipts}"
mkdir -p "$OUT"

command -v nvidia-smi >/dev/null || { echo "FAIL: nvidia-smi not found; install the NVIDIA driver first" >&2; exit 2; }
nvidia-smi | tee "$OUT/nvidia-smi.txt"
sudo apt-get update -y && sudo apt-get install -y git python3-venv python3-pip
python3 -m venv "$VENV"
# shellcheck disable=SC1091
source "$VENV/bin/activate"
pip install --upgrade pip
pip install -r "$(dirname "$0")/requirements.txt"

python - <<'PY' | tee "$OUT/cuda-check.txt"
import torch, transformers, peft, accelerate
print("torch", torch.__version__, "cuda", torch.version.cuda, "available", torch.cuda.is_available())
assert torch.cuda.is_available(), "PyTorch cannot see the GPU"
print("gpu", torch.cuda.get_device_name(0), "mem_gib", round(torch.cuda.get_device_properties(0).total_memory/2**30, 1))
try:
    import bitsandbytes as bnb
    print("bitsandbytes", bnb.__version__)
except Exception as e:
    print("bitsandbytes UNAVAILABLE:", e)
print("transformers", transformers.__version__, "peft", peft.__version__, "accelerate", accelerate.__version__)
PY
pip freeze > "$OUT/pip_freeze.txt"
df -h "$HOME" | tee "$OUT/disk.txt"
echo "setup complete; receipts in $OUT"
