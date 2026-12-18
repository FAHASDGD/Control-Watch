"""Check the results of the official dual-core sysbuild and collect the development package."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
from uuid import UUID
from zipfile import ZipFile, ZIP_DEFLATED

here = Path(__file__).resolve().parent
fw = Path(sys.argv[1]).resolve()
build = fw / "build"
update = build / "dfu_application.zip"
sdk = Path(os.environ["ZEPHYR_SDK_INSTALL_DIR"])
images = {
    "app.signed.bin": ("0", "healthypi_move", build / "app/zephyr/zephyr.signed.bin"),
    "ipc_radio.bin": ("1", "healthypi_move/nrf5340/cpunet", build / "signed_by_mcuboot_and_b0_ipc_radio.bin"),
}


def require(ok, message):
    if not ok:
        sys.exit(message)


with ZipFile(update) as archive:
    require(sorted(archive.namelist()) == sorted([*images, "manifest.json"]), "Unexpected DFU contents")
    records = json.loads(archive.read("manifest.json"))["files"]
    require(sorted(r["file"] for r in records) == sorted(images), "Expected both core images")
    for record in records:
        name = record["file"]
        index, board, path = images[name]
        require(record["soc"] == "nrf5340" and record["board"] == board
                and str(record["image_index"]) == index, f"Incorrect target for {name}")
        data = archive.read(name)
        require(len(data) == record["size"] and data == path.read_bytes(), f"Image mismatch: {name}")
        subprocess.run(["imgtool", "verify", "-k", fw / "app/keys/root-ec-p256.pem", path], check=True)
        if index == "0":
            print(f"Signed app: {len(data)} bytes")
            require(len(data) <= 852000, "Exceeded upstream CI size limit")
            for suffix in (1, 2):
                uuid = UUID(f"7217a00{suffix}-42ac-43bd-966c-1601ab2470be")
                require(uuid.bytes[::-1] in data, f"Missing focus UUID {uuid}")

out = here.parent / "dist"
out.mkdir(exist_ok=True)
target = out / "ControlWatch-firmware-dev.zip"
with ZipFile(target, "w", compression=ZIP_DEFLATED) as archive:
    archive.write(update, update.name)
    archive.writestr("SHA256SUMS", hashlib.sha256(update.read_bytes()).hexdigest() + "  dfu_application.zip\n")
    archive.write(here.parent / "READ.md", "READ.md")
    archive.write(here / "modules.lock", "modules.lock")
    for name in ("LICENSE", "LICENSE.md", "THIRD_PARTY.md", "KNOWN_ISSUES.md",
                 "app/src/ui/fonts/OFL.txt", "app/src/ui/fonts/LICENSE-Apache-2.0.txt"):
        archive.write(fw / name, "notices/healthypi_move/" + name)
    for file in (fw / "LICENSES").glob("*.txt"):
        archive.write(file, "notices/healthypi_move/LICENSES/" + file.name)
    for name in ("nrf/LICENSE", "nrfxlib/LICENSE", "zephyr/LICENSE", "bootloader/mcuboot/LICENSE",
                 "modules/lib/gui/lvgl/LICENCE.txt", "modules/fs/littlefs/LICENSE.md",
                 "modules/lib/zcbor/LICENSE", "modules/lib/open-amp/open-amp/LICENSE.md",
                 "modules/hal/libmetal/libmetal/LICENSE.md", "modules/hal/nordic/zephyr/LICENSE.txt",
                 "modules/hal/cmsis/LICENSE.txt", "modules/hal/cmsis_6/LICENSE", "modules/lib/cmsis-dsp/LICENSE",
                 "modules/crypto/mbedtls/LICENSE", "modules/crypto/tf-psa-crypto/LICENSE",
                 "modules/crypto/oberon-psa-crypto/LICENSE"):
        archive.write(fw.parent / name, "notices/" + name)
    for file in (sdk / "gnu/arm-zephyr-eabi/share/licenses/picolibc").glob("COPYING*"):
        archive.write(file, "notices/picolibc/" + file.name)
print(target)
