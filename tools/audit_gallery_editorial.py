import json, os, re, subprocess, time, xml.etree.ElementTree as ET
from pathlib import Path

out=Path("audit-captures")
out.mkdir(exist_ok=True)
package="com.aistudio.flipyear.xkqmvz.deco"
mode="base"
events=[]
def adb(*args, timeout=30, check=True):
    return subprocess.run(["adb",*args],capture_output=True,timeout=timeout,check=check).stdout
def shell(*args):
    return adb("shell",*args)
def launch():
    shell("am","start","-W","-n",package+"/com.example.MainActivity")
    time.sleep(2)
def root():
    shell("am","force-stop",package)
    launch()
def dump():
    try:
        adb("shell","uiautomator","dump","/sdcard/swipepp-audit.xml",timeout=16)
        b=adb("exec-out","cat","/sdcard/swipepp-audit.xml",timeout=5)
        return ET.fromstring(b),b
    except (subprocess.SubprocessError,ET.ParseError):
        return None,b""
def rect(node):
    vals=list(map(int,re.findall(r"\d+",node.get("bounds",""))))
    return vals if len(vals)==4 else [0,0,0,0]
def label(node):
    return (node.get("text",""),node.get("content-desc",""))
def nodes(tree):
    if tree is None: return []
    return [n for n in tree.iter("node") if label(n)!=("","") and rect(n)[2]>rect(n)[0] and rect(n)[3]>rect(n)[1]]
def snap(name, note=""):
    time.sleep(.6)
    tree,xml=dump()
    png=adb("exec-out","screencap","-p")
    assert png.startswith(b"\x89PNG")
    dest=out/f"{mode}-{name}"
    dest.with_suffix(".png").write_bytes(png)
    if xml: dest.with_suffix(".xml").write_bytes(xml)
    events.append({"file":dest.name+".png","note":note,"elements":[{"label":label(n),"bounds":rect(n),"class":n.get("class")} for n in nodes(tree)]})
    (out/"index.json").write_text(json.dumps(events,ensure_ascii=False,indent=2))
    print("CAPTURE",dest.name,flush=True)
    return tree
