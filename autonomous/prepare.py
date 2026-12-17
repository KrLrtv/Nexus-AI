
from pathlib import Path
import argparse, re, shutil
parser=argparse.ArgumentParser()
parser.add_argument('source',type=Path)
parser.add_argument('dest',type=Path)
parser.add_argument('--ui-fixture',action='store_true')
args=parser.parse_args()
p=args.dest.resolve()
src=args.source.resolve()
if p.exists() or src in p.parents: raise ValueError('Use a new sibling directory')
java=Path('app/src/main/java/app/nexus')
mobile=src/java/'mobile'
if not args.ui_fixture and not (mobile/'Installer.java').is_file(): raise ValueError('Need Link 3.1 with the USB installer')
def read(f):return f.read_text(encoding='utf-8-sig')
def write(f,s):f.write_text(s,encoding='utf-8',newline='\n')
def edit(f,old,new):
 s=read(f)
 if s.count(old)!=1: raise ValueError(str(f)+' unexpected source around '+old[:40])
 write(f,s.replace(old,new))
shutil.copytree(src/'app',p/'app')
for item in ['checks','FreshCheck.java','GatewayCheck.java','build.ps1','recovery','ci','reader','firmware/Nexus20']:
 f=src/item
 if f.is_dir(): shutil.copytree(f,p/item)
 elif f.is_file():shutil.copyfile(f,p/item)
l=p/java/'lab'
m=p/java/'mobile'
f=m/'MainActivity.java'
s=read(f)
usb=not args.ui_fixture
# Keep Android document picker callbacks. Only speech request 17 belonged to the deleted chat.
def trim_chat(block):
 marker='    @Override protected void onActivityResult('
 if marker not in block:return ''
 callback=block[block.index(marker):].split('\n    }',1)[0]+'\n    }\n'
 callback=re.sub(r'(?ms)^        if\(requestCode==17[^\n]*\{.*?^        \}\n','',callback)
 if 'RecognizerIntent' in callback or 'input.' in callback: raise ValueError('Check legacy voice result handler')
 return callback.replace('super.onActivityResult(requestCode,resultCode,data);','super.onActivityResult(requestCode,resultCode,data);if(remote!=null)return;')
callback=trim_chat(s[s.index('    private void chat()'):s.index('    private String mode()')])

def sub(a,b,c):
 global s
 i=s.index(a);j=s.index(b,i);s=s[:i]+c+s[j:]
sub('    private LinearLayout holder','    private final Handler', '''    private LinearLayout holder,bind;
    private EditText pin,api,model;
    private final View[] pages=new View[4];
    private TextView status,start,details,again,forget,serviceNotice,voiceMode,link,check,modeBtn;
    private int page;
''')
sub('    private String[] shown;', '    @Override public void onCreate','')
sub('        TextView logo=', '        if(Build.VERSION.SDK_INT>=35)', '''        boolean isRemote=getIntent().getBooleanExtra("showRemote",false);
        place(bar,action("‹  Назад",MINT,SOFT,this::back),WRAP,WRAP,0,0);
        place(bar,new Space(this),0,1,1,0);
        link=label("",13,MUTED,true);place(bar,link,WRAP,WRAP,0,0);
        add(root,bar,0);
        holder=box(false);place(root,holder,MATCH,0,1,6);
        if(isRemote)remote=new RemotePanel(this,body(2));
        else stick();
''')
sub('        setContentView(root);','    private LinearLayout body','''        setContentView(root);
        select(isRemote?2:state!=null&&state.getInt("page",1)==3?3:1);
        update();
    }
''')
sub('    void select(int n)', '    private void stick()', '''    private void select(int n){
        if(n==3&&pages[3]==null)settings();
        hideIme();page=n;holder.removeAllViews();place(holder,pages[n],MATCH,0,1,0);update();
    }
    private void back(){
        if(installer!=null&&installer.busy()){select(1);toast("Дождись завершения USB.");return;}
        if(page==3)select(1);else finish();
    }
''')
sub('        add(b,title("M5StickC','        LinearLayout p=panel()', '''        add(b,title("Настройки стика"),0);
        installer=new Installer(this,b);
        add(b,label("Подключение по Wi-Fi",18,WHITE,true),18);
''')
sub('        add(b,label("Первое подключение"', '        add(b,label("Голос и экран"', '''        add(b,hint("Включи точку доступа 2,4 ГГц, запусти сервер и введи код со стика в течение двух минут. Используй защищённую сеть. Голос и ответы передаются без шифрования."),8);
''')
sub('        add(b,label("NEXUS    /    Link','    private void activateLocal', '''        option(b,"skills","Доступ к вычислительным навыкам NEXUS");
        option(b,"search","Веб-поиск Gemini для запросов со стика");
        add(b,hint("Поиск зависит от тарифа Google. Для доступа к навыкам начни запрос со слова «Навык»."),6);
        add(b,action("Очистить контекст голоса",MUTED,BG,()->{
            if(hub.busy.get()){toast("Дождись ответа.");return;}
            hub.newChat();toast("Контекст шлюза очищен.");
        }),6);
    }
''')
sub('    private void chat()', '    private String mode()', callback)
sub('        mark(progress,','    @Override protected void onSaveInstanceState', '    }\n')
sub('    @Override public void onBackPressed()', '\n}', '    @Override public void onBackPressed(){back();}')
s=s.replace('if(isDestroyed())return;','if(isDestroyed()||remote!=null)return;').replace('modeBtn.setText(mode());','if(modeBtn!=null)modeBtn.setText(mode());').replace('installer.close();remote.close();','if(installer!=null)installer.close();if(remote!=null)remote.close();').replace('if(code==605)','if(code==605&&remote!=null)').replace('import android.speech.*;','').replace('import android.text.util.Linkify;','').replace('Для ответа на стике не нужен открытый чат.','').replace('Для диалога и поиска нужен ключ Gemini API. Ключ из Termux автоматически не переносится.','Ключ для голосовых запросов со стика. Лимит общий с основным приложением.').replace('add(b,title("Настройки"),0);','add(b,title("Голос и Gemini"),0);')
s=s.replace('        option(b,"mirror","Показывать на стике ответы из чата");\n','')
if not usb:
 s=s.replace('        installer=new Installer(this,b);','').replace('        if(installer!=null&&installer.busy()){select(1);toast("Дождись завершения USB.");return;}','').replace('onDestroy(){remote.close();','onDestroy(){if(remote!=null)remote.close();')
