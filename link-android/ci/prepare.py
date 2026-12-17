"""Only admit declarative, bounded operations. No paths or source from workflow inputs."""
import os, json, re, sys, pathlib
ops=set("trim lower upper first last letters digits spaces dash underscore compact reverse words length unique sort lines initials after before".split())
def validate(raw):
    if len(raw.encode())>8192: raise ValueError()
    v=json.loads(raw)
    if type(v)!=list or len(v)>20: raise ValueError()
    names={"цифры","инициалы","метка","список"}
    for row in v:
        if type(row)!=dict or set(row)!={"name","code"}: raise ValueError()
        name,code=row["name"],row["code"]
        if not isinstance(name,str) or not re.fullmatch('[а-яёa-z]{2,30}',name) or name in names: raise ValueError()
        names.add(name)
        if not isinstance(code,str) or len(code)>64 or len(code.split(" "))>5 or set(code.split(" "))-ops: raise ValueError()
    return [{"name":"список","code":"unique sort"}]+v
if __name__=="__main__":
    try: rules=validate(os.environ.get("PROPOSAL","[]"))
    except (ValueError,RecursionError): sys.exit("Invalid proposal. Check format, duplicate names or unsupported actions.")
    pathlib.Path("requested.json").write_text(json.dumps(rules,ensure_ascii=False),encoding="utf-8")
