#!/usr/bin/env python3
"""
Descarrega imagens de cartas Pokémon a partir da TCGdex (https://assets.tcgdex.net/en)
para a pasta de assets do Angular, usando `imagens_pokemon_mapeamento.csv` (ou o CSV da BD).

Uso:
  python baixar_imagens_tcgdex.py --csv imagens_pokemon_mapeamento.csv --out public/assets/pokemon
"""

import argparse
import csv
import json
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

API_SETS_URL = "https://api.tcgdex.net/v2/en/sets"
API_SET_DETAIL_URL = "https://api.tcgdex.net/v2/en/sets/{set_id}"

# Mapeamento manual opcional de código da tua BD -> setId na TCGdex (ajusta conforme necessário)
DEFAULT_SET_MAP = {
    "OBF EN": "sv03",      # Obsidian Flames (Scarlet & Violet)
    "POR EN": "me03",      # Perfect Order (Mega Evolution)
    "CHR EN": "me04",      # Chaos Rising (Mega Evolution)
    "PBL EN": "me05",      # Pitch Black (Mega Evolution)
    "DLR EN": "me06",      # Delta Reign (Mega Evolution)
    "30TH EN": "30th",     # 30th Celebration
    "30THC EN": "30th-c",  # 30th Classic Collection
    "MCD EN": None,        # Ajustar se existir na TCGdex
}


def fetch_json(url: str, timeout: int = 20):
    req = urllib.request.Request(url, headers={"User-Agent": "LareiraDoNinho-AssetFetcher/1.0"})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return json.loads(resp.read().decode("utf-8"))


def download_bytes(url: str, timeout: int = 25):
    req = urllib.request.Request(url, headers={"User-Agent": "LareiraDoNinho-AssetFetcher/1.0"})
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        return resp.read()


def normalize_num(num: str) -> str:
    s = (num or "").strip()
    if s.isdigit():
        return str(int(s))
    return s.lower()


def slugify_code(code: str) -> str:
    s = (code or "set").strip().lower()
    s = s.replace(" ", "-")
    return re.sub(r"[^a-z0-9_-]", "", s) or "set"


