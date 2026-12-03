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
def assess(mode_name):
    global mode
    mode=mode_name
    root()
    dismiss()
    snap("02-bookshelf")
    if tap("打开偏好设置",any_match=True):
        snap("03-settings")
        w,h=wmh()
        swipe(w//2,int(h*.81),w//2,int(h*.46))
        snap("04-settings-scrolled")
        back()
    if year_open():
        yt=snap("07-yearbook")
        year_visible=any(any("年鉴" in a or "查看年度珍藏" in a for a in label(n)) for n in nodes(yt))
        if year_visible:
            if tap("查看年度珍藏",any_match=True):
                snap("08-annual-treasures","Before changing any sample favorite")
                back()
            if find_then_scroll(["进入整理","整理本月","整理一月","整理二月","整理三月","整理四月","整理五月","整理六月","整理七月","整理八月","整理九月","整理十月","整理十一月","整理十二月"],2):
                dismiss()
                snap("09-cleaner")
                if tap(["收入珍藏","珍藏"],record=False):
                    snap("10-cleaner-after-favorite","Synthetic demo media only")
                if tap(["移入回收站","舍弃"],record=False):
                    snap("11-cleaner-after-trash","Synthetic demo media only")
                root(); dismiss()
                if year_open() and tap("查看年度珍藏",any_match=True):
                    snap("12-annual-treasures-populated")
        root()
    if tab("画廊"):
        snap("13-gallery")
        if tap(["打开日期、地点与标签筛选面板","筛选"],record=False):
            snap("14-gallery-filters")
            back()
        if tap("轻松回顾",any_match=True):
            snap("15-review-start")
            if tap("随机回顾",any_match=True):
                snap("16-review-active")
            root();tab("画廊")
        if tap(["相似照片"],any_match=True,record=False):
            snap("17-gallery-similar")
    root()
    if tab("足迹"):
        snap("18-map")
        if tap("切换地图图层",any_match=True,record=False):
            snap("19-map-layers")
    root()
    if tab("回收站"):
        snap("20-vault")
        if tap(["全选","选择"],record=False):
            snap("21-vault-selection")
def main():
    global mode
    w=int(os.environ["AUDIT_WIDTH"])
    shell("wm","size",f"{w}x{w*2}")
    shell("wm","density","480")
    shell("settings","put","system","font_scale",os.environ["AUDIT_FONT"])
    shell("cmd","uimode","night",os.environ["AUDIT_NIGHT"])
    for scale in ["window_animation_scale","transition_animation_scale","animator_duration_scale"]:
        shell("settings","put","global",scale,"0")
    shell("input","keyevent","KEYCODE_WAKEUP")
    launch()
    mode=os.environ["AUDIT_LABEL"]
    snap("00-first-launch")
    dismiss()
    for perm in ["android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VIDEO"]:
        adb("shell","pm","grant",package,perm,check=False)
    root(); dismiss()
    snap("01-empty-before-demo")
    if find_then_scroll(["加载示例影集","先加载示例影集体验"],2):
        time.sleep(3)
        dismiss()
        snap("01b-demo-loaded")
    else:
        snap("01b-demo-entry-not-found")
    dismiss()
    assess(mode)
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

def open_gallery():
    root();dismiss()
    fraction_tap(.375,.94)
    return snap("42-gallery")

def phase_two():
    global mode
    mode=os.environ["AUDIT_LABEL"]
    w=int(os.environ["AUDIT_WIDTH"])
    shell("wm","size",f"{w}x{w*2}")
    shell("wm","density","480")
    shell("settings","put","system","font_scale",os.environ["AUDIT_FONT"])
    shell("cmd","uimode","night",os.environ["AUDIT_NIGHT"])
    for scale in ("window_animation_scale","transition_animation_scale","animator_duration_scale"):
        shell("settings","put","global",scale,"0")
    launch();dismiss()
    for perm in ("android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VIDEO"):
        adb("shell","pm","grant",package,perm,check=False)
    root();dismiss()
    if find_then_scroll(["加载示例影集","先加载示例影集体验"],2):
        time.sleep(3)
    else:
        # The bookshelf action was not visible at 150%; the empty gallery has a usable equivalent.
        root();dismiss();fraction_tap(.375,.94)
        snap("40-gallery-seed-entry")
        if tap("加载示例影集",any_match=True,record=False):
            time.sleep(4)
    pic="清水寺石阶晚霞"
    clip="4K 60fps · 东京雨后手冲拉花实拍"
    gallery=open_gallery()
    if click_point(point_for(pic,True,gallery)):
        snap("43-photo-detail")
        time.sleep(3)
        snap("43b-photo-detail-settled")
        if tap(["详细信息","照片信息","媒体详情","查看详情","信息"],record=False):
            snap("44-photo-info")
        back()
    gallery=open_gallery()
    if click_point(point_for(clip,True,gallery)):
        snap("45-video-preview")
        if tap(["全屏播放","进入全屏","播放视频","播放"],any_match=False,record=False):
            snap("46-video-expanded")
        elif tap("暂停预览",any_match=False,record=False):
            snap("46b-video-preview-paused")
            if tap(["播放预览","继续预览"],record=False): snap("46c-video-preview-resumed")
        back()
    gallery=open_gallery()
    if click_point(point_for(pic,True,gallery),hold=True):
        selection=snap("47-gallery-multiselect")
        other=point_for(clip,True,selection)
        if click_point(other):
            snap("48-mixed-selection")
            click_point(other)
        if tap(["更多","更多操作","批量压缩","压缩 (1)"],any_match=False,record=False):
            snap("49-compression-entry")
            if tap(["批量压缩"],any_match=False,record=False):
                snap("49b-compression-options")
        root()
    gallery=open_gallery()
    if tap(["展开连拍"],any_match=False,record=False):
        snap("50-burst-expanded")
        if tap(["对比连拍","对比（3）","对比 (3)"],any_match=True,record=False):
            snap("50b-burst-compare")
    root();dismiss()
    if tap(["进入整理"],any_match=True,record=False):
        dismiss()
        cur=snap("51-cleaner-before-staging")
        # Every item in this freshly seeded emulator comes from the in-app demo.
        if click_point(point_for("移入回收站",tree=cur)) or tap("舍弃",record=False):
            root();dismiss();fraction_tap(.86,.94)
            vault=snap("52-vault-staged")
            if tap(["确认清理"],any_match=True,record=False):
                confirm=snap("53-vault-confirmation")
                n=point_for("取消",tree=confirm)
                if not click_point(n):
                    back()
                snap("54-vault-after-cancel")
    root();dismiss()
    if year_open() and tap("查看年度珍藏",any_match=True,record=False):
        rec=snap("55-treasure-recommendations")
        if click_point(point_for("不感兴趣",tree=rec),pause=.35):
            after=snap("56-treasure-after-dismiss")
            pos=point_for("撤销",tree=after)
            if not pos:
                for n in nodes(after):
                    if any("撤销" in k for k in label(n)):
                        x,y,X,Y=rect(n);pos=((x+X)//2,(y+Y)//2);break
            if click_point(pos): snap("57-treasure-after-undo")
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

def high_resolution_audit():
    global mode,read_settings
    mode=os.environ["AUDIT_LABEL"]
    w=int(os.environ["AUDIT_WIDTH"]);h=int(os.environ["AUDIT_HEIGHT"]);density=int(os.environ["AUDIT_DENSITY"])
    shell("wm","size",f"{w}x{h}")
    shell("wm","density",str(density))
    actual = coords()
    assert actual == (w, h) and w >= 720 and h >= 1280, f"Actual screenshot pixels {actual}, expected {w}x{h} at 720p or higher"
    shell("settings","put","system","font_scale","1.0")
    shell("cmd","uimode","night",os.environ["AUDIT_NIGHT"])
    for scale in ("window_animation_scale","transition_animation_scale","animator_duration_scale"):
        shell("settings","put","global",scale,"0")
    read_settings={ "wmSize":shell("wm","size").decode().strip(),"wmDensity":shell("wm","density").decode().strip(),
                    "fontScale":shell("settings","get","system","font_scale").decode().strip()}
    launch();dismiss()
    for perm in ("android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VIDEO"):
        adb("shell","pm","grant",package,perm,check=False)
    if mode == "hd720-large":
        shell("settings","put","system","font_scale",os.environ["AUDIT_FONT"])
        read_settings["fontScale"]=shell("settings","get","system","font_scale").decode().strip()
        root();dismiss()
        settled_capture("60-bookshelf-empty")
        w,h=coords()
        swipe(w//2,int(h*.73),w//2,int(h*.39))
        settled_capture("60b-bookshelf-empty-scrolled")
        shell("settings","put","system","font_scale","1.0")
        read_settings["fontScale"]="1.0"
    demo_labels = ["加载示例影集","先加载示例影集体验"]
    for attempt in range(4):
        root();dismiss()
        if confirmed("当前包含内置示例影集"):
            break
        if not find_then_scroll(demo_labels, 2):
            root();dismiss()
            fraction_tap(.375,.94)
            dismiss()
            tap(demo_labels,any_match=True,record=False)
        time.sleep(3)
    root();dismiss()
    assert confirmed("当前包含内置示例影集"), "Demo fixture not loaded; no valid retake"
    shell("settings","put","system","font_scale",os.environ["AUDIT_FONT"])
    read_settings["fontScale"]=shell("settings","get","system","font_scale").decode().strip()
    root();dismiss()
    time.sleep(4)  # Do not capture the transient indexing notice with the shelf.
    if mode in ("fhd2340-content-polish","fhd2340-large-review"):
        review_and_content_audit(w,h)
        return

    def require(tree, wording):
        assert any(wording in value for node in nodes(tree) for value in label(node)), f"Missing {wording}"

    assert tab("回收站"), "Trash navigation missing"
    empty = settled_capture("73-vault-empty")
    require(empty, "回收站很干净")
    require(empty, "去整理相册")
    pos=point_for("去整理相册",tree=empty)
    assert pos and pos[1] < h*.91, "Empty Trash action obscured by the dock"
    assert click_point(pos), "Empty Trash action cannot be clicked"
    assert confirmed("翻阅月历") or confirmed("整理"), "Organize destination did not open"
    assert tab("画廊"), "Gallery navigation missing"
    assert click_point(point_for("清水寺石阶晚霞", True), hold=True), "Could not long-press sample photo"
    selection = settled_capture("74-gallery-selection")
    for wording in ("已选 1 项","选本月","移入回收站","更多"):
        require(selection, wording)
    pos=point_for("移入回收站",tree=selection)
    assert pos and pos[1] > h*.85 and click_point(pos), "Move sample to Trash action missing"
    assert tab("回收站"), "Trash navigation missing after multi-select action"
    time.sleep(5)  # Allow Undo snackbar to expire before accepting settled evidence.
    vault = settled_capture("75-vault-sample")
    require(vault, "1 项示例 · 不计入设备空间")
    assert not any("0 MB" in v for n in nodes(vault) for v in label(n)), "Misleading sample 0 MB"
    assert tap("确认清理",any_match=True,bottom=True,record=False), "Could not open confirmation for sample"
    sheet=settled_capture("76-vault-confirmation")
    require(sheet, "1 项示例 · 不计入设备空间")
    require(sheet, "不会进入 Android 系统回收站")
    assert tap("取消",bottom=True,record=False), "Cancel action missing"
    assert confirmed("1 项示例 · 不计入设备空间"), "Cancel unexpectedly removed sample"
    for target in ("73-vault-empty","74-gallery-selection","75-vault-sample","76-vault-confirmation"):
        hits=[e for e in events if e["file"]==f"{mode}-{target}.png"]
        assert len(hits)==1 and hits[0]["stable"] and hits[0]["image_pixels"]==(w,h), f"Missing native stable {target}"

def guide_settings_audit():
    global mode,read_settings
    mode=os.environ["AUDIT_LABEL"]
    w=int(os.environ["AUDIT_WIDTH"]);h=int(os.environ["AUDIT_HEIGHT"]);density=int(os.environ["AUDIT_DENSITY"])
    shell("wm","size",f"{w}x{h}")
    shell("wm","density",str(density))
    actual = coords()
    assert actual == (w, h) and w >= 720 and h >= 1280, f"Actual screenshot pixels {actual}, expected {w}x{h} at 720p or higher"
    shell("settings","put","system","font_scale",os.environ["AUDIT_FONT"])
    shell("cmd","uimode","night",os.environ["AUDIT_NIGHT"])
    for scale in ("window_animation_scale","transition_animation_scale","animator_duration_scale"):
        shell("settings","put","global",scale,"0")
    read_settings={"wmSize":shell("wm","size").decode().strip(),"wmDensity":shell("wm","density").decode().strip(),
                   "fontScale":shell("settings","get","system","font_scale").decode().strip()}
    for perm in ("android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VIDEO"):
        adb("shell","pm","grant",package,perm,check=False)
    launch()
    for _ in range(4):
        if confirmed("快速上手"): break
        tap(["Allow all","Allow all photos and videos","允许所有照片和视频","允许"],record=False)
        time.sleep(1)
    guide=settled_capture("77-guide-initial")
    cta=point_for("知道了",tree=guide)
    assert cta and point_for("跳过",tree=guide) and any("快速上手" in v for n in nodes(guide) for v in label(n)), "Guide heading and actions must appear before any scroll"
    swipe(w//2,int(cta[1]*.81),w//2,int(h*.45))
    after=settled_capture("77b-guide-scroll")
    assert point_for("知道了",tree=after)==cta, "Guide action moved when explanations scrolled"
    assert click_point(cta), "Guide primary action not reachable"
    assert not confirmed("快速上手"), "Guide did not close"
    assert tap("打开偏好设置",any_match=True,record=False), "Could not open Settings"
    prefs=settled_capture("78-settings")
    new=point_for("最新在前",tree=prefs); old=point_for("最早在前",tree=prefs)
    assert new and old and old[1]>new[1], "Expected large-text vertical timeline choices"
    assert click_point(old), "Could not choose earliest first"
    updated=settled_capture("78b-settings-oldest")
    assert any("旧图在前" in v for n in nodes(updated) for v in label(n)), "Timeline preview did not update"
    for target in ("77-guide-initial","77b-guide-scroll","78-settings","78b-settings-oldest"):
        hits=[e for e in events if e["file"]==f"{mode}-{target}.png"]
        assert len(hits)==1 and hits[0]["stable"] and hits[0]["image_pixels"]==(w,h), f"Missing native stable {target}"


def review_and_content_audit(w,h):
    def require(tree, wording):
        assert any(wording in v for n in nodes(tree) for v in label(n)), f"Missing {wording}"
    if mode == "fhd2340-large-review":
        assert tab("画廊") and tap("轻松回顾", any_match=True, record=False), "Review not accessible"
        entry=settled_capture("84-review-entry")
        require(entry,"屏蔽规则")
        assert tap("随机回顾", any_match=True, record=False), "Review session did not start"
        review=settled_capture("85-review-card")
        for name in ("移入回收站","保留","收入珍藏"):
            require(review,name)
        targets=[rect(n) for n in nodes(review) if any(x in {"移入回收站","保留","收入珍藏"} for x in label(n))]
        assert len(targets)>=3, "Review actions missing"
        return

    # Media and recommendations come from the built-in demo sample only.
    assert tab("画廊"), "Gallery missing"
    assert click_point(point_for("清水寺石阶晚霞", True)), "Same sample detail not found"
    detail=settled_capture("79-detail")
    require(detail,"3024×4032")
    require(detail,"移入回收站")
    assert tap("关闭预览",record=False), "Cannot close detail"
    video_node=next((n for n in nodes(dump()[0]) if "视频" in label(n)[1] and rect(n)[1]>int(h*.2)),None)
    if video_node is not None:
        x1,y1,x2,y2=rect(video_node)
        if click_point(((x1+x2)//2,(y1+y2)//2)) and confirmed("关闭预览"):
            assert confirmed("视频预览"), "Video announced using the wrong media type"
            tap("关闭预览",record=False)
    assert tab("足迹"), "Footprint navigation missing"
    map_tree=settled_capture("80-footprint")
    require(map_tree,"足迹")
    if any("查看此地" in v for n in nodes(map_tree) for v in label(n)):
        require(map_tree,"整理此地")
    assert tab("影集") or tab("书架"), "Bookshelf navigation missing"
    assert tap("翻阅月历",any_match=True,record=False) or year_open(), "Yearbook missing"
    assert tap("查看年度珍藏",record=False), "Annual treasures missing"
    treasures=settled_capture("81-treasure-folded")
    require(treasures,"查看智能推荐")
    assert not any("不感兴趣" in v for n in nodes(treasures) for v in label(n)), "Recommendations started expanded"
    assert tap("查看智能推荐",any_match=True,record=False), "Recommendation toggle failed"
    expanded=settled_capture("82-treasure-expanded")
    require(expanded,"收起智能推荐")
    require(expanded,"不感兴趣")

if __name__=="__main__":
    if os.environ["AUDIT_LABEL"]=="fhd2340-guide-settings":
        guide_settings_audit()
    else:
        high_resolution_audit()
