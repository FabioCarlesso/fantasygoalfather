#!/usr/bin/env python3
"""Gera frontend/src/styles/tokens.css a partir de docs/design/tokens.json."""
import json
import os

RAIZ = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
t = json.load(open(os.path.join(RAIZ, "docs", "design", "tokens.json"), encoding="utf-8"))


def bloco(seletor, pares):
    return seletor + " {\n" + "".join("  --{}: {};\n".format(k, v) for k, v in pares) + "}\n"


comuns = []
for grupo in ("font", "font-size", "space", "radius", "shadow"):
    comuns += [("{}-{}".format(grupo, k), v) for k, v in t[grupo].items()]
comuns.append(("touch-target", t["touch-target"]))
status = [("status-" + k, "var(--color-{})".format(v)) for k, v in t["status"].items()]
claro = [("color-" + k, v) for k, v in t["color"]["light"].items()]
escuro = [("color-" + k, v) for k, v in t["color"]["dark"].items()]

css = "/* GERADO por docs/design/gerar_tokens.py a partir de docs/design/tokens.json. Não edite à mão. */\n\n"
css += bloco(":root", comuns + claro + status) + "\n"
css += "@media (prefers-color-scheme: dark) {\n  " + bloco(":root:not([data-theme='light'])", escuro).replace("\n", "\n  ").rstrip() + "\n}\n\n"
css += bloco(":root[data-theme='dark']", escuro)
destino = os.path.join(RAIZ, "frontend", "src", "styles", "tokens.css")
os.makedirs(os.path.dirname(destino), exist_ok=True)
open(destino, "w", encoding="utf-8").write(css)
print("gerado", os.path.relpath(destino, RAIZ))
