"""This harness only targets the disposable GitHub-hosted CI machine."""
import os,subprocess,time,secrets,tempfile
from pathlib import Path
import smoke
def run(*a,**kw):
    subprocess.run(a,check=True,**kw)
def main():
    if os.getenv('GITHUB_ACTIONS')!='true' or os.getenv('RUNNER_ENVIRONMENT')!='github-hosted' or not Path('/dev/kvm').exists():
        raise SystemExit('An isolated hosted runner with KVM is required')
    root=Path(os.environ['ANDROID_HOME'])
    os.environ['PATH']=os.pathsep.join([str(root/x) for x in ('platform-tools','emulator','cmdline-tools/latest/bin','build-tools/34.0.0')]+[os.environ['PATH']])
    run('sudo','setfacl','-m',f'u:{os.getuid()}:rw','/dev/kvm')
    image="system-images;android-36;google_apis;x86_64"
    run('sdkmanager','platform-tools','emulator',image)
    home=Path(os.environ['RUNNER_TEMP'])/'nexus-android'
    avd=home/'avd'
    avd.mkdir(parents=True,exist_ok=True)
    os.environ.update(ANDROID_USER_HOME=str(home),ANDROID_EMULATOR_HOME=str(home),ANDROID_AVD_HOME=str(avd))
    run('avdmanager','create','avd','--name','NexusCI','--package',image,'--device','pixel_6','--path',str(avd/'NexusCI.avd'),'--force',input=b'no\n')
    config=avd/'NexusCI.avd'/'config.ini'
    if not config.is_file():raise RuntimeError('Missing generated AVD configuration')
    (avd/'NexusCI.ini').write_text('avd.ini.encoding=UTF-8\npath='+str(config.parent)+'\ntarget=android-36\n')
    with tempfile.TemporaryDirectory() as tmp:
        env=dict(os.environ,ONE_TIME_PASS=secrets.token_hex(24))
        ks=tmp+'/ci.p12'
        run('keytool','-genkeypair','-keystore',ks,'-storepass:env','ONE_TIME_PASS','-alias','ci','-keyalg','RSA','-keysize','2048','-validity','2','-dname','CN=Nexus-CI-Only',env=env)
        run('apksigner','sign','--ks',ks,'--ks-pass','env:ONE_TIME_PASS','--out','ci-device.apk','candidate/NEXUS-unsigned.apk',env=env)
    run('adb','start-server')
    run('df','-h',str(Path.home()))
    run('emulator','-accel-check')
    run('emulator','-list-avds')
    os.environ['ANDROID_EMULATOR_WAIT_TIME_BEFORE_KILL']='5'
    emu=subprocess.Popen(['emulator','-avd','NexusCI','-port','5562','-no-window','-no-audio','-no-snapshot','-no-boot-anim','-gpu','swiftshader_indirect','-camera-back','none','-memory','2048','-cores','2','-feature','-Vulkan'],stdout=None)
    try:
        until=time.monotonic()+240
        while time.monotonic()<until:
            if emu.poll() is not None:raise RuntimeError(f'Emulator closed: {emu.returncode}')
            try:
                if smoke.shell('getprop','sys.boot_completed').strip()=='1':break
            except subprocess.SubprocessError:pass
            time.sleep(3)
        else:raise TimeoutError('Android did not boot')
        smoke.shell('input','keyevent','82')
        smoke.main()
    finally:
        emu.terminate()
        try:emu.wait(timeout=10)
        except subprocess.TimeoutExpired:emu.kill()
if __name__=='__main__':main()
