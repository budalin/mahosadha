# /// script
# requires-python = "==3.11.*"
# dependencies = ["torch==2.7.1", "torchaudio==2.7.1", "onnx==1.18.0", "safetensors", "soundfile"]
# ///
"""Optional build-time conversion. No Python or Hugging Face dependency at runtime."""
import hashlib
import json
import runpy
from pathlib import Path
from urllib.request import urlretrieve

import torch
import torchaudio

REVISION = "e40d48e354f6ee1b8e15e4fc513cfba7d624e80a"
FRONTEND = Path(__file__).resolve().parents[1]
CACHE = FRONTEND.parent / ".asr-build"
DEST = FRONTEND / "public/asr"
FILES = {
    "model.py": "d731b82039b8ba818f2806f68e56f5a9edb1cabd7efc0d876b21f4b84ecaa400",
    "model.safetensors": "d4d6b5b69c804db6043f3fc322c4e53f1996b274a55a0f7b260d15db812c541a",
    "cmvn.json": "cfa0f98140520bebee2580fc440c7a72cb9149a20b0003546bf037540388de0a",
    "vocab.json": "5154e188dec1e665f0d6411f003ba91bbdf62757f45c5188f39d018e058a4e8e",
    "example.mp3": "95a05898f25ec3e5a150710efe4c4032f678b6367c1236645ea057238bb3a140",
}


class Recognizer(torch.nn.Module):
    def __init__(self, model, stats, mel):
        super().__init__()
        self.model = model
        self.mean = torch.tensor(stats["mean"])
        self.std = torch.tensor(stats["std"])
        self.filters = mel.mel_scale.fb
        # A windowed DFT as a convolution avoids complex tensors in WebAssembly.
        basis = torch.fft.rfft(torch.eye(400)).T * torch.hann_window(400)
        self.kernels = torch.cat([basis.real, basis.imag]).unsqueeze(1)

    def forward(self, audio):
        samples = torch.nn.functional.pad(audio[:, None], (200, 200), mode="reflect")
        spectrum = torch.nn.functional.conv1d(samples, self.kernels, stride=160)
        real, imag = spectrum.chunk(2, dim=1)
        mel = (real.square() + imag.square()).transpose(1, 2) @ self.filters
        features = (mel.clamp(min=1e-5).log() - self.mean) / (self.std + 1e-9)
        # One unpadded utterance, so every frame is valid.
        x = self.model.frontend(features)
        for block in self.model.blocks:
            x = block(x)
        return self.model.ctc_fc(self.model.enc_norm(x)).argmax(-1).int()


def main():
    CACHE.mkdir(exist_ok=True)
    for name, digest in FILES.items():
        path = CACHE / name
        if not path.exists():
            urlretrieve(f"https://huggingface.co/freococo/myanmar_asr/resolve/{REVISION}/{name}", path)
        if hashlib.sha256(path.read_bytes()).hexdigest() != digest:
            raise ValueError(f"Invalid model input: {name}")

    model = runpy.run_path(str(CACHE / "model.py"))["load_model"](CACHE / "model.safetensors")
    stats = json.loads((CACHE / "cmvn.json").read_text())
    vocab = json.loads((CACHE / "vocab.json").read_text())
    tokens = sorted(vocab, key=vocab.get)
    assert [vocab[t] for t in tokens] == list(range(len(tokens)))
    mel = torchaudio.transforms.MelSpectrogram(sample_rate=16000, n_fft=400, hop_length=160, n_mels=80)
    recognizer = Recognizer(model, stats, mel).eval()
    wav, rate = torchaudio.load(CACHE / "example.mp3", backend="soundfile")
    audio = torchaudio.functional.resample(wav.mean(0, keepdim=True), rate, 16000)
    with torch.no_grad():
        features = mel(audio).clamp(min=1e-5).log().transpose(1, 2)
        logits, _ = model((features - recognizer.mean) / (recognizer.std + 1e-9))
        reference = logits.argmax(-1)
        assert torch.equal(reference, recognizer(audio))
        print("Reference:", " ".join(tokens[i] for i in reference.unique_consecutive() if i))
        torch.onnx.export(recognizer, audio, DEST / "myanmar.onnx", opset_version=17,
                          input_names=["audio"], output_names=["ids"],
                          dynamic_axes={"audio": {1: "samples"}, "ids": {1: "frames"}})
    (DEST / "tokens.json").write_text(json.dumps(tokens, ensure_ascii=False), encoding="utf-8")


if __name__ == "__main__":
    main()
