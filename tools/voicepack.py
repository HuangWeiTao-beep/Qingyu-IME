"""Package the three unmodified, pinned local model downloads for Android import."""
from pathlib import Path
from hashlib import sha256
from sys import argv
import zipfile
hashes={
 'zh.tzf.gz':'533cd1ccf30fc6f4e0308dfa81f80f0323bacc51a927c1850a24e7a8e176bb59',
 'en-ru-uk.tzf.gz':'5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53',
 'silero_vad.onnx.gz':'4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13'
}
src=Path(argv[1])
notices=Path(__file__).resolve().parents[1]/'app/src/main/assets/notices'
with zipfile.ZipFile(argv[2],'w') as z:
    def add(name,data):
        z.writestr(zipfile.ZipInfo(name,(2026,1,1,0,0,0)),data)
    for name,digest in hashes.items():
        b=(src/name).read_bytes()
        if sha256(b).hexdigest()!=digest:raise ValueError(name)
        add(name,b)
    add('LICENSE',(notices/'Models-Apache2.txt').read_bytes())
    add('Silero-MIT.txt',(notices/'snakers4.LICENSE').read_bytes())
    add('NOTICE.txt','TelegramMessenger/TinyASR, Apache-2.0. Original unchanged model files. Silero VAD (MIT).\nhttps://huggingface.co/TelegramMessenger/TinyASR/tree/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models\nTraining data attribution: YODAS v3, ESPnet, CC BY 3.0, https://huggingface.co/datasets/espnet/yodas3\n')
print(sha256(Path(argv[2]).read_bytes()).hexdigest())
