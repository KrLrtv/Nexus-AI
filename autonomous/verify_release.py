"""Verify the sealed Link 3.1 APK locally. Requires Python 3.10+, cryptography and Android build tools."""
import argparse
import hashlib
from pathlib import Path
import re
import struct
import subprocess
from zipfile import ZipFile

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

SIGNER = "302ae1859ce92dd3a8a8f6685df43ee4d04f1ba087f14664051db954d9b76e45"
OTA = "6d0f2af09e5ed8c41862cd0945fd9508eb274d804c8acc7e86fa44a161da04d7"
PINS = {
    "loader.bin": "7c17d7b33e0b8fa22be8b283a7e9e3377c62b4f6c9dfb3b63fe452c2fdfe99d4",
    "layout.bin": "5cc205330f32604ebd88ad5a141a7bcbeed73360c41a12563fffbccb7f00ee99",
    "select.bin": "f94c5d786a7a8fab06ac5d10e33bf37711a6697636dc037559ea19cc410a17f0",
    "read.bin": "415b3eb2605c092815dd036dca779c12341619400d023b45dc1d65a3e18ac876",
}

def require(ok, message):
    if not ok:
        raise ValueError(message)

def sha(data):
    return hashlib.sha256(data).hexdigest()

def firmware(image, package, der, trusted):
    require(sha(der) == trusted, "Unexpected OTA signer")
    require(1024 <= len(image) <= 0x1f0000 and image[0] == 0xe9, "Invalid ESP32 image")
    require(package[144:] == image, "OTA and USB images differ")
    require(package[:24] == b"NXOTA001M5StickCPlus2".ljust(24,b"\0"), "Wrong board")
    require(struct.unpack_from("<III",package,24) == (0x8201,310,len(image)), "Wrong release or size")
    require(package[36:68] == hashlib.sha256(image).digest(), "Invalid firmware digest")
    n = package[68]
    require(68 <= n <= 72 and not any(package[69+n:144]), "Noncanonical signature")
    key = serialization.load_der_public_key(der)
    key.verify(package[69:69+n],package[:68],ec.ECDSA(hashes.SHA256()))

def metadata(cert, manifest):
    pins = re.findall(r"(?m)^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]{64})\s*$",cert)
    require(pins == [SIGNER], "Unexpected app signer")
    require(re.search(r"(?m)^package: name='app\.nexus\.lab' versionCode='32' versionName='3\.1'(\s|$)",manifest), "Unexpected app version")

def verify(apk, tools, java):
    original = sha(apk.read_bytes())
    def run(*cmd):
        return subprocess.check_output(cmd, encoding="utf-8", errors="replace")
    ext = ".exe" if (tools/"aapt.exe").exists() else ""
    cert = run(java,"-jar",tools/"lib/apksigner.jar","verify","--print-certs",apk)
    metadata(cert,run(tools/("aapt"+ext),"dump","badging",apk))
    run(tools/("zipalign"+ext),"-c","4",apk)
    with ZipFile(apk) as z:
        require(len(z.namelist()) == len(set(z.namelist())), "Duplicate ZIP entries")
        def asset(name):
            item = z.getinfo("assets/"+name)
            require(item.file_size <= 0x1f0000+144,"Oversize asset")
            return z.read(item)
        for f,digest in PINS.items():
            require(sha(asset(f)) == digest,"Bad "+f)
        firmware(asset("firmware.bin"),asset("signed.nxo"),asset("verify.der"),OTA)
    require(original == sha(apk.read_bytes()),"Package changed during inspection")
    print("PASS Link 3.1 / M5StickC Plus2 310 / SHA-256", original)

if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("apk", type=Path)
    p.add_argument("build_tools", type=Path)
    p.add_argument("--java", default="java")
    args = p.parse_args()
    verify(args.apk, args.build_tools, args.java)
