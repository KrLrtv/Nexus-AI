from pathlib import Path
import base64, hashlib, re, sys, struct

root=Path(__file__).resolve().parents[1]
fw=root/'firmware'
out=fw/'out'
def require(ok):
    if not ok: raise ValueError('Asset mismatch')
key=(fw/'Nexus20/Key.h').read_text()
der=bytes(map(int,re.search(r'otaPub\[\]=\{([0-9,]+)\}',key)[1].split(',')))
require(hashlib.sha256(der).hexdigest()=='6d0f2af09e5ed8c41862cd0945fd9508eb274d804c8acc7e86fa44a161da04d7')
def put(f,data):
    if f.exists(): require(f.read_bytes()==data)
    else:
        with f.open('xb') as stream: stream.write(data)
put(fw/'verify.der',der)
if sys.argv[1:]==['--public-key']: sys.exit(0)
image=(out/'Nexus20.ino.bin').read_bytes()
merged=(out/'Nexus20.ino.merged.bin').read_bytes()
pkg=Path(sys.argv[1]).read_bytes()
require(len(merged)==8388608 and 1024<=len(image)<=0x1f0000)
require(pkg[144:]==image and pkg[:24]==b'NXOTA001M5StickCPlus2'.ljust(24,b'\0'))
require(struct.unpack_from('<III',pkg,24)==(0x8201,310,len(image)))
require(hashlib.sha256(image).digest()==pkg[36:68])
assets=root/'app/src/main/assets'
assets.mkdir(parents=True,exist_ok=True)
for name,data in {'verify.der':der,'loader.bin':merged[4096:32768],
                  'layout.bin':merged[32768:36864],'select.bin':merged[57344:65536],
                  'firmware.bin':image,'signed.nxo':pkg,
                  'read.bin':base64.b64decode((root/'reader/read.b64').read_bytes())}.items():
    put(assets/name,data)
print('Assets prepared. Run integration tests before signing.')
