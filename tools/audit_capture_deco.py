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
def tap_once(wants, *, any_match=False, bottom=False, record=True):
    if isinstance(wants,str): wants=[wants]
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
def tap(wants, *, any_match=False, bottom=False, record=True):
    for n in range(2):
        if tap_once(wants, any_match=any_match, bottom=bottom, record=record and n == 1):
            return True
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
def targeted():
    global mode
    mode=os.environ["AUDIT_LABEL"]
    w=int(os.environ["AUDIT_WIDTH"])
    shell("wm","size",f"{w}x{w*2}")
    shell("wm","density","480")
    shell("settings","put","system","font_scale",os.environ["AUDIT_FONT"])
    shell("cmd","uimode","night",os.environ["AUDIT_NIGHT"])
    for scale in ["window_animation_scale","transition_animation_scale","animator_duration_scale"]:
        shell("settings","put","global",scale,"0")
    launch();dismiss()
    for perm in ["android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VIDEO"]:
        adb("shell","pm","grant",package,perm,check=False)
    root();dismiss()
    if find_then_scroll(["加载示例影集","先加载示例影集体验"],2):
        time.sleep(3)
    root();dismiss()
    # Centers of the bottom nav buttons confirmed in the prior visual run for both viewports.
    snap("25-root")
    fraction_tap(.375,.94)
    snap("26-gallery")
    if confirmed("轻松回顾") or confirmed("滑动整理"):
        if tap(["打开日期、地点与标签筛选面板","高级筛选","筛选"],any_match=True,record=False):
            snap("27-gallery-filter")
            back()
        if tap(["轻松回顾"],any_match=True,record=False):
            snap("28-review-modes")
            if tap("随机回顾",any_match=True,record=False):
                snap("29-review-active")
            root();dismiss();fraction_tap(.375,.94)
        tree,_=dump()
        w,h=coords()
        choices=[]
        for n in nodes(tree):
            x1,y1,x2,y2=rect(n)
            if y1<h*.34 or y2>h*.88 or x2-x1<w*.13 or y2-y1<h*.055: continue
            desc=n.get("content-desc","")
            if not desc or not re.search(r"照片|图片|视频|\.jpg|\.heic|\.mp4|20[0-3][0-9]|[0-9]+月",desc,re.I): continue
            if abs((x2-x1)-(y2-y1))>max(x2-x1,y2-y1)*.7: continue
            choices.append((x1,y1,x2,y2))
        if choices:
            x1,y1,x2,y2=sorted(choices,key=lambda q:(q[1],q[0]))[0]
            x,y=(x1+x2)//2,(y1+y2)//2
            shell("input","tap",str(x),str(y)); snap("30-gallery-detail")
            back()
            shell("input","swipe",str(x),str(y),str(x),str(y),"650"); snap("31-gallery-multiselect")
    root();dismiss()
    if find_then_scroll(["进入整理"],2):
        dismiss()
        snap("32-cleaner")
        w,h=coords()
        for i in range(2):
            swipe(int(w*.72),int(h*.46),int(w*.23),int(h*.46))
            snap(f"33-cleaner-card-{i+1}")
        if tap(["移入回收站","舍弃"],any_match=False,record=False):
            snap("34-cleaner-staged")
            root();dismiss();fraction_tap(.86,.94)
            snap("35-vault-after-staging")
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

def run_editorial():
    global mode,read_settings
    mode=os.environ["AUDIT_LABEL"]
    w,h=1080,2340
    shell("wm","size",f"{w}x{h}")
    shell("wm","density","420")
    assert coords()==(w,h)
    shell("settings","put","system","font_scale","1.0")
    shell("cmd","uimode","night",os.environ["AUDIT_NIGHT"])
    for setting in ("window_animation_scale","transition_animation_scale","animator_duration_scale"):
        shell("settings","put","global",setting,"1")
    for perm in ("android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VIDEO","android.permission.ACCESS_MEDIA_LOCATION"):
        adb("shell","pm","grant",package,perm,check=False)

    for _ in range(4):
        root();dismiss()
        if confirmed("当前包含内置示例影集"): break
        if not find_then_scroll(["加载示例影集","先加载示例影集体验"],2):
            fraction_tap(.375,.94);dismiss()
            tap(["加载示例影集","先加载示例影集体验"],any_match=True,record=False)
        time.sleep(2)
    root();dismiss()
    assert confirmed("当前包含内置示例影集"),"Demo fixture did not load"
    font=os.environ["AUDIT_FONT"]
    shell("settings","put","system","font_scale",font)
    read_settings={"wmSize":shell("wm","size").decode().strip(),"wmDensity":shell("wm","density").decode().strip(),"fontScale":font}
    root();dismiss()
    misses=[]
    def shot(name,keywords):
        tree=settled_capture(name)
        vals=[v for n in nodes(tree) for v in label(n) if v]
        assert events[-1]["stable"] and events[-1]["image_pixels"]==(w,h), f"Unstable {name}"
        assert any(k in v for k in keywords for v in vals), f"Incorrect view {name} {vals}"
        return tree
    def probe(name, go, keywords):
        try:
            assert go(),f"entry missing: {name}"
            return shot(name,keywords)
        except (AssertionError, subprocess.SubprocessError) as e:
            misses.append((name,str(e)))
            print("MISSED",name,e,flush=True)
            root();dismiss()
            return None
    def on_shelf():
        root();dismiss()
        return confirmed("当前包含内置示例影集") or tab("影集")
    def gallery():
        return tab("画廊")
    def goto_year():
        if not on_shelf(): return False
        if font=="1.0": tap("2025",bottom=True,record=False)
        return tap("翻阅月历",any_match=True,record=False) or year_open()
    def goto_memory():
        return goto_year() and tap("开始轻量回顾",any_match=True)
    def goto_cleaner():
        return gallery() and tap(["滑动整理","整理当前筛选","开始整理"],any_match=True)
    def preview():
        if not gallery(): return False
        for fp in ("清水寺石阶晚霞","高山倒影摄影","安静的清水寺"):
            pt=point_for(fp,True)
            if pt and click_point(pt) and confirmed("关闭预览"):
                return True
        return False

    shot("01-shelf",["当前包含内置示例影集","翻阅月历"])
    probe("02-settings",lambda: on_shelf() and tap("打开偏好设置",any_match=True),["偏好设置"])
    probe("03-gallery",gallery,["滑动整理","轻松回顾","筛选"])
    if probe("04-filter",lambda: gallery() and tap("筛选",any_match=True),["高级筛选"]): back()
    if probe("05-preview",preview,["关闭预览"]): back()
    probe("06-yearbook",goto_year,["年鉴"])
    probe("07-review",goto_memory,["年度回顾","随机回顾"])
    probe("08-cleaner",goto_cleaner,["待处理","剩余","返回","整理"])
    probe("09-footprint",lambda: tab("足迹") or (on_shelf() and tab("足迹")),["浏览地点"])
    if probe("10-place-book",lambda: tap("浏览地点"),["地点册"]): back()
    probe("11-vault",lambda: tab("回收站") or (on_shelf() and tab("回收站")),["废弃回收站","回收站很干净"])
    print("AUDIT MISSES",json.dumps(misses,ensure_ascii=False),flush=True)
    # Partial failures are retained for diagnosis rather than passed off as coverage.
    assert not misses, misses

if __name__=="__main__":
    run_editorial()
