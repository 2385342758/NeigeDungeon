"""Prepare the two Paper compile classpaths without starting a Minecraft server."""
import hashlib
import os
import subprocess
from pathlib import Path
from time import sleep
from urllib.request import Request, urlopen
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
PLATFORMS = ROOT / "platforms"
JAVA = Path(os.environ["JAVA_HOME"]) / "bin" / ("java.exe" if os.name == "nt" else "java")


def download(url, dest, digest):
    if dest.is_file() and hashlib.sha256(dest.read_bytes()).hexdigest() == digest:
        return
    dest.parent.mkdir(parents=True, exist_ok=True)
    req = Request(url, headers={"User-Agent": "NeigeDungeon-CI/1 (https://github.com/Neige7/NeigeDungeon)"})
    for attempt in range(3):
        try:
            with urlopen(req, timeout=120) as response:
                data = response.read()
            if hashlib.sha256(data).hexdigest() != digest:
                raise IOError(f"Checksum mismatch: {dest.name}")
            dest.write_bytes(data)
            return
        except OSError:
            if attempt == 2:
                raise
            sleep(2 ** attempt)


def prepare(mc, build, directory, platform, paper_sha, engine_sha, mobs_sha):
    base = PLATFORMS / mc / directory
    name = f"paper-{mc}-{build}.jar"
    clip = ROOT / "build/ci" / name
    download(f"https://fill-data.papermc.io/v1/objects/{paper_sha}/{name}", clip, paper_sha)
    with ZipFile(clip) as jar:
        digest, url, filename = jar.read("META-INF/download-context").decode().strip().split("\t")
    download(url, base / "cache" / filename, digest)
    subprocess.run([JAVA, "-Dpaperclip.patchonly=true", "-jar", clip], cwd=base, check=True)
    if not (base / f"versions/{mc}/paper-{mc}.jar").is_file() or not (base / "libraries").is_dir():
        raise RuntimeError(f"Missing Paper {mc} compile inputs")
    for plugin, version, sha in (("NeigeEngine", "1.10.0", engine_sha), ("NeigeMobs", "1.3.0", mobs_sha)):
        name = f"{plugin}-MC{mc}-ServerPlugin-{platform}-v{version}.jar"
        download(f"https://github.com/Neige7/{plugin}/releases/download/{version}/{name}",
                 base / "plugins" / f"{plugin}.jar", sha)


if __name__ == "__main__":
    download("https://repo.helpch.at/releases/me/clip/placeholderapi/2.11.6/placeholderapi-2.11.6.jar",
             PLATFORMS / "PlaceholderAPI-2.11.6.jar", "b20cb09db1cd79f76b9172e5114dfde6f34c558069e3bd7b72b14f718bc5dffd")
    prepare("26.3", 277, "paper-resource-server", "Paper-Folia",
            "7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425",
            "af5b4c78c476ad8d5b3c063f3caeb583277960c3ad48ff238dade7d6c857716c",
            "c2b085ab964935759a6f3c43b5a4d7e50833bdb17b80bf1cba5534da49122000")
    prepare("1.20.1", 117, "paper", "Paper",
            "2a17a7c414e23a34ef8dba514bc2f2d0321afa28b44821bbbcc4ec68f6027606",
            "11a07a3ad89cd6ef811df5d543e0d1e9d9211e9b0a43b12156ac39ca4a7bf3a7",
            "581b67e2e1fa8d3d85a84d277adaa0d68dbf443b17c5c2d9b8b2e125479f1e9a")