def tap(wants, *, any_match=False, bottom=False, record=True):
    if isinstance(wants,str): wants=[wants]
    tree,_=dump()
    if tree is None:
        time.sleep(.75)
        tree,_=dump()
    for wanted in wants:
        candidates=[n for n in nodes(tree) if any((wanted in x if any_match else wanted==x) for x in label(n))]
        if candidates:
            n=max(candidates,key=lambda x:rect(x)[3]) if bottom else candidates[0]
            x1,y1,x2,y2=rect(n)
            shell("input","tap",str((x1+x2)//2),str((y1+y2)//2))
            print("TAP",wanted,rect(n),flush=True)
            time.sleep(1)
            return True
    if record: print("NOT FOUND",wants,flush=True)
    return False
def dismiss():
    for _ in range(3):
        if not tap(["跳过引导","知道了，开始整理","知道了","跳过","Got it","Allow all","允许所有照片和视频","允许管理所有照片和视频","Allow all photos and videos","允许"],record=False): break
def back():
    shell("input","keyevent","KEYCODE_BACK")
    time.sleep(1)
def swipe(x1,y1,x2,y2):
    shell("input","swipe",str(x1),str(y1),str(x2),str(y2),"380")
    time.sleep(.8)
def wmh():
    w=int(os.environ["AUDIT_WIDTH"])
    return w,w*2
def find_then_scroll(labels,attempts=2):
    for i in range(attempts):
        if tap(labels,any_match=True): return True
        w,h=coords()
        swipe(w//2,int(h*.77),w//2,int(h*.42))
    return tap(labels,any_match=True)
def tab(name): return tap(name,bottom=True) or tap(name,any_match=True,bottom=True)
def year_open():
    tree=snap("06-bookshelf-open","Before opening the active year")
    if tap("年度影集封面",any_match=True): return True
    if tap(["翻阅年鉴","打开年鉴","打开影集","查看影集","翻阅影集"],any_match=True): return True
    cover=[n for n in nodes(tree) if re.search(r"20[12]\d",''.join(label(n)))]
    if cover:
        n=max(cover,key=lambda n:(rect(n)[2]-rect(n)[0])*(rect(n)[3]-rect(n)[1]))
        x,y,a,b=rect(n)
        shell("input","tap",str((x+a)//2),str((y+b)//2))
        time.sleep(1)
        return True
    return False
def coords():
    import struct
    png=adb("exec-out","screencap","-p")
    assert png.startswith(b"\x89PNG")
    return struct.unpack(">II",png[16:24])
def fraction_tap(x,y):
    w,h=coords()
    shell("input","tap",str(int(w*x)),str(int(h*y)))
    time.sleep(1.2)
def confirmed(word):
    tree,_=dump()
    return any(word in a for n in nodes(tree) for a in label(n))
def point_for(wanted, desc_only=False, tree=None):
    if tree is None:
        tree,_=dump()
    for n in nodes(tree):
        values=(n.get("content-desc",""),) if desc_only else label(n)
        if wanted not in values: continue
        x,y,X,Y=rect(n)
        if Y-y<5 or X-x<5: continue
        return (x+(X-x)//2,y+(Y-y)//2)
    return None

def click_point(point, hold=False, pause=.8):
    if point is None: return False
    x,y=map(str,point)
    if hold: shell("input","swipe",x,y,x,y,"720")
    else: shell("input","tap",x,y)
    time.sleep(pause)
    return True

def settled_capture(name):
    from PIL import Image, ImageChops
    import io, struct
    def get_frame():
        b=adb("exec-out","screencap","-p")
        im=Image.open(io.BytesIO(b)).convert("RGB")
        w,h=im.size
        frame=im.crop((0,round(h*.052),w,round(h*.984)))
        frame.thumbnail((340,680))
        return b,frame,(w,h)
    w=coords()
    time.sleep(1.2)
    _, prev, _=get_frame()
    pairs=[]
    settled=False
    raw=None
    for i in range(10):
        time.sleep(.55)
        raw,img,shape=get_frame()
        diff=ImageChops.difference(prev,img).convert("L")
        hist=diff.histogram()
        delta=sum(hist[13:])/(img.width*img.height)
        pairs.append(round(delta,6))
        if len(pairs)>=3 and max(pairs[-3:])<=.002:
            settled=True
            break
        prev=img
    if raw is None: return
    suffix="" if settled else "-unstable"
    dest=out/f"{mode}-{name}{suffix}"
    dest.with_suffix(".png").write_bytes(raw)
    tree,xml=dump()
    if xml: dest.with_suffix(".xml").write_bytes(xml)
    events.append({"file":dest.name+".png","stable":settled,"image_pixels":shape,"difference_pairs":pairs,
                   "settings": dict(read_settings),
                   "elements":[{"label":label(n),"bounds":rect(n),"class":n.get("class")} for n in nodes(tree)]})
    (out/"index.json").write_text(json.dumps(events,ensure_ascii=False,indent=2))
    print("SETTLED",settled,dest.name,shape,pairs,flush=True)
    return tree

def audit():
    global mode, read_settings
    mode=os.environ["AUDIT_LABEL"]
    width,height=int(os.environ["AUDIT_WIDTH"]),int(os.environ["AUDIT_HEIGHT"])
    font=os.environ["AUDIT_FONT"]
    shell("wm","size",f"{width}x{height}")
    shell("wm","density",os.environ["AUDIT_DENSITY"])
    shell("settings","put","system","font_scale","1.0")
    shell("cmd","uimode","night",os.environ["AUDIT_NIGHT"])
    for key in ("window_animation_scale","transition_animation_scale","animator_duration_scale"):
        shell("settings","put","global",key,"1")
    assert coords()==(1080,2340)==(width,height)
    read_settings={"wmSize":shell("wm","size").decode().strip(),
        "wmDensity":shell("wm","density").decode().strip(),"fontScale":font,"fixtures":"built-in sample photos"}
    for permission in ("READ_MEDIA_IMAGES","READ_MEDIA_VIDEO","ACCESS_MEDIA_LOCATION"):
        adb("shell","pm","grant",package,"android.permission."+permission,check=False)

    launch();dismiss()
    for attempt in range(4):
        if confirmed("当前包含内置示例影集"): break
        if not find_then_scroll(["加载示例影集","先加载示例影集体验"],3):
            fraction_tap(.375,.94);dismiss();tap(["加载示例影集","先加载示例影集体验"],any_match=True,record=False)
        time.sleep(3)
        root();dismiss()
    else:
        raise AssertionError("Built-in gallery samples not loaded")

    shell("settings","put","system","font_scale",font)
    assert abs(float(shell("settings","get","system","font_scale").decode())-float(font))<.01
    launch();dismiss()
    def scan(tree):
        return [v for n in nodes(tree) for v in label(n) if v]

    def at(tree, text, partial=False):
        for n in nodes(tree):
            if any((text in v if partial else text == v) for v in label(n)):
                x,y,X,Y=rect(n)
                return (x+(X-x)//2,y+(Y-y)//2)
        return None

    def require(tree, required=(), excluded=()):
        flat=scan(tree)
        for k in required: assert any(k in v for v in flat),(k,flat)
        for k in excluded: assert not any(k in v for v in flat),(k,flat)
        return flat

    def fast_capture(name, required=(), excluded=()):
        # Transient UX has a five-second budget. Check stable content in shorter pairs;
        # read the UI tree concurrently with the later images, not before capturing.
        from concurrent.futures import ThreadPoolExecutor
        from PIL import Image,ImageChops
        import io
        time.sleep(.55)
        prev=None; diffs=[]
        with ThreadPoolExecutor() as io_pool:
            pending=io_pool.submit(dump)
            for i in range(8):
                raw=adb("exec-out","screencap","-p")
                image=Image.open(io.BytesIO(raw)).convert("RGB")
                shape=image.size
                image=image.crop((0,110,width,height-60))
                image.thumbnail((270,580))
                if prev:
                    h=ImageChops.difference(prev,image).convert("L").histogram()
                    diffs.append(round(sum(h[13:])/(image.width*image.height),6))
                    if len(diffs)>=2 and max(diffs[-2:])<=.002: break
                prev=image
                time.sleep(.20)
            tree,xml=pending.result()
        stable=len(diffs)>=2 and max(diffs[-2:])<=.002
        dest=out/f"{mode}-{name}"
        dest.with_suffix(".png").write_bytes(raw)
        if xml: dest.with_suffix(".xml").write_bytes(xml)
        events.append({"file":dest.name+".png","stable":stable,"image_pixels":shape,
            "settings":dict(read_settings),"difference_pairs":diffs,
            "elements":[{"label":label(n),"bounds":rect(n)} for n in nodes(tree)]})
        (out/"index.json").write_text(json.dumps(events,ensure_ascii=False,indent=2))
        print("QUICK_SETTLED",name,stable,diffs,flush=True)
        assert stable and shape==(1080,2340)
        require(tree,required,excluded)
        return tree

    def shot(name, required=(), excluded=()):
        tree=settled_capture(name)
        assert events[-1]["stable"] and events[-1]["image_pixels"]==(width,height),name
        require(tree,required,excluded)
        return tree

    def read_session():
        import sqlite3
        f=Path("ephemeral-resume-copy.db")
        dbdir="databases/flipyear_cleaner.db"
        f.write_bytes(adb("exec-out","run-as",package,"cat",dbdir))
        wal=adb("exec-out","run-as",package,"cat",dbdir+"-wal",check=False)
        w=Path(str(f)+"-wal")
        w.unlink(missing_ok=True)
        if wal.startswith((bytes.fromhex("377f0682"),bytes.fromhex("377f0683"))):
            w.write_bytes(wal)
        with sqlite3.connect(f) as conn:
            return conn.execute(
                "SELECT s.sessionId, SUM(c.decisionRecorded), SUM(c.processed=0) FROM cleanup_sessions s "
                "JOIN cleanup_session_cards c ON s.sessionId=c.sessionId WHERE s.state='ACTIVE' GROUP BY s.sessionId"
            ).fetchone()

    assert tab("画廊")
    tree=shot("01-gallery-layout",("切换布局","筛选","相似照片"),("继续整理",))
    layout=at(tree,"切换布局",True)
    filtering=at(tree,"筛选")
    assert layout and filtering and layout[0]>filtering[0] and abs(layout[1]-filtering[1])<18,(layout,filtering)
    before=next(v for v in scan(tree) if "切换布局" in v)
    assert click_point(layout)
    changed,_=dump()
    after=next(v for v in scan(changed) if "切换布局" in v)
    assert before!=after,(before,after)
    def start_gallery():
        assert tap("画廊工具")
        assert tap("滑动整理")
        tree,_=dump()
        require(tree,("保留",))
        return tree

    start_gallery()
    before=read_session(); assert before and before[1]==0 and before[2]>1,before
    back()
    shot("02-gallery-no-action",("切换布局","筛选"),("继续整理","整理进度已保存"))
    start_gallery()
    tree,xml=dump()
    def cleaner_action(tree):
        # The upper summary has the same "保留" label. Match a real clickable control,
        # then use the lowest candidate for the bottom cleaner action row.
        parents={child:parent for parent in tree.iter() for child in parent}
        candidates=[]
        for node in nodes(tree):
            if not (set(label(node)) & {"保留","全部保留","整组保留"}): continue
            clickable=node
            while clickable is not None and clickable.get("clickable")!="true":
                clickable=parents.get(clickable)
            if clickable is not None and clickable.get("enabled")=="true":
                x,y,X,Y=rect(clickable)
                if Y-y>0 and X-x>0 and Y>height*.58:
                    candidates.append(((x+X)//2,(y+Y)//2,rect(clickable)))
        return max(candidates,key=lambda x:x[1]) if candidates else None
    (out/"action-target.xml").write_bytes(xml)
    (out/"action-target.png").write_bytes(adb("exec-out","screencap","-p"))
    keep=cleaner_action(tree)
    print("CLEANER_ACTION",keep,flush=True)
    assert keep and click_point(keep[:2]),scan(tree)
    for i in range(12):
        after=read_session()
        if after and after[0]==before[0] and after[1]>0 and 0<after[2]<before[2]: break
        time.sleep(.5)
    else:
        tree,xml=dump()
        (out/"after-action-failure.xml").write_bytes(xml)
        (out/"after-action-failure.png").write_bytes(adb("exec-out","screencap","-p"))
        raise AssertionError(("nothing committed",before,after,scan(tree)))
    shell("input","keyevent","KEYCODE_BACK")
    tree=fast_capture("03-gallery-after-action",("整理进度已保存", "继续整理"))
    assert click_point(at(tree,"继续整理"))
    shot("04-resumed-cleaner",("保留",),("整理进度已保存",))
    resumed=read_session()
    assert resumed==after,(after,resumed)
    back()
    shot("05-gallery-no-repeat",("筛选",),("继续整理","整理进度已保存"))

    assert tab("足迹")
    shot("06-map-no-default-resume",(),("继续整理","整理进度已保存"))
    tree,_=dump()
    start=time.monotonic()
    assert click_point(at(tree,"影集"),pause=.20)
    fast_capture("07-bookshelf-preview",("继续上次整理","还剩"),("整理进度已保存",))
    time.sleep(max(0,5.7-(time.monotonic()-start)))
    tree=shot("08-bookshelf-icon",("继续整理",),("继续上次整理","整理进度已保存"))
    icon=at(tree,"继续整理"); assert icon and icon[0]<width*.20,icon
    assert click_point(icon)
    shot("09-bookshelf-resumed",("保留",),("继续上次整理",))
    assert read_session()==after
if __name__=="__main__":
    audit()
