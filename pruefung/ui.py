import subprocess as sp,re,time,os,xml.etree.ElementTree as E,html,sys
os.makedirs('bilder',exist_ok=True); log=open('bilder/log.txt','w'); P='io.github.mr3sepz.gesundheit'
def sh(c,t=60): 
    try: return sp.run('adb shell '+repr(c) if False else ['adb','shell',c],capture_output=True,text=True,timeout=t).stdout
    except sp.TimeoutExpired: return ''
def L(*a): print(*a,flush=True); print(*a,file=log,flush=True)
def nodes():
    for _ in range(4):
        sh('rm -f /sdcard/d.xml; uiautomator dump /sdcard/d.xml'); x=sh('cat /sdcard/d.xml')
        try:
            r=[dict(n.attrib) for n in E.fromstring(x).iter('node')]; w=[n for n in r if n['text']=='Close app']
            if w: L('Systemdialog',[n['text'] for n in r if 'responding' in n['text']]); a,b,c,d=box(w[0]); sh(f'input tap {(a+c)//2} {(b+d)//2}'); time.sleep(2); continue
            return r
        except Exception: time.sleep(1)
    return []
def box(n): return list(map(int,re.findall(r'-?\d+',n['bounds'])))
def find(t,ex=True,i=0):
    r=[n for n in nodes() if (n['text']==t or n['content-desc']==t) if ex] if ex else [n for n in nodes() if t in n['text'] or t in n['content-desc']]
    return r[i] if len(r)>abs(i)-(i<0) else None
def tapn(n): a,b,c,d=box(n); sh(f'input tap {(a+c)//2} {(b+d)//2}'); time.sleep(1.2)
def swipe(up=True): sh('input swipe 540 1700 540 700 400' if up else 'input swipe 540 700 540 1700 400'); time.sleep(.8)
def tap(t,ex=True,scroll=8,i=0):
    for k in range(scroll+1):
        n=find(t,ex,i)
        if n: 
            a,b,c,d=box(n)
            if d-b>4 and b<2330: tapn(n); return True
        if k<scroll: swipe()
    L('NICHT GEFUNDEN:',t); shot('fehlt_'+re.sub(r'\W','_',t)[:20]); return False
def shot(n): 
    d=sp.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout; open(f'bilder/{n}.png','wb').write(d)
def typ(label,v,i=0):
    n=find(label,True,i)
    if not n: swipe(); n=find(label,True,i)
    if not n: L('FELD FEHLT',label); return
    tapn(n); sh('input keycombination 113 29'); sh(f"input text '{v}'"); time.sleep(.5); 
    if 'mInputShown=true' in sh('dumpsys input_method'): sh('input keyevent 4'); time.sleep(.7)
def back(): sh('input keyevent 4'); time.sleep(1)
def texts(): return [n['text'] for n in nodes() if n['text']]
def step(f):
    L('--',f.__name__)
    try: f()
    except Exception as x: L('FEHLER',f.__name__,repr(x))
    c=sp.run(['adb','logcat','-d','-b','crash'],capture_output=True,text=True).stdout
    if P in c: L('ABSTURZ',c[-3500:]); sp.run(['adb','logcat','-b','crash','-c']); sh(f'am start -n {P}/.MainActivity'); time.sleep(3)
def home(): sh(f'am force-stop {P}'); sh(f'am start -n {P}/.MainActivity'); time.sleep(4)
def menu(t): tap('Menü',scroll=0); time.sleep(.6); tap(t,scroll=1)
def pick(f):
    time.sleep(2.5)
    if not find(f):
        if find('Show roots'): tap('Show roots',scroll=0); time.sleep(1); r=[n for n in nodes() if n['text']=='Downloads']; tapn(r[-1]) if r else None; time.sleep(2)
    if not tap(f,scroll=2): L(texts()[:40])
    time.sleep(3)
def start():
    sh('pm list packages'); sh(f'am start -n {P}/.MainActivity'); time.sleep(6); shot('01_willkommen'); tap('Los geht’s'); time.sleep(1); tap('Allow',scroll=0); time.sleep(1); shot('02_leer')
    L('INTERNET:', 'android.permission.INTERNET' in sh(f'dumpsys package {P}'))
def alt():
    menu('Daten: Sicherung, Import, Export'); shot('03_daten'); tap('Sicherung der alten App wählen'); pick('alt_test.exp'); shot('04_alt'); L([t for t in texts() if 'übernommen' in t]); tap('OK',scroll=0); back()
