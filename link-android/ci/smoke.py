"""Run only on the dedicated disposable emulator created by ci/emulate.py."""
import json,re,subprocess,time,xml.etree.ElementTree as ET
from pathlib import Path
out=Path('candidate')
def adb(*args,raw=False):
    data=subprocess.check_output(['adb','-s','emulator-5562',*args],timeout=30)
    return data if raw else data.decode('utf8','replace')
def shell(*args):return adb('shell',*args)
def screen(name):
    data=adb('exec-out','screencap','-p',raw=True)
    if not data.startswith(b'\x89PNG'):raise RuntimeError('invalid screenshot')
    (out/(name+'.png')).write_bytes(data)
def locate(label,click=False):
    print("Looking for",label,flush=True)
    root=ET.Element("empty")
    end=time.monotonic()+50
    while time.monotonic()<end:
        time.sleep(.5)
        if 'dumped' not in shell('uiautomator','dump','/sdcard/nexus-ui.xml'):continue
        root=ET.fromstring(adb('exec-out','cat','/sdcard/nexus-ui.xml'))
        for e in reversed(list(root.iter("node"))):
            if e.get('package')!='app.nexus.lab' or e.get('text')!=label:continue
            if click:
                l,t,r,b=map(int,re.findall(r'\d+',e.get('bounds')))
                shell('input','tap',str((l+r)//2),str((t+b)//2))
            return
    print('Visible labels:',[e.get('text','')[:50] for e in root.iter('node') if e.get('text')][:25],flush=True)
    print(shell('logcat','-d','-b','crash')[-2000:])
    screen('failure')
    raise RuntimeError('Missing UI: '+label)
def main():
    if shell('getprop','ro.kernel.qemu').strip()!='1' or shell('getprop','ro.build.version.sdk').strip()!='36':raise RuntimeError('Unexpected target')
    shell('settings','put','global','window_animation_scale','0')
    shell('settings','put','global','transition_animation_scale','0')
    shell('settings','put','global','animator_duration_scale','0')
    if 'Success' not in adb('install','-r','ci-device.apk'):raise RuntimeError('Install failed')
    for theme in ['no','yes']:
        shell('cmd','uimode','night',theme)
        shell('am','force-stop','app.nexus.lab')
        shell('am','start','-W','-n','app.nexus.lab/.Start')
        locate('Чем помочь?')
        screen('home-'+theme)
        for tab,mark in [('Стик','Самопроверка · 20 сценариев'),('Память','Создать копию'),('Навыки','Обучить по примерам'),('Эволюция','Разработка приложения'),('Чат','Чем помочь?')]:
            locate(tab,True)
            locate(mark)
        locate('Стик',True)
        locate('Самопроверка · 20 сценариев',True)
        locate('20 из 20 · симуляция')
        screen('checks-'+theme)
    r=out/'report.json'
    obj=json.loads(r.read_text())
    obj["emulator"]="passed_api36_two_themes_five_tabs_restart_20_checks"
    r.write_text(json.dumps(obj,indent=2))
if __name__=="__main__":main()
