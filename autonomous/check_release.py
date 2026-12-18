from verify_release import *
from cryptography.exceptions import InvalidSignature

key = ec.generate_private_key(ec.SECP256R1())
der = key.public_key().public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)
image = b"\xe9" + bytes(1023)
header = b"NXOTA001M5StickCPlus2".ljust(24,b"\0") + struct.pack("<III",0x8201,310,len(image)) + hashlib.sha256(image).digest()
while True:
    sig = key.sign(header,ec.ECDSA(hashes.SHA256()))
    if 68 <= len(sig) <= 72:
        break
package = (header+bytes([len(sig)])+sig).ljust(144,b"\0")+image
firmware(image,package,der,sha(der))
cert = "Signer #1 certificate SHA-256 digest: "+SIGNER+"\n"
manifest = "package: name='app.nexus.lab' versionCode='32' versionName='3.1' "
metadata(cert,manifest)
def reject(fn,*params):
    try:
        fn(*params)
    except (ValueError,InvalidSignature):
        return
    raise AssertionError("Unexpected acceptance")

for i in [0,24,28,32,36,68,70,143,144,len(package)-1]:
    changed = bytearray(package)
    changed[i] ^= 1
    reject(firmware,image,bytes(changed),der,sha(der))
reject(firmware,image,package,der,OTA)
reject(metadata,cert+cert,manifest)
reject(metadata,cert,manifest.replace("32","30"))
reject(metadata,cert.replace(SIGNER,"0"*64),manifest)
print("PASS synthetic OTA signature and APK metadata, 14 rejection cases")