def imp():
    home(); menu('Daten: Sicherung, Import, Export'); tap('Tabelle importieren'); tap('Datei wählen',scroll=0); pick('uhr_test.csv'); shot('05_import'); swipe(); swipe(); shot('06_import_vorschau'); L([t for t in texts() if 'neue Werte' in t or 'aus ' in t])
    tap('Werte importieren',False,0); time.sleep(4); shot('07_import_fertig'); L([t for t in texts() if 'importiert' in t])
def bilder():
    home(); shot('10_uebersicht'); swipe(); shot('11_uebersicht2'); swipe(); shot('12_uebersicht3')
    tap('Tagebuch',scroll=0); shot('13_tagebuch'); tap('Als Tabelle zeigen',scroll=0); shot('14_tabelle'); tap('Als Liste zeigen',scroll=0)
    tap('Auswertung',scroll=0); time.sleep(1); shot('15_diagramm'); swipe(); shot('16_diagramm2'); swipe(False); swipe(False)
    tap('Ø Tag',scroll=0); tap('Ø Nacht',scroll=0); tap('Einzelmessungen',scroll=0); swipe(); shot('17_durchschnitte'); swipe(False); swipe(False); tap('Tabelle',scroll=0); shot('18_durchschnitt_tabelle'); tap('Diagramm',scroll=0)
    tap('Blutfette (Lipide)',scroll=0); tap('Zeitraum',scroll=0); tap('1 Jahr',scroll=1); shot('19_lipide'); swipe(); shot('20_lipide2'); swipe(False); swipe(False); tap('Körper',scroll=0); swipe(); shot('21_koerper')
    tap('Meldungen',scroll=0); shot('22_meldungen')
def lipid():
    home(); tap('Neuer Eintrag',scroll=0); shot('25_neu'); tap('Blutfette (Lipide)'); typ('LDL-Cholesterin','101'); typ('Lipoprotein(a) – Lp(a)','60'); typ('Apolipoprotein B','85'); shot('26_lipidformular'); tap('Speichern',scroll=0); time.sleep(1.5)
    tap('Tagebuch',scroll=0); L('Lipide im Tagebuch',[t for t in texts() if 'Lp(a)' in t or 'ApoB' in t or 'LDL' in t]); shot('27_nach_lipid')
def vit():
    home(); tap('Neuer Eintrag',scroll=0); tap('Vitamine'); typ('Vitamin D (25-OH)','31,5'); typ('Vitamin B12 (gesamt)','420'); shot('28_vitamine'); tap('Speichern',scroll=0); time.sleep(1); tap('Tagebuch',scroll=0); L('Vitamine',[t for t in texts() if 'Vitamin' in t or '31,5' in t])
def druck():
    home(); tap('Neuer Eintrag',scroll=0); tap('Blutdruck (Einzelmessung)'); typ('Systolisch','80'); typ('Diastolisch','120'); tap('Speichern',scroll=0); shot('29_blutdruck_fehler'); typ('Systolisch','122'); typ('Diastolisch','79'); tap('Speichern',scroll=0); time.sleep(1); L('gespeichert', find('Neuer Eintrag') is not None)
def themen():
    for t,k in (('Classic (graue Fenster)','classic'),('Wie die alte App','original')):
        home(); menu('Einstellungen'); tap('Thema',scroll=0); tap(t,scroll=0); time.sleep(1); shot(f'30_{k}_einstellungen'); back(); shot(f'31_{k}_uebersicht'); tap('Tagebuch',scroll=0); shot(f'32_{k}_tagebuch'); tap('Als Tabelle zeigen',scroll=0); shot(f'33_{k}_tabelle'); tap('Als Liste zeigen',scroll=0); tap('Auswertung',scroll=0); swipe(); shot(f'34_{k}_diagramm'); tap('Übersicht',scroll=0); tap('Neuer Eintrag',scroll=0); tap('Blutdruck (Einzelmessung)'); shot(f'35_{k}_formular')
    home(); menu('Einstellungen'); tap('Thema',scroll=0); tap('Material You',scroll=0); sh('cmd uimode night yes'); time.sleep(1); back(); shot('36_dunkel'); tap('Auswertung',scroll=0); swipe(); shot('37_dunkel_diagramm'); sh('cmd uimode night no')
def sicher():
    home(); menu('Daten: Sicherung, Import, Export'); tap('Sicherung speichern'); time.sleep(3); shot('40_speichern'); tap('SAVE',scroll=0) if find('SAVE') else tap('Save',scroll=0); time.sleep(4); L([t for t in texts() if 'gespeichert' in t]); shot('41_gesichert'); tap('OK',scroll=0)
    f=sh('ls /sdcard/Download /sdcard/Documents 2>/dev/null | grep gesundheit-backup').split(); L('Datei',f)
    # alles löschen, dann wiederherstellen
    sh(f'pm clear {P}'); home(); tap('Los geht’s'); tap('Allow',scroll=0); menu('Daten: Sicherung, Import, Export'); tap('Sicherung wiederherstellen'); pick(f[0] if f else '?'); shot('42_frage'); L([t for t in texts() if 'ersetzt' in t]); tap('Ersetzen',scroll=0); time.sleep(4); L([t for t in texts() if 'wiederhergestellt' in t]); shot('43_wieder'); tap('OK',scroll=0); back(); tap('Tagebuch',scroll=0); L('Einträge', texts()[:4])
