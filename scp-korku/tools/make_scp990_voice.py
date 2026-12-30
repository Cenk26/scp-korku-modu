"""SCP-990'ın rüyasındaki konuşmalar.

990, scp990_recording.wav'ın (SCP: Containment Breach'teki Cold War Man, CC BY-SA 3.0) kelimeleriyle konuşur: SAY'de yazan satırlar.
Ötekileri arkadaki karaltı söyler: İngilizce metni Kokoro okur (kullanıcının seçtiği ses: bm_george), Scp990Shade gırtlak sesine çevirir.

Kullanım (scp-korku klasöründe; önce GenerateScp990Sounds derlenmiş olmalı, bkz. o dosyanın başı):
    py tools/make_scp990_voice.py --java <java.exe> --tts <sherpa-onnx-offline-tts.exe> --kokoro <kokoro-multi-lang-v1_0 klasörü>
İkisi de https://github.com/k2-fsa/sherpa-onnx/releases sayfasında (Apache 2.0; sherpa-onnx v2.0.4, tts-models/kokoro-multi-lang-v1_0).
Okunan satırlar build/scp990_voice/ içinde saklanır, metni değişmeyen yeniden okunmaz.

Yeni rüya: iki dil dosyasına dream.scpkorku.<bölüm>.<sıra> satırlarını ekle, Dreams.SUBJECTS'e bölümü yaz, bu betiği çalıştır.
Üretir: sounds/scp990/voice/*.ogg, scp990_timing.json (süre, ağız hareketi, kimin söylediği), sounds.json'daki scp990.voice.* girdileri.
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
from concurrent.futures import ThreadPoolExecutor

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "scpkorku")
PREFIX = "dream.scpkorku."
# Kayıttaki kelimeler (sn); aradaki tek sayı, iki parça arasındaki sessizliktir. Yan yana olanlar tek parça kesilir: ne kadar az kesim, o kadar doğal.
LOOK = (0.49, 0.79)
DONT, BE = (3.24, 3.53), (3.53, 3.64)
THIS_IS, A_DREAM = (5.62, 5.97), (5.97, 7.00)
THE_LAST, DREAM, YOU_MAY, EVER_HAVE = (8.06, 8.69), (8.69, 9.36), (9.46, 9.91), (9.91, 11.15)
NIGHTMARES, ARE_COMING = (12.24, 13.50), (13.74, 15.25)
WAKE, UP = (17.74, 18.08), (18.08, 18.38)
YOU_MUST = (21.86, 22.90)  # sonundaki t yutulur, arkasından kelime gelebilsin
WHOLE = {"last dream": (8.06, 11.15), "nightmares": (11.88, 15.25), "wake up": (16.68, 18.38), "must": (18.38, 23.35), "you must": (21.86, 23.35)}
SAY = {
    "open1.1": [(0.32, 1.80)], "open1.2": [(3.24, 4.70)], "open1.3": [(5.62, 7.00)],
    "open2.1": [DONT, LOOK], "open2.2": [WHOLE["must"]], "open2.3": [(5.62, 7.00)],
    "open3.1": [DONT, WAKE, UP], "open3.2": [(5.62, 7.00)], "open3.3": [NIGHTMARES, ARE_COMING],
    "open4.1": [THIS_IS, THE_LAST, DREAM], "open4.2": [(3.24, 4.70)], "open4.3": [YOU_MUST, LOOK],
    "scp3000_1.4": [YOU_MUST, LOOK], "scp3000_2.4": [DONT, BE, A_DREAM], "scp3000_3.4": [DONT, LOOK],
    "scp3000_4.4": [THE_LAST, 0.25, YOU_MAY, EVER_HAVE], "scp3000_5.4": [DONT, BE, THE_LAST],
    "scp3000_6.4": [(0.32, 1.80)], "scp3000_7.4": [WHOLE["you must"], 0.3, WAKE, UP], "scp3000_8.4": [NIGHTMARES, 0.3, WAKE, UP],
    "close1.1": [WHOLE["last dream"]], "close1.2": [WHOLE["nightmares"]], "close1.3": [(16.68, 23.35)],
    "close2.1": [NIGHTMARES, ARE_COMING], "close2.2": [WHOLE["you must"], 0.3, WAKE, UP],
    "close3.1": [WHOLE["wake up"]], "close3.2": [WHOLE["must"]],
    "close4.1": [DONT, LOOK], "close4.2": [WHOLE["you must"], 0.3, WAKE, UP],
}


def spans(parts):
    """Kayıtta zaten yan yana duran kelimeler tek parça olur."""
    out = []
    for p in parts:
        if isinstance(p, float):
            out.append(p)
        elif out and isinstance(out[-1], tuple) and out[-1][1] == p[0]:
            out[-1] = (out[-1][0], p[1])
        else:
            out.append(p)
    return " ".join("_%s" % p if isinstance(p, float) else "%s-%s" % p for p in out)


def speak(tts, kokoro, work, text):
    """Metni bm_george'a ağır ağır okutur, .wav'ın yolunu verir."""
    wav = os.path.join(work, hashlib.sha1(text.encode("utf-8")).hexdigest()[:16] + ".wav")
    if not os.path.exists(wav):
        if not tts or not kokoro:
            raise SystemExit("Karaltının yeni satırı var, --tts ve --kokoro gerekli: " + text)
        k = {n: os.path.join(kokoro, f) for n, f in (("model", "model.onnx"), ("voices", "voices.bin"), ("tokens", "tokens.txt"), ("lexicon", "lexicon-us-en.txt"))}
        part = wav[:-4] + ".part.wav"
        run = subprocess.run([tts] + ["--kokoro-%s=%s" % i for i in k.items()] + ["--num-threads=3", "--sid=26", "--kokoro-length-scale=1.35", "--output-filename=" + part, text],
                             capture_output=True)
        if run.returncode or not os.path.exists(part):
            raise SystemExit(run.stderr.decode("utf-8", "replace")[-1500:])
        os.replace(part, wav)
    return os.path.abspath(wav)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--java", required=True)
    p.add_argument("--tts")
    p.add_argument("--kokoro")
    a = p.parse_args()
    texts = []
    for file in ("en_us.json", "tr_tr.json"):
        with open(os.path.join(ASSETS, "lang", file), encoding="utf-8") as f:
            texts.append({k[len(PREFIX):]: v for k, v in json.load(f).items() if re.fullmatch(re.escape(PREFIX) + r"\w+\.\d+", k)})
    if texts[0].keys() != texts[1].keys() or not SAY.keys() <= texts[0].keys():
        raise SystemExit("dil dosyaları ya da SAY uyuşmuyor: %s" % sorted((texts[0].keys() ^ texts[1].keys()) | (SAY.keys() - texts[0].keys())))
    names = sorted(texts[0])
    work = os.path.join(ROOT, "build", "scp990_voice")
    os.makedirs(work, exist_ok=True)
    plan = os.path.join(work, "plan.txt")
    others = [k for k in names if k not in SAY]
    with ThreadPoolExecutor(4) as pool:
        spoken = dict(zip(others, pool.map(lambda k: speak(a.tts, a.kokoro, work, texts[0][k]), others)))
    with open(plan, "w", encoding="utf-8", newline="\n") as f:
        for k in names:
            f.write("%s\t%s\n" % (k, "say\t" + spans(SAY[k]) if k in SAY else "shade\t" + spoken[k]))

    out = os.path.join(ASSETS, "sounds", "scp990", "voice")
    shutil.rmtree(out, ignore_errors=True)
    timing = os.path.join(ROOT, "src", "main", "resources", "scp990_timing.json")
    subprocess.run([a.java, "-cp", os.path.join(ROOT, "build", "tools"), "GenerateScp990Sounds", "voice",
                    os.path.join(ROOT, "tools", "scp990_recording.wav"), plan, out, timing], check=True)
    with open(timing, encoding="utf-8") as f:
        ticks = [v["ticks"] for v in json.load(f).values()]

    path = os.path.join(ASSETS, "sounds.json")
    with open(path, encoding="utf-8") as f:
        raw = f.read()
    # Dosya elle yazılıyor: yalnızca kendi bölümümüz (sonda) yenilenir, gerisine dokunulmaz.
    head = re.sub(r',\s*"scp990\.voice\.[\s\S]*$', "", raw.rstrip().rstrip("}").rstrip())
    rows = ",\n".join('  "scp990.voice.%s": {"subtitle": "subtitles.scpkorku.scp990.voice", "sounds": [{"name": "scpkorku:scp990/voice/%s", "stream": true}]}'
                      % (k, k.replace(".", "_")) for k in names)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(head + ",\n" + rows + "\n}\n")
    with open(path, encoding="utf-8") as f:
        json.load(f)
    print("ok", len(names), "satır,", max(ticks) / 20, "sn en uzun")


if __name__ == "__main__":
    main()
