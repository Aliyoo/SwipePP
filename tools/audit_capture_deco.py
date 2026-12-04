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
    for attempt in range(3):
        if tap_once(wants, any_match=any_match, bottom=bottom, record=record and attempt == 2):
            return True
        if attempt < 2:
            time.sleep(.5)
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

def atlas_audit():
    global mode,read_settings
    mode=os.environ["AUDIT_LABEL"]
    dense=mode.endswith("dense")
    w=int(os.environ["AUDIT_WIDTH"]); h=int(os.environ["AUDIT_HEIGHT"])
    shell("wm","size",f"{w}x{h}")
    shell("wm","density",os.environ["AUDIT_DENSITY"])
    assert coords()==(w,h) and (w,h)==(1080,2340)
    shell("settings","put","system","font_scale","1.0")
    shell("cmd","uimode","night","yes" if dense else "no")
    for k in ("window_animation_scale","transition_animation_scale","animator_duration_scale"):
        shell("settings","put","global",k,"1")
    read_settings={"wmSize":shell("wm","size").decode().strip(),
        "wmDensity":shell("wm","density").decode().strip(),"fontScale":"1.0","dense":dense}
    def nodes_values(tree):
        return [v for n in nodes(tree) for v in label(n) if v]
    def shot(name):
        tree=settled_capture(name)
        assert events[-1]["stable"] and events[-1]["image_pixels"]==(w,h)
        return tree
    def clear(tree):
        assert "浏览地点" in nodes_values(tree) and "展开地点详情" not in nodes_values(tree)
    def count(tree):
        return max([0]+[int(m[1]) for v in nodes_values(tree) if (m:=re.fullmatch(r"(\d+) 个地点",v))])

    if dense:
        from PIL import Image, ImageDraw, TiffImagePlugin
        folder=Path("atlas-fixtures"); folder.mkdir(exist_ok=True)
        remote="/sdcard/DCIM"
        def dms(v):
            degrees=int(v); minutes=int((v-degrees)*60)
            seconds=round(((v-degrees)*60-minutes)*60*1000)
            return tuple(TiffImagePlugin.IFDRational(n,d) for n,d in [(degrees,1),(minutes,1),(seconds,1000)])
        for j in range(42):
            name=f"Atlas{j:02d}"
            img=Image.new("RGB",(288,360),((37+j*17)%220,(87+j*11)%210,(150+j*9)%230))
            draw=ImageDraw.Draw(img)
            draw.rectangle((30,40,258,320),outline="#e8dbbe",width=4)
            draw.ellipse((65,90,230,255),fill="#e8dbbe")
            exif=img.getexif(); exif[306]="2025:09:14 15:00:00"; exif[36867]=exif[306]
            if j<40:
                lat=25.8+(j//8)*2.3+(j%3)*0.16
                lon=98.8+(j%8)*2.55+(j%5)*0.11
                exif[34853]={1:"N",2:dms(lat),3:"E",4:dms(lon)}
            dst=f"{remote}/{name}/{name}.jpg"; local=folder/f"{name}.jpg"
            img.save(local,exif=exif)
            shell("mkdir","-p",f"{remote}/{name}")
            adb("push",str(local),dst)
            shell("am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d",f"file://{dst}")
        rows=shell("content","query","--uri","content://media/external/images/media","--projection","_display_name").decode()
        assert rows.count("Atlas")>=42, "MediaStore did not index all 42 synthetic images"

    for perm in ("android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VIDEO","android.permission.ACCESS_MEDIA_LOCATION"):
        adb("shell","pm","grant",package,perm,check=False)
    launch();dismiss()
    if not dense:
        for _ in range(4):
            root();dismiss()
            if confirmed("当前包含内置示例影集"):break
            if not find_then_scroll(["加载示例影集","先加载示例影集体验"],2):
                fraction_tap(.375,.94);dismiss()
                tap(["加载示例影集","先加载示例影集体验"],any_match=True,record=False)
            time.sleep(3)
        root();dismiss();assert confirmed("当前包含内置示例影集")
    else:
        if not point_for("2025"):
            tap(["重新扫描本地相册","扫描相册"],record=False)
            time.sleep(4)
    for attempt in range(4):
        dismiss()
        if tab("足迹"): break
        root()
        time.sleep(2)
    else:
        dump()
        raise AssertionError("Footprint entry not reachable after scan and permission prompts")
    if dense:
        for _ in range(20):
            tree,_=dump()
            if count(tree)>=30: break
            time.sleep(3)
        dense_default=shot("09-dense-cn-default")
        assert count(dense_default)>=30, nodes_values(dense_default)
        clear(dense_default)
        assert point_for("底图 · 中文",tree=dense_default)
        browse = point_for("浏览地点", tree=dense_default)
        assert browse
        click_point(browse)
        places=shot("10-dense-places")
        assert "地点册" in nodes_values(places)
        assert tap("搜索地点")
        shell("input","text","ZZZNOHIT")
        assert point_for("没有找到匹配的地点"), "Search did not display the empty state"
        assert tap("清空搜索")
        assert not point_for("没有找到匹配的地点"), "Clearing the query did not restore the list"
        # Clearing can dismiss the IME on its own. Do not send an unconditional Back
        # before trying the explicit close affordance, which would close the sheet.
        if not tap("关闭地点册", record=False):
            back()
            if point_for("浏览地点"):
                assert tap("浏览地点")
            assert tap("关闭地点册")
        shell("settings","put","system","font_scale","1.5")
        read_settings["fontScale"]="1.5"
        time.sleep(2)
        if not point_for("筛选：全部"): assert tab("足迹")
        large=shot("11-dense-large")
        assert count(large)>=30 and point_for("筛选：全部",tree=large)
        def pins(tree):
            return [n.get("content-desc") for n in nodes(tree)
                    if re.search(r"(个地点，共|，\d+ 项媒体$)", n.get("content-desc",""))]
        occupied = pins(dense_default)
        print(f"MEASURE default Chinese map: {len(occupied)} visible markers for {count(dense_default)} places",flush=True)
        if count(dense_default)==37:
            assert len(occupied)>13, f"Expected more than 13 markers for the same 37 places, found {len(occupied)}"
        else:
            assert len(occupied)>=10, f"Unexpectedly low pin density with different place labels: {len(occupied)}"
        oldgroups=[n for n in nodes(large) if "点击放大" in n.get("content-desc","")]
        assert oldgroups, "Nearby locations should still group"
        x,y,X,Y=rect(max(oldgroups,key=lambda n:int(re.search(r"(\d+) 个地点",n.get("content-desc",""))[1])))
        click_point(((x+X)//2,(y+Y)//2),pause=1)
        zoomed=shot("12-dense-after-group-zoom"); clear(zoomed)
        assert pins(zoomed) != pins(large), "Group tap should zoom, not open a place"
        assert tap("无定位 ·",any_match=True)
        no_location=shot("13-unlocated-detail")
        assert "查看全部" in nodes_values(no_location)
        assert tap("查看全部")
        unlocated_grid=shot("14-unlocated-grid")
        assert any(re.fullmatch(r"\d+ 项媒体",v) for v in nodes_values(unlocated_grid))
        # The two unlocated fixtures are ordinary JPEGs and use the paper grid.
        choices=[n for n in nodes(unlocated_grid) if n.get("clickable")=="true" and rect(n)[0] >= 15 and
                 h*.075 <= rect(n)[1] < h*.43 and (rect(n)[2]-rect(n)[0])>=120 and (rect(n)[3]-rect(n)[1])>=100]
        if choices:
            x,y,X,Y=rect(choices[0]); click_point(((x+X)//2,(y+Y)//2),pause=1)
        else:
            click_point((int(w*.25),int(h*.24)),pause=1)
        preview=shot("15-unlocated-still-preview")
        assert point_for("关闭预览",tree=preview), nodes_values(preview)
        assert tap("关闭预览")
        returned=shot("16-return-to-unlocated-grid")
        assert "关闭预览" not in nodes_values(returned)
        assert any(re.fullmatch(r"\d+ 项媒体",v) for v in nodes_values(returned))
        assert tap("返回")
        aftergrid=shot("17-return-to-selected-place")
        assert "收起地点详情" in nodes_values(aftergrid)
        print(f"PASS density: {len(occupied)} visible markers for {count(dense_default)} places, previous reference: 13 for 37 places",flush=True)
        print("PASS dense dark layout with 30+ distinct located groups and default Chinese basemap selection",flush=True)
        return

    assert tap("底图 · 中文",any_match=True); assert tap("矢量")
    first=shot("01-clear-default"); clear(first)
    assert all(point_for(v,tree=first) for v in ("全部","照片","视频","底图 · 矢量"))
    assert tap("浏览地点")
    overview=shot("02-location-overview")
    assert "地点册" in nodes_values(overview)
    back()
    assert tap("视频")
    videos=shot("03-video-only"); clear(videos)
    assert tap("浏览地点")
    tree,_=dump()
    rows=[n for n in nodes(tree) if n.get("clickable")=="true" and
          any(re.search(r"[·・]",v) and not v.startswith(("无定位","已定位")) for v in label(n))]
    if rows:
        x,y,X,Y=rect(rows[0]);click_point(((x+X)//2,(y+Y)//2),pause=1)
    else:
        back()
        tree,_=dump()
        pin=next((n for n in nodes(tree) if re.search(r"，1 项媒体$",n.get("content-desc",""))),None)
        assert pin is not None, nodes_values(tree)
        x,y,X,Y=rect(pin);click_point(((x+X)//2,(y+Y)//2),pause=1)
    if not point_for("展开地点详情"):
        tree,_=dump()
        assert "地点册" not in nodes_values(tree)
        rail=next((n for n in nodes(tree) if n.get("content-desc","").startswith("足迹地点快滑轨")),None)
        assert rail is not None
        x,y,X,Y=rect(rail);click_point(((x+X)//2,int(y+(Y-y)*0.7)),pause=1)
    selected=shot("04-place-peek")
    assert "展开地点详情" in nodes_values(selected) and "查看全部" not in nodes_values(selected)
    assert any(v.endswith("段视频") for v in nodes_values(selected)),nodes_values(selected)
    assert tap("展开地点详情",any_match=True)
    expanded=shot("05-place-expanded"); assert "查看全部" in nodes_values(expanded)
    assert tap("查看全部")
    grid=shot("06-video-grid"); assert any(re.fullmatch(r"\d+ 项视频",v) for v in nodes_values(grid))
    back()
    click_point((int(w*.20),int(h*.28)),pause=1.2)
    clear(shot("07-clear-on-blank"))
    shell("settings","put","system","font_scale","1.5")
    read_settings["fontScale"]="1.5"; time.sleep(2)
    if not point_for("仅视频"): assert tab("足迹")
    large=shot("08-large-font"); clear(large)
    assert point_for("仅视频",tree=large) or point_for("筛选：全部",tree=large)
    print("PASS atlas filter, place browser, photo-led peek, filtered grid, dismissal and 150% layout",flush=True)

if __name__=="__main__": atlas_audit()
