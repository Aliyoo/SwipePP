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
    import sqlite3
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

    # Seed only the ephemeral test app's Room DB, using its bundled sample images.
    shell("am","force-stop",package)
    dbdir="databases/flipyear_cleaner.db"
    local=Path("synthetic-gallery.db")
    local.write_bytes(adb("exec-out","run-as",package,"cat",dbdir))
    wal=adb("exec-out","run-as",package,"cat",dbdir+"-wal",check=False)
    if wal.startswith((bytes.fromhex("377f0682"),bytes.fromhex("377f0683"))):
        Path(str(local)+"-wal").write_bytes(wal)
    with sqlite3.connect(local) as conn:
        rows=conn.execute(
            "SELECT id,fileSizeBytes FROM photos WHERE isSample=1 AND mediaType='IMAGE' "
            "AND status NOT IN ('TRASHED','PURGED') ORDER BY takenAtMillis DESC LIMIT 12"
        ).fetchall()
        assert len(rows)>=9,rows
        conn.execute("DELETE FROM similarity_edges")
        conn.execute("DELETE FROM similarity_groups")
        for j in range(3):
            group=rows[j*3:j*3+3]
            ids=[p[0] for p in group]
            key=f"gallery-audit-{j}"
            conn.execute("INSERT INTO similarity_groups "
                "(groupId,algorithmVersion,representativePhotoId,photoIdsCsv,photoCount,totalBytes,updatedAtMillis) "
                "VALUES (?,1,?,?,3,?,0)",(key,ids[0],",".join(map(str,ids)),sum(p[1] for p in group)))
            conn.execute("UPDATE photos SET status='UNREVIEWED',isFavorite=0 WHERE id IN (?,?,?)",ids)
            conn.execute("UPDATE photos SET isFavorite=1 WHERE id=?", (ids[2],))
            conn.executemany("INSERT INTO similarity_edges (groupId,firstPhotoId,secondPhotoId,score) VALUES (?,?,?,0.99)",
                [(key,ids[0],ids[1]),(key,ids[0],ids[2])])
        conn.commit()
        conn.execute("PRAGMA wal_checkpoint(TRUNCATE)").fetchall()
    subprocess.run(["adb","shell","-T","run-as",package,"sh","-c",
        "'cat > "+dbdir+"'"],input=local.read_bytes(),check=True,timeout=30)
    shell("run-as",package,"rm","-f",dbdir+"-wal",dbdir+"-shm")

    shell("settings","put","system","font_scale",font)
    assert abs(float(shell("settings","get","system","font_scale").decode())-float(font))<.01
    launch();dismiss()
    def shot(name, required=(), excluded=()):
        tree=settled_capture(name)
        assert events[-1]["stable"] and events[-1]["image_pixels"]==(width,height), name
        flat=[v for n in nodes(tree) for v in label(n) if v]
        for k in required: assert any(k in v for v in flat),(name,k,flat)
        for k in excluded: assert not any(k in v for v in flat),(name,k,flat)
        return flat
    shot("00-bookshelf-reference",("全部","照片","视频"))
    assert tab("画廊")
    tree,_=dump()
    def row_y():
        data,_=dump()
        candidates=[rect(n) for n in nodes(data) if any(v in {"全部","相似照片","连拍组","HEIC/RAW","截屏","珍藏"} for v in label(n))]
        if candidates:
            bounds=min(candidates,key=lambda r:r[1])
            return (bounds[1]+bounds[3])//2
        return tab_y

    shot("01-gallery-home",("轻松回顾","全部","相似照片"),("共 0 项","更多"))
    initial=point_for("相似照片",tree=tree)
    assert initial is not None
    tab_y=initial[1]
    for _ in range(4):
        swipe(int(width*0.81),row_y(),int(width*0.15),row_y())
        if confirmed("HEIC/RAW"): break
    shot("02-horizontal-tabs",("HEIC/RAW",),("更多",))
    assert tap("HEIC/RAW")
    shot("02b-hidden-tab-selected",("HEIC/RAW","暂未识别到"),("更多",))
    for _ in range(5):
        if point_for("相似照片") is not None: break
        swipe(int(width*0.15),row_y(),int(width*0.81),row_y())
    assert tap("相似照片")
    shot("03-similar-list",("3 组 / 9 张","对比"),("共 0 项","双指缩放","切换布局"))
    assert tap("对比")
    shot("04-compare",("对比相似照片","关闭面板","保留基准","待移入","将 1 张移入回收站"))
    assert tap("取消移入")
    shot("05-compare-mark-withdrawn",("未选待移入照片","保留基准"),("将 1 张移入回收站",))
    assert tap("查看大图，保留基准",any_match=True)
    shot("06-photo-inspect",("保留",))
    back()
    shot("07-compare-draft-restored",("对比相似照片","未选待移入照片"))
    title=point_for("对比相似照片")
    assert title is not None
    # Drag the drawer header down; no Back event for this step.
    swipe(width//2,title[1],width//2,min(int(height*.93),title[1]+int(height*.5)))
    shot("08-list-returned",("3 组 / 9 张","对比"),("对比相似照片",))
    tree,_=dump()
    field=next((n for n in tree.iter("node") if n.get("class")=="android.widget.EditText"),None)
    assert field is not None
    x,y,xx,yy=rect(field)
    click_point(((x+xx)//2,(y+yy)//2))
    shell("input","text","1999")
    back()
    shot("09-filter-empty",("当前条件下没有相似照片组","清除条件"))
    assert tap("清除条件")
    shot("10-clear-stays-similar",("3 组 / 9 张","对比"),("共 0 项",))
if __name__=="__main__":
    audit()
