"""Optional offline JVM UI test dependencies. Not used in the Android app."""
from hashlib import sha256
import os
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory
from zipfile import ZipFile

root = Path(os.environ["ROBO_DIR"]).resolve()
(root / "platforms").mkdir(exist_ok=True, parents=True)
for line in Path(__file__).with_name("robo.lock").read_text().splitlines():
    digest, artifact = line.split()
    group, name, version = artifact.split(":")
    aar = group.startswith("androidx.")
    repo = "https://dl.google.com/dl/android/maven2" if aar else "https://repo.maven.apache.org/maven2"
    folder = root / "platforms" if name == "android-all" else root
    target = folder / (f"{name}-{version}" + (".aar" if aar else ".jar"))
    url = f"{repo}/{group.replace('.', '/')}/{name}/{version}/{target.name}"
    with TemporaryDirectory(dir=folder) as tmp:
        source = target if target.exists() else Path(tmp) / "download"
        if not source.exists():
            run(["curl", "--retry", "2", "-fsSL", url, "-o", source], check=True)
        if sha256(source.read_bytes()).hexdigest() != digest:
            raise SystemExit(f"Checksum failed for {target.name}")
        if source != target:
            source.replace(target)
    if aar:
        with ZipFile(target) as archive:
            target.with_suffix(".jar").write_bytes(archive.read("classes.jar"))
