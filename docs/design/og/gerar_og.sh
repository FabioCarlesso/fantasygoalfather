#!/usr/bin/env bash
# Gera frontend/public/og.png (1200×630) a partir de og.html, com o Chrome headless.
# Precisa das fontes instaladas no frontend (npm ci em frontend/).
set -euo pipefail
cd "$(dirname "$0")"
CHROME="${CHROME:-google-chrome}"
"$CHROME" --headless=new --disable-gpu --hide-scrollbars --allow-file-access-from-files \
  --window-size=1200,630 --virtual-time-budget=2000 \
  --screenshot="$PWD/../../../frontend/public/og.png" "file://$PWD/og.html"
# Paleta de 256 cores: ~80 KB em vez de ~200 KB (o WhatsApp ignora imagens grandes).
python3 -c "from PIL import Image; Image.open('$PWD/../../../frontend/public/og.png').convert('RGB').quantize(256).save('$PWD/../../../frontend/public/og.png', optimize=True)"