def meds():
    home(); menu('Medikamentenplan'); shot('50_plaene'); tap('Neues Medikament',scroll=0); typ('Name des Medikaments','Probemittel'); shot('51_plan'); tap('Speichern',scroll=0); time.sleep(1.5); shot('52_plaene'); sh(f'input keyevent 3')
    sp.run(['adb','root'],capture_output=True); time.sleep(4); sh('settings put global auto_time 0'); d=sh("date -d @$(( $(date +%s) + 86400 )) +%m%d").strip(); y=sh('date +%Y').strip()
    L('Uhr auf', sh(f'date {d}0759{y}.50')); sh('am broadcast -a android.intent.action.TIME_SET'); time.sleep(25); n=sh('dumpsys notification --noredact'); L('Benachrichtigung', re.findall(r'android\.title=String \((.*?)\)',n), re.findall(r'android\.text=String \((.*?)\)',n)); sh('cmd statusbar expand-notifications'); time.sleep(2); shot('53_benachrichtigung'); L('Knopf', find('Genommen') is not None)
    if find('Genommen'): tap('Genommen',scroll=0); time.sleep(2)
    sh('cmd statusbar collapse'); home(); tap('Tagebuch',scroll=0); shot('54_nach_bestaetigung'); L([t for t in texts() if 'mittel' in t.lower() or 'MITTEL' in t])
def rest():
    for t in ('Zeiträume vergleichen','Ziele','Basisdaten zur Person','Eigene Felder','Anleitung','Über die App'): home(); menu(t); shot('60_'+re.sub(r'\W','_',t))
    home(); menu('Eigene Felder'); tap('Neues Feld',scroll=0); typ('Name','Ferritin'); shot('61_feld'); tap('Speichern',scroll=0); time.sleep(1); L('Feld', find('Ferritin') is not None)
    sh('settings put system font_scale 1.5'); home(); shot('62_grosse_schrift'); tap('Neuer Eintrag',scroll=0); tap('Blutfette (Lipide)'); shot('63_gross_formular'); sh('settings put system font_scale 1.0')
def impf():
    home(); menu('Impfungen'); shot('70_leer'); tap('Impfung eintragen',scroll=0); tap('Tdap',scroll=0); tap('Art der Impfung'); tap('Auffrischung',scroll=0); shot('71_formular'); typ('Impfstoff','Testvac'); typ('Chargennummer','AB123'); swipe(); swipe(); shot('72_termin'); L([t for t in texts() if 'Vorschlag' in t]); tap('Speichern',scroll=0); time.sleep(1.5); shot('73_uebersicht'); L(texts()[:30])
    tap('Geburtsdatum angeben'); tap('Geburtsdatum angeben',scroll=0); time.sleep(1); back(); shot('74_check'); swipe(); swipe(); shot('75_check2'); L([t for t in texts() if 'Eintrag' in t or 'Tetanus' in t])
    tap('Tetanus, Diphtherie, Pertussis',scroll=2); shot('76_bearbeiten'); L('Produkt',[t for t in texts() if 'Testvac' in t]); back(); back(); tap('Tagebuch',scroll=0); shot('77_tagebuch'); L([t for t in texts() if 'Tetanus' in t])
def termin():
    # Uhr auf 14 Tage vor Ablauf von zehn Jahren stellen
    sp.run(['adb','root'],capture_output=True); time.sleep(4); sh('settings put global auto_time 0'); import datetime as D
    d=D.date.today(); z=d.replace(year=d.year+10)-D.timedelta(days=14); sh(f'date {z:%m%d}0959{z:%Y}.50'); sh('am broadcast -a android.intent.action.TIME_SET'); time.sleep(8); home(); time.sleep(20)
    n=sh('dumpsys notification --noredact'); L('Benachrichtigung', re.findall(r'android\.title=String \((.*?)\)',n), re.findall(r'android\.text=String \((.*?)\)',n)); shot('78_faellig'); L([t for t in texts() if 'vorgemerkt' in t or 'Tetanus' in t])
def start2(): sh(f'am start -n {P}/.MainActivity'); time.sleep(6); tap('Los geht’s'); time.sleep(1); tap('Allow',scroll=0)
for f in (start2,impf,termin): step(f)
L('FERTIG')
