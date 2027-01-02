"""Makes app/src/main/assets/models/background.bin: what a phrase has to be told apart from.

Speech embeddings of eight synthetic voices reading the training texts of the app, alone and over
made-up music, and of made-up music alone. Nobody's recording and no song is in it. The app uses it
in PhraseClassifier.kt, right after somebody has recorded a phrase.

Needs numpy, scipy, onnxruntime, pico2wave (Apache-2.0) and flite (BSD-like licence):
  python3 docs/tools/make_background.py

Format, big endian: number of pieces; then for each piece a byte (1 speech, 0 music), the number of
embeddings, the size of one step as a float, and 96 signed bytes per embedding. Speech is centred
on its speaker and normalised, music is neither.
"""
import os, re, struct, subprocess, tempfile
import numpy as np, onnxruntime as ort
from scipy.io import wavfile
from scipy.signal import butter, resample_poly, sosfilt

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main")
MODELS = os.path.join(ROOT, "assets", "models")
RATE, LOUD = 16000, 2500
VOICES = [("pico", "en-US", ""), ("pico", "en-GB", ""), ("pico", "de-DE", "-de"), ("pico", "es-ES", "-es"),
          ("pico", "fr-FR", "-fr"), ("flite", "slt", ""), ("flite", "rms", ""), ("flite", "awb", "")]

options = ort.SessionOptions()
options.intra_op_num_threads = 1
mel, emb = (ort.InferenceSession(os.path.join(MODELS, n), options) for n in ("melspectrogram.onnx", "embedding_model.onnx"))
run = lambda s, x: s.run(None, {s.get_inputs()[0].name: x})[0]
rms = lambda a: np.sqrt(np.mean(a ** 2))


def embed(audio):
    """One embedding per 80 ms, as FeatureExtractor makes them."""
    a = np.clip(np.round(audio), -32768, 32767).astype(np.float32)
    a = a[:len(a) // 1280 * 1280]
    frames = run(mel, np.concatenate([np.zeros(480, np.float32), a])[None]).reshape(-1, 32) / 10 + 2
    frames = np.concatenate([np.ones((76, 32), np.float32), frames])
    windows = np.stack([frames[(i + 1) * 8:(i + 1) * 8 + 76] for i in range(len(a) // 1280)])[..., None].astype(np.float32)
    return np.concatenate([run(emb, windows[i:i + 256]).reshape(-1, 96) for i in range(0, len(windows), 256)])


def say(kind, voice, text):
    with tempfile.NamedTemporaryFile(suffix=".wav") as f:
        command = ["pico2wave", "-l", voice, "-w", f.name, text] if kind == "pico" else ["flite", "-voice", voice, "-t", text, "-o", f.name]
        subprocess.run(command, check=True)
        rate, a = wavfile.read(f.name)
    a = resample_poly(a.astype(float), RATE, rate) if rate != RATE else a.astype(float)
    return a * LOUD / rms(a)


def music(r, n):
    """Chords with overtones, a beat and a rumble, as MadeUpMusic.kt makes them."""
    t = np.arange(n) / RATE
    x = np.zeros(n)
    beat, bright, drum = int(RATE * r.uniform(.15, .6)), r.uniform(.5, 1.6), r.uniform(0, 12)
    chord = (1, 1.19, 1.5, 2) if r.random() < .5 else (1, 1.26, 1.5, 2)
    for s in range(0, n, beat):
        m = min(beat, n - s)
        root, fade = 55 * 2 ** (r.integers(0, 24) / 12), np.exp(-t[:m] * r.uniform(0, 6))
        for k in chord:
            for h in range(1, 9):
                x[s:s + m] += fade * np.sin(2 * np.pi * root * k * h * t[:m] + r.uniform(0, 6)) / h ** bright
        x[s:s + m] += r.normal(0, drum + .01, m) * np.exp(-t[:m] * r.uniform(10, 40))
    rumble = sosfilt(butter(2, 80, "hp", fs=RATE, output="sos"), np.cumsum(r.normal(0, 1, n)))
    return (x / rms(x) + r.uniform(.1, 1) * rumble / rms(rumble)) * LOUD


def centred(rows, mean):
    rows = rows - mean
    return rows / np.maximum(np.linalg.norm(rows, axis=1, keepdims=True), 1e-6)


pieces = []
for i, (kind, voice, language) in enumerate(VOICES):
    r = np.random.default_rng(500 + i)
    strings = open(os.path.join(ROOT, "res", "values" + language, "strings.xml"), encoding="utf-8").read()
    texts = [re.sub(r"[&<>%$\\]", "", x) for x in re.findall(r"<item>(.*?)</item>", strings) if len(x) > 100]
    speech = np.concatenate([say(kind, voice, texts[(i + k) % len(texts)]) for k in range(2)])
    alone = embed(speech + r.normal(0, 30, len(speech)))
    mean = alone.mean(0)
    over = embed(speech + music(r, len(speech)) / 10 ** (r.uniform(0, 8) / 20))
    # The first second still contains the padding the models start with.
    pieces += [(1, centred(alone, mean)[12:]), (1, centred(over, mean)[12:])]
    pieces += [(0, embed(music(r, RATE * 7))[12:]) for _ in range(5)]

with open(os.path.join(MODELS, "background.bin"), "wb") as out:
    out.write(struct.pack(">i", len(pieces)))
    for is_speech, rows in pieces:
        step = float(np.abs(rows).max() / 127)
        out.write(struct.pack(">bif", is_speech, len(rows), step) + np.round(rows / step).astype(np.int8).tobytes())
print("pieces", len(pieces), "embeddings", sum(len(p) for _, p in pieces))
