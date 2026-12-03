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

def footprint_audit():
    global mode, read_settings
    mode=os.environ["AUDIT_LABEL"]
    w=int(os.environ["AUDIT_WIDTH"]); h=int(os.environ["AUDIT_HEIGHT"])
    shell("wm","size",f"{w}x{h}")
    shell("wm","density",os.environ["AUDIT_DENSITY"])
    assert coords()==(w,h) and (w,h)==(1080,2340)
    shell("settings","put","system","font_scale","1.0")
    for scale in ("window_animation_scale","transition_animation_scale","animator_duration_scale"):
        shell("settings","put","global",scale,"1")
    read_settings={"wmSize":shell("wm","size").decode().strip(),
                   "wmDensity":shell("wm","density").decode().strip(),
                   "fontScale":"1.0"}
    launch(); dismiss()
    for perm in ("android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VIDEO"):
        adb("shell","pm","grant",package,perm,check=False)
    for attempt in range(4):
        root(); dismiss()
        if confirmed("当前包含内置示例影集"): break
        if not find_then_scroll(["加载示例影集","先加载示例影集体验"],2):
            fraction_tap(.375,.94)
            dismiss()
            tap(["加载示例影集","先加载示例影集体验"],any_match=True,record=False)
        time.sleep(3)
    root();dismiss()
    assert confirmed("当前包含内置示例影集"), "Missing demo data"
    assert tab("足迹"), "Footprint tab missing"
    assert tap("底图 · 中文",any_match=True) or tap("切换地图图层",any_match=True)
    assert tap("矢量"), "Vector style not found"
    def txt(tree):
        return [v for n in nodes(tree) for v in label(n) if v]
    def snap_stable(name):
        tree=settled_capture(name)
        assert events[-1]["stable"] and events[-1]["image_pixels"]==(w,h)
        return tree
    def rail_in(tree):
        return next((rect(n) for n in nodes(tree) if n.get("content-desc","").startswith("足迹地点快滑轨")),None)
    def check_clearance(tree):
        rail=rail_in(tree)
        if rail:
            filters=[n for n in nodes(tree) if n.get("text") in ("全部","照片","视频")]
            assert len(filters)>=3
            assert rail[1]>=max(rect(n)[3] for n in filters), "Rail spills into media filters"
    collapsed=snap_stable("01-all-collapsed")
    assert "查看全部" not in txt(collapsed), "Map did not default to a collapsed card"
    check_clearance(collapsed)
    assert tap("视频")
    filtered=snap_stable("02-video-filtered")
    check_clearance(filtered)
    def select_kyoto(tree):
        for percentage in (.1,.5,.9,None):
            if point_for("京都 · 祇园",tree=tree): return True
            if percentage is None: break
            rail=rail_in(tree)
            if not rail: break
            x1,y1,x2,y2=rail
            click_point(((x1+x2)//2,int(y1+(y2-y1)*percentage)),pause=1.1)
            tree,_=dump()
        return bool(point_for("京都 · 祇园",tree=tree))
    assert select_kyoto(filtered), "Unable to select known mixed-media fixture Kyoto"
    assert tap("展开地点详情",any_match=True) or tap("京都 · 祇园",bottom=True)
    expanded=snap_stable("03-kyoto-expanded")
    check_clearance(expanded)
    assert any("1 项待处理视频" in v for v in txt(expanded)), txt(expanded)
    assert tap("查看全部"), "Browse-all wasn't visible"
    grid=snap_stable("04-browse-video-grid")
    assert any(v=="1 项视频" for v in txt(grid)), txt(grid)
    back()
    shell("settings","put","system","font_scale","1.5")
    read_settings["fontScale"]="1.5"
    time.sleep(2)
    large=snap_stable("05-large-map")
    if not point_for("视频",tree=large):
        assert tab("足迹")
        large=snap_stable("05b-large-map")
    check_clearance(large)
    assert select_kyoto(large)
    tree,_=dump()
    if not point_for("查看全部",tree=tree):
        assert tap("展开地点详情",any_match=True) or tap("京都 · 祇园",bottom=True)
    assert tap("整理 1 项待处理视频",any_match=True)
    dismiss()
    cleaner=snap_stable("06-scoped-cleaner")
    assert any("京都" in v and "视频" in v for v in txt(cleaner)), txt(cleaner)
    assert not any("祇园黄昏连拍" in v for v in txt(cleaner)), "Mixed-in photos"
    assert any(re.search(r"第\s*1\s*项\s*/\s*共\s*1\s*项|\b1\s*/\s*1\b",v) for v in txt(cleaner)), txt(cleaner)
    print("FOOTPRINT PASS: video-only browse and persisted scoped cleaner entry, default collapse, rail bounds and 150% font",flush=True)

if __name__=="__main__":
    footprint_audit()