if 'onActivityResult(' in read(f) and 'onActivityResult(' not in s: raise ValueError('Lost Android document callback')
if 'installer.' in callback and 'remote!=null' not in callback: raise ValueError('Review installer forwarding')
if any(key in s for key in ['renderChat','"Чат"','chat();','private void chat()', 'select(0)', 'tabs[','keyHint','input.','RecognizerIntent']):raise ValueError('Old navigation still present')
write(f,s)
if args.ui_fixture:
 edit(l/'MainActivity.java','item("Подключить M5StickC Plus2","Шлюз Wi-Fi 2.0 · голос, чат и пульт. Сервер запускается вручную.",()->startActivity(new Intent(this,app.nexus.mobile.MainActivity.class)));','item("Настройки стика","Wi-Fi и голос",()->startActivity(new Intent(this,app.nexus.mobile.MainActivity.class)));\\n        item("Пульт для техники","Bluetooth",()->startActivity(new Intent(this,app.nexus.mobile.MainActivity.class).putExtra("showRemote",true)));'.replace('\\n','\n'))
else:
 edit(l/'MainActivity.java','"Установить на M5StickC Plus2","USB-OTG · прошивка с нуля · Wi-Fi и сопряжение."','"Настройки стика","M5StickC Plus2 · установка по USB, Wi-Fi и голос"')

# Adapt both settings and remote to the same neutral/accent families as the main UI.
f=m/'Ui.java'
s=read(f)
s=s[:s.index('    View wave(){')]+'}\n'
s=s.replace('static final int BG=', 'static int BG=')
s=s.replace('    int dp(int x)', '''    int tint(String family,int grade,int fallback){
        if(android.os.Build.VERSION.SDK_INT<31)return fallback;
        int id=getResources().getIdentifier("system_"+family+"_"+grade,"color","android");
        return id==0?fallback:getColor(id);
    }
    @Override public void onCreate(android.os.Bundle state){
        super.onCreate(state);
        boolean dark=(getResources().getConfiguration().uiMode&48)==32;
        BG=tint("neutral1",dark?900:50,dark?0xff111514:0xfff3f6f4);
        PANEL=tint("neutral2",dark?800:0,dark?0xff222b29:0xffffffff);
        SOFT=tint("accent1",dark?800:100,dark?0xff17372e:0xffd6f5eb);
        MINT=tint("accent1",dark?200:700,dark?0xff94d6c1:0xff105341);
        WHITE=tint("neutral1",dark?50:900,dark?0xffeef4f1:0xff15201d);
        MUTED=tint("neutral2",dark?200:600,dark?0xffc1cfca:0xff53615d);
        LILAC=tint("accent3",dark?200:700,dark?0xffc1b4ff:0xff4a357a);
        WARN=dark?0xffffb69c:0xff9f2418;
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        if(!dark)getWindow().getDecorView().setSystemUiVisibility(8192|16);
    }
    int dp(int x)''')
if 'void onCreate' not in s:raise ValueError('Missing theme')
write(f,s)

