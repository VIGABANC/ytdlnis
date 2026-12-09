"""Generate the README's extractor-key index from the checked-in test corpus."""

import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
CORPUS = ROOT / "app/src/test/resources/ytdlp_test_corpus.json"
OUTPUT = ROOT / "docs/readme/SUPPORTED_SOURCES.md"

data = json.loads(CORPUS.read_text(encoding="utf-8"))
names = sorted(
    {item["ie"] for item in data["tests"] if item.get("ie")},
    key=str.casefold,
)
lines = [
    "# Extractor corpus index",
    "",
    "Generated from `app/src/test/resources/ytdlp_test_corpus.json` "
    f"(version {data['version']}).",
    f"Unique extractor keys: {len(names)}.",
    "",
    "These are fixture extractor keys, not verified live services. Bundled "
    "patterns are in `app/src/main/assets/ytdlp_extractors.json`.",
    "",
    "## Keys",
    "",
    *[f"- `{name}`" for name in names],
]
OUTPUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
print(f"Wrote {len(names)} extractor keys to {OUTPUT.relative_to(ROOT)}")
