"""Verify NeigeDungeon skill references, bilingual manuals and public examples without launching a server."""
from pathlib import Path
import re
import sys
from urllib.parse import unquote

SKILL = Path(__file__).resolve().parents[1]
ROOT = SKILL.parents[2]
DOCS = ROOT / "docs"
ENGLISH = DOCS / "i18n/en/docusaurus-plugin-content-docs/current"
RESOURCES = ROOT / "server-plugin/src/main/resources"
JAVA = "pers/neige/dungeon"
SYMBOL = re.compile(r"`([a-z0-9-]+):([A-Z]\w*|[\w.]+\.[A-Z]\w*)(?:#(\w+))?`")


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8") if path.is_file() else ""


def has_symbol(module: str, name: str, member: str) -> bool:
    for source in ("main", "modern"):
        path = ROOT / module / "src" / source / "java" / JAVA / (name.replace(".", "/") + ".java")
        if not path.is_file():
            continue
        if not member or re.search(rf"(?m)^    [\w@<>,.? \[\]]+\b{member}\s*(?:\(|=|;)", read(path)):
            return True
    return False


def check_links(page: Path, errors: list[str]) -> set[Path]:
    links = set()
    body = re.sub(r"(?ms)^```.*?^```[ \t]*$", "", read(page))
    for link in re.findall(r"\]\(([^)#\s]+)(?:#[^)]*)?\)", body):
        if "://" in link or link.startswith("mailto:"):
            continue
        path = (page.parent / unquote(link)).resolve()
        if not path.is_relative_to(ROOT) or not path.is_file():
            errors.append(f"Broken link in {page.relative_to(ROOT)}: {link}")
        links.add(path)
    return links


def main() -> int:
    errors = []
    entry = SKILL / "SKILL.md"
    references = sorted((SKILL / "references").glob("*.md"))
    routes = check_links(entry, errors)
    links = routes.copy()
    for page in references:
        if page not in routes:
            errors.append(f"Unlinked skill reference: {page.name}")
        links.update(check_links(page, errors))
    content = "\n".join(read(page) for page in [entry, *references])
    symbols = set(SYMBOL.findall(content))
    for module, name, member in sorted(symbols):
        if not has_symbol(module, name, member):
            errors.append(f"Missing source symbol: {module}:{name}#{member}")

    samples = {f for f in RESOURCES.rglob("*.yml") if f.parent.name != "migrations" and f.name != "plugin.yml"}
    examples = set((ROOT / "examples").rglob("*.yml"))
    maps = set((ROOT / "examples/terrain").rglob("*.mca"))
    for sample in sorted((samples | examples | maps) - links):
        errors.append(f"Missing example link: {sample.relative_to(ROOT)}")

    version = re.search(r"(?m)^version=(\S+)", read(ROOT / "gradle.properties"))[1]
    for folder in (ROOT, DOCS):
        for name in ("README.md", "README.en.md"):
            page = folder / name
            check_links(page, errors)
            if version not in read(page):
                errors.append(f"Missing {version}: {page.relative_to(ROOT)}")
    for folder in (RESOURCES / "migrations", DOCS / "i18n/en/migrations"):
        if not read(folder / f"{version}.md").strip():
            errors.append(f"Missing {version} notes in {folder.relative_to(ROOT)}")
    if f'version: "{version}"' not in read(RESOURCES / "migrations/index.yml") or version not in read(entry):
        errors.append("Skill or release index does not match gradle.properties")

    sidebar = read(DOCS / "sidebars.js")
    groups = re.findall(r"group\([^,]+,\s*\[([^]]*)\]", sidebar)
    ids = set(re.findall(r"""['"]([a-z][\w-]*)['"]""", "\n".join(groups)))
    for base in (DOCS, ENGLISH):
        pages = {base / (slug + ".md") for slug in ids}
        files = {p for p in base.glob("*.md") if not p.name.startswith("README")}
        for page in sorted(pages ^ files):
            errors.append(f"Manual/sidebar mismatch: {page.relative_to(ROOT)}")
        linked = links & files
        for page in sorted(pages ^ linked):
            errors.append(f"Skill/sidebar mismatch: {page.relative_to(ROOT)}")
        for page in sorted(pages):
            check_links(page, errors)
    for slug in sorted(ids):
        chinese = read(DOCS / (slug + ".md")).strip()
        english = read(ENGLISH / (slug + ".md")).strip()
        if not chinese or not english or chinese == english:
            errors.append(f"Missing or untranslated manual: {slug}")

    if not ids or not symbols or not references or not examples or not maps or not samples:
        errors.append("Missing manual IDs, Java symbols, skill references, maps or example files")
    print(f"{len(symbols)} symbols, {len(maps)} region files, {len(samples)} bundled examples, "
          f"{len(examples)} standalone examples, {len(ids)} manual page pairs, {len(errors)} errors")
    for error in errors:
        print(error)
    return int(bool(errors))


if __name__ == "__main__":
    sys.exit(main())
