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

def run():
    global mode,read_settings
    mode=os.environ["AUDIT_LABEL"]
    w,h=1080,2340
    shell("wm","size",f"{w}x{h}")
    shell("wm","density","420")
    font=os.environ["AUDIT_FONT"]
    shell("settings","put","system","font_scale","1.0")
    shell("cmd","uimode","night",os.environ["AUDIT_NIGHT"])
    for scale in ("window_animation_scale","transition_animation_scale","animator_duration_scale"):
        shell("settings","put","global",scale,"1")
    read_settings={"wmSize":shell("wm","size").decode().strip(),"wmDensity":shell("wm","density").decode().strip(),"fontScale":"1.0"}
    launch()
    settled_capture("00-first-open")
    dismiss()
    for perm in ("android.permission.READ_MEDIA_IMAGES","android.permission.READ_MEDIA_VIDEO","android.permission.ACCESS_MEDIA_LOCATION"):
        adb("shell","pm","grant",package,perm,check=False)
    for _ in range(3):
        if confirmed("当前包含内置示例影集"): break
        if tap(["加载示例影集","先加载示例影集体验"],any_match=True,record=False):
            time.sleep(2.5)
        else: root();dismiss()
    assert confirmed("当前包含内置示例影集"), "Synthetic album not loaded"
    shell("settings","put","system","font_scale",font)
    read_settings["fontScale"]=font
    root();dismiss()
    results=[]
    def isone(tree, labels):
        return any(k in a for n in nodes(tree) for a in label(n) for k in labels)
    def shot(name, labels=()):
        tree=settled_capture(name)
        ok=bool(events[-1]["stable"] and events[-1]["image_pixels"]==(w,h) and (not labels or isone(tree,labels)))
        results.append({"name":name,"ok":ok,"expect":labels})
        (out/"coverage.json").write_text(json.dumps(results,ensure_ascii=False,indent=2))
        return ok
    def go(name,action,labels):
        try:
            if not action():
                results.append({"name":name,"ok":False,"expect":labels,"reason":"入口未命中"})
                return False
            return shot(name,labels)
        except (AssertionError,subprocess.SubprocessError) as e:
            results.append({"name":name,"ok":False,"expect":labels,"reason":str(e)})
            return False
        finally:
            (out/"coverage.json").write_text(json.dumps(results,ensure_ascii=False,indent=2))
    def dock(t):
        if tab(t):return True
        root();dismiss()
        return t=="影集" or tab(t)
    def year():
        return dock("影集") and (tap("翻阅月历",any_match=True,record=False) or year_open())
    def cleaner():
        if not dock("画廊"):return False
        return tap("画廊工具",record=False) and tap(["滑动整理","整理当前筛选"],record=False)
    def preview(wants):
        if not dock("画廊"):return False
        return tap(wants,any_match=True,record=False)
    go("01-bookshelf",lambda:dock("影集"),["翻阅月历","示例影集"])
    if go("02-settings",lambda:tap("打开偏好设置",any_match=True,record=False),["偏好设置"]):
        swipe(570,1670,570,920)
        shot("03-settings-more",["偏好设置","主题","时间顺序"])
        back()
    if go("04-yearbook",year,["年鉴","年度影集"]):
        if go("05-annual-review",lambda:tap(["回顾","开始轻量回顾","本年回顾"],any_match=True,record=False),["轻量回顾","年度回顾","轻松回顾","去向"]):
            swipe(830,1120,220,1120);shot("06-review-next",["回顾","关闭","保留","播放"])
        back()
    go("07-annual-treasure",lambda:year() and tap(["查看年度珍藏","年度珍藏"],any_match=True,record=False),["年度珍藏","智能推荐"])
    go("08-gallery",lambda:dock("画廊"),["筛选","切换布局"])
    if go("09-gallery-filter",lambda:tap("筛选",record=False),["高级筛选","地点","标签"]): back()
    if go("10-gallery-tools",lambda:tap("画廊工具",record=False),["滑动整理","轻松回顾"]):back()
    if go("11-photo-preview",lambda:preview(["清水寺石阶晚霞","高山倒影摄影","安静的清水寺"]),["关闭预览"]):back()
    if go("12-video-preview",lambda:preview(["东京雨后手冲拉花实拍","视频预览"]),["关闭预览","暂停预览"]):back()
    if go("13-similarity",lambda:dock("画廊") and tap("相似照片",any_match=True,record=False),["相似照片","相似索引"]):
        if go("14-similarity-compare",lambda:tap("对比",record=False),["对比相似照片"]):back()
    if go("15-cleaner",cleaner,["待处理","剩余","整理"]):
        if go("16-cleaner-staged",lambda:tap(["移入回收站","舍弃"],record=False),["剩余","待处理","撤销","待确认"]):
            back()
        else: back()
    go("17-footprint",lambda:dock("足迹"),["浏览地点","足迹"])
    if go("18-place-book",lambda:tap("浏览地点",record=False),["地点册"]):
        go("19-place-detail",lambda:tap(["东京","京都","大阪","阿尔卑斯"],any_match=True,record=False),["整理待处理","地点照片","返回地点册","地图中查看"])
        back()
    if go("20-vault",lambda:dock("回收站"),["废弃回收站","回收站很干净"]):
        if go("21-vault-confirm",lambda:tap(["清理已选","清空回收站","确认清理"],record=False),["确认清理","移除示例媒体","移入系统回收站"]):back()
    print("COVERAGE",json.dumps(results,ensure_ascii=False),flush=True)

if __name__=="__main__":
    run()