def main():
    parser = argparse.ArgumentParser(description="Baixar imagens da TCGdex para assets locais.")
    parser.add_argument("--csv", default="imagens_pokemon_mapeamento.csv", help="Caminho para o CSV de cartas/mapeamento")
    parser.add_argument("--out", default="public/assets/pokemon", help="Pasta base de destino dos assets")
    parser.add_argument("--quality", default="high", choices=["high", "low"], help="Qualidade TCGdex")
    parser.add_argument("--ext", default="webp", choices=["webp", "png"], help="Extensão TCGdex")
    parser.add_argument("--set-map", default="", help="JSON opcional a sobrescrever DEFAULT_SET_MAP")
    parser.add_argument("--delay", type=float, default=0.08, help="Pausa entre downloads (segundos)")
    parser.add_argument("--overwrite", action="store_true", help="Sobrescrever ficheiros já existentes")
    args = parser.parse_args()

    csv_path = Path(args.csv)
    if not csv_path.exists():
        print(f"CSV não encontrado: {csv_path}", file=sys.stderr)
        sys.exit(1)

    set_map = dict(DEFAULT_SET_MAP)
    if args.set_map:
        set_map.update(json.loads(args.set_map))

    # 1. Obter lista de sets da TCGdex para validar IDs
    tcgdex_sets = {}
    try:
        sets_list = fetch_json(API_SETS_URL)
        for s in sets_list:
            tcgdex_sets[s.get("id", "").lower()] = s.get("name", "")
        print(f"TCGdex: {len(tcgdex_sets)} sets carregados.")
    except Exception as e:
        print(f"Aviso: não foi possível consultar {API_SETS_URL}: {e}", file=sys.stderr)

    # Cache de detalhes de sets (localId -> cardId)
    set_cards_cache = {}

    def get_set_cards(tcgdex_set_id: str):
        if tcgdex_set_id in set_cards_cache:
            return set_cards_cache[tcgdex_set_id]
        detail = fetch_json(API_SET_DETAIL_URL.format(set_id=tcgdex_set_id))
        mapping = {}
        for c in detail.get("cards", []):
            local_id = str(c.get("localId", "")).strip()
            card_id = str(c.get("id", "")).strip()
            if local_id and card_id:
                mapping[normalize_num(local_id)] = card_id
        set_cards_cache[tcgdex_set_id] = mapping
        return mapping

    out_base = Path(args.out)
    downloaded = 0
    skipped = 0
    missing = 0
    relatorio = []

    with csv_path.open("r", encoding="utf-8") as f:
        reader = csv.DictReader(f)
        rows = list(reader)

    for row in rows:
        codigo = (row.get("codigo") or "").strip()
        num_carta = (row.get("numero_carta") or "").strip()
        variante = (row.get("variante") or "STANDARD").strip().upper()
        imagem_url = (row.get("imagem_url") or "").strip()

        col_slug = slugify_code(codigo)
        if imagem_url.startswith("/assets/pokemon/"):
            rel_path = imagem_url[len("/assets/pokemon/"):]
            dest_file = out_base / rel_path
        else:
            safe_num = re.sub(r"[^a-z0-9_-]", "-", num_carta.lower().replace("/", "-").replace(" ", "-")) or "card"
            suffix = "-parallel" if variante == "PARALLEL" else ""
            dest_file = out_base / col_slug / f"{safe_num}{suffix}.{args.ext}"

        if dest_file.exists() and not args.overwrite:
            skipped += 1
            relatorio.append((row.get("id", ""), codigo, num_carta, variante, str(dest_file), "SKIP_EXISTS"))
            continue

        tcgdex_set = set_map.get(codigo.upper())
        if not tcgdex_set:
            missing += 1
            relatorio.append((row.get("id", ""), codigo, num_carta, variante, str(dest_file), "NO_SET_MAPPING"))
            continue

        # Ignorar promos/variants com prefixo MEP/VAR/CC se não forem numéricos simples
        if not re.fullmatch(r"[0-9]+[a-zA-Z]*", num_carta):
            missing += 1
            relatorio.append((row.get("id", ""), codigo, num_carta, variante, str(dest_file), "NON_STANDARD_NUMBER"))
            continue

        try:
            cards_map = get_set_cards(tcgdex_set)
            card_id = cards_map.get(normalize_num(num_carta))
            if not card_id:
                missing += 1
                relatorio.append((row.get("id", ""), codigo, num_carta, variante, str(dest_file), "NOT_IN_SET"))
                continue

            # TCGdex asset URL padrão: https://assets.tcgdex.net/en/<serie>/<setId>/<localId>/<quality>.<ext>
            # Como o endpoint de detalhe dá o `id` completo (ex: sv03-026), tentamos primeiro via /v2/en/cards/{id}
            card_json = fetch_json(f"https://api.tcgdex.net/v2/en/cards/{card_id}")
            base_img = card_json.get("image")
            if not base_img:
                missing += 1
                relatorio.append((row.get("id", ""), codigo, num_carta, variante, str(dest_file), "NO_IMAGE_FIELD"))
                continue

            asset_url = f"{base_img}/{args.quality}.{args.ext}"
            data = download_bytes(asset_url)

            dest_file.parent.mkdir(parents=True, exist_ok=True)
            dest_file.write_bytes(data)
            downloaded += 1
            relatorio.append((row.get("id", ""), codigo, num_carta, variante, str(dest_file), f"OK ({asset_url})"))

            if args.delay > 0:
                time.sleep(args.delay)
        except urllib.error.HTTPError as e:
            missing += 1
            relatorio.append((row.get("id", ""), codigo, num_carta, variante, str(dest_file), f"HTTP_{e.code}"))
        except Exception as e:
            missing += 1
            relatorio.append((row.get("id", ""), codigo, num_carta, variante, str(dest_file), f"ERR_{type(e).__name__}"))

    report_path = Path("tcgdex_download_report.csv")
    with report_path.open("w", newline="", encoding="utf-8") as rf:
        writer = csv.writer(rf)
        writer.writerow(["id", "codigo", "numero_carta", "variante", "dest_file", "status"])
        writer.writerows(relatorio)

    print(f"Concluído -> baixadas: {downloaded}, ignoradas: {skipped}, em falta/não mapeadas: {missing}")
    print(f"Relatório guardado em: {report_path}")


if __name__ == "__main__":
    main()