if usb:
 shutil.copyfile(Path(__file__).with_name('UsbProbe.java'),m/'UsbProbe.java')
 edit(p/'build.ps1',"'EspRom','UsbSetup'","'EspRom','UsbProbe','UsbSetup'")
 f=m/'EspRom.java'
 edit(f,'    private int pos,len;', '    private int pos,len,operation,block=-1;')
 edit(f,'throw new Problem("Стик не ответил загрузчику по USB.");','throw new UsbProbe.Timeout(operation,block);')
 edit(f,'        byte[] head=ByteBuffer.', '''        operation=op;
        block=op==3?ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).getInt(4):-1;
        byte[] head=ByteBuffer.''')
 edit(f,'catch(Problem retry){pos=len=0;}','catch(Problem|UsbProbe.Timeout retry){pos=len=0;}')
 edit(f,'if(!synced)throw new Problem("Не удалось войти в загрузчик. Запись не началась. Проверь OTG и кабель передачи данных.");','''if(!synced)throw new UsbProbe.Timeout(8,-1);
        // ROM returns multiple SYNC replies. Drain them before requesting the first register.
        pos=len=0;
        for(int i=0;i<16&&port.receive(pending,40)>0;i++){}''')
 edit(f,'           port.sendBytes(new byte[]{82});','           operation=82;block=n;\n           port.sendBytes(new byte[]{82});')
 f=m/'UsbLink.java'
 s=read(f)
 sub('                            Restore.Mode confirmed,String ssid,String pass,String radio)throws Exception{','        if(!find(usb)', '''                            Restore.Mode confirmed,String ssid,String pass,String radio,int[] checkedSpeed)throws Exception{
        if(ssid==null&&confirmed==null){
            checkedSpeed[0]=UsbProbe.NORMAL;
            try{
                return UsbProbe.check(speed->{
                    checkedSpeed[0]=speed;
                    if(speed==UsbProbe.SLOW)log.show("Нет ответа. Повтор проверки на 57 600 бод без записи…");
                    return session(usb,d,assets,log,null,null,null,null,speed);
                });
            }catch(UsbProbe.Timeout e){throw UsbProbe.report(e,false,checkedSpeed[0]);}
        }
        // Never retry installation, backup, pairing or settings changes.
        int speed=ssid!=null||checkedSpeed[0]!=UsbProbe.SLOW?UsbProbe.NORMAL:UsbProbe.SLOW;
        return session(usb,d,assets,log,confirmed,ssid,pass,radio,speed);
    }
    private static Restore.Mode session(UsbManager usb,UsbDevice d,Restore.Assets assets,Restore.Progress log,
                            Restore.Mode confirmed,String ssid,String pass,String radio,int speed)throws Exception{
''')
 s=s.replace('link.open(d);','link.open(d,speed);',1).replace('link.open(d);','link.open(d,UsbProbe.NORMAL);')
 sub('                String reason=e instanceof Problem?', '            }finally{', '''                if(e instanceof UsbProbe.Timeout){
                    if(confirmed==null&&!plan.started)throw (UsbProbe.Timeout)e;
                    throw UsbProbe.report(e,plan.started,speed);
                }
                if(!plan.started&&e instanceof Problem)throw e;
                throw UsbProbe.report(e,plan.started,speed);
''')
 s=s.replace('return rom.backup(files.read("read.bin"),log);','''return rom.backup(files.read("read.bin"),log);
            }catch(UsbProbe.Timeout e){throw UsbProbe.report(e,false,UsbProbe.NORMAL);''')
 s=s.replace('private void open(UsbDevice d)', 'private void open(UsbDevice d,int speed)').replace('CH9102, 115200 baud', 'CH9102, ROM autobaud')
 s=s.replace('byte[] coding={0,(byte)0xc2,1,0,0,0,8};','byte[] coding={(byte)speed,(byte)(speed>>8),(byte)(speed>>16),0,0,0,8};')
 s=s.replace('conn.bulkTransfer(in,dst,dst.length,timeout)','conn.bulkTransfer(in,dst,Math.min(dst.length,in.getMaxPacketSize()),timeout)')
 if 'link.open(d);' in s or 'byte[] coding={(byte)speed' not in s:raise ValueError('Check USB serial API')
 write(f,s)
 f=m/'Installer.java'
 edit(f,'    private final UsbManager usb;','    private final UsbManager usb;\n    private final int[] checkedSpeed={UsbProbe.NORMAL};')
 edit(f,'name==null?null:app.nexus.lab.Bridge.radioKey(a));','name==null?null:app.nexus.lab.Bridge.radioKey(a),checkedSpeed);')
 edit(f,'finish(mode==Mode.CLEAN?"Память пуста. Версия 2.0 не требуется.":"Распознана незавершённая установка.",MINT);','finish((mode==Mode.CLEAN?"Память пуста.":"Распознана незавершённая установка.")+" USB · "+checkedSpeed[0]+" бод.",MINT);')
print('Prepared',p,'with USB changes' if usb else 'UI compatibility check only')
