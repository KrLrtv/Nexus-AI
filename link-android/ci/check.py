from pathlib import Path
import hashlib, json, os, zipfile, re
from prepare import validate
def require(cond):
    if not cond: raise RuntimeError("Candidate verification failed")
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
for bad in ['{}','[null]','[{"name":"новый","code":"exec"}]','[{"name":"метка","code":"sort"}]','[{"name":"новый","code":"sort","extra":0}]','[{"name":"../","code":"sort"}]','[{"name":"новый","code":"upper\\nlower"}]','[{"name":"новый","code":"upper lower upper lower upper lower"}]']:
    try:validate(bad)
    except ValueError:continue
    raise RuntimeError("Invalid proposal accepted")
d=Path("candidate")
report=json.loads((d/"report.json").read_text("utf-8-sig"))
apk=d/"NEXUS-unsigned.apk"
source=d/"Builtins.java"
require(report["status"]=="awaiting_review" and not report["published"])
require(sha(source)==report["source_sha256"].lower() and sha(apk)==report["unsigned_sha256"].lower())
require(0<apk.stat().st_size<33554432)
with zipfile.ZipFile(apk) as z:
    require(z.testzip() is None and len(z.namelist())==len(set(z.namelist())))
    require("AndroidManifest.xml" in z.namelist() and b"app/nexus/lab/Builtins;" in z.read("classes.dex"))
    require(not any(n.lower().endswith((".key",".p12",".jks",".pem")) for n in z.namelist()))
rules=json.loads(Path("requested.json").read_text("utf8"))
generated=re.findall(r'\{"([^"]+)","([^"]+)"\}',source.read_text("utf8"))
require(len(generated)==len(rules)+3)
require(all((r["name"],r["code"]) in generated for r in rules))
report.update(commit=os.getenv("GITHUB_SHA","local"),package="app.nexus.lab",version_code=7,version_name="1.5",modules=len(generated),bytes=apk.stat().st_size,proposal_sha256=sha(Path("requested.json")),signed=False,emulator="not_run")
(d/"report.json").write_text(json.dumps(report,indent=2),"utf8")
print("OK: archive, digests, proposal, 8 rejection tests and",len(generated),"modules")
