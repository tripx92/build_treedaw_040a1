#!/bin/sh
# golden-тест: рендер демо-сета 16 битов и сверка PCM-хэша с эталоном
set -e
TMP=$(mktemp /tmp/golden.XXXXXX.wav)
trap 'rm -f "$TMP"' EXIT
"$1" --render "$TMP" 16 >/dev/null
ACT=$(python3 -c "import sys,hashlib;d=open(sys.argv[1],'rb').read();i=d.find(b'data');print(hashlib.sha256(d[i+8:]).hexdigest())" "$TMP")
EXP=$(sed -n 1p "$(dirname "$0")/expected_pcm.sha256")
if [ "$ACT" = "$EXP" ]; then echo "golden OK  $ACT"; exit 0; else echo "golden FAIL: $ACT != $EXP"; exit 1; fi
