# SwipePP（FlipYear）9:16 竖屏宣传视频策划与制作手册

> **版本**：v1.0 · 主片 42 秒（9:16 竖屏）+ 快剪 18 秒预告版  
> **适用平台**：小红书 / 抖音 / Instagram Reels / 应用商店预览  
> **视觉基调**：**典藏年鉴电影感（日光画廊 × 暗夜暗房） × Apple 式极简产品大片**  
> **核心主张**：*「别再像做家务一样删照片，把整理相册变成翻阅典藏年鉴。」*

---

## 目录

1. [创意总纲与视觉规范](#1-创意总纲与视觉规范)
2. [42 秒主片逐镜分镜脚本（12 镜）](#2-42-秒主片逐镜分镜脚本12-镜)
3. [18 秒快剪预告片裁切映射表](#3-18-秒快剪预告片裁切映射表)
4. [声音设计、配乐曲线与多版本口播稿](#4-声音设计配乐曲线与多版本口播稿)
5. [真机 60fps 录屏实操 SOP 与后期合成参数](#5-真机-60fps-录屏实操-sop-与后期合成参数)
6. [AI 辅助生成提示词库（视频 / 静帧 / 配乐 / 配音）](#6-ai-辅助生成提示词库视频--静帧--配乐--配音)
7. [多平台发布物料包（小红书 / 抖音 / Reels）](#7-多平台发布物料包小红书--抖音--reels)

---

## 1. 创意总纲与视觉规范

### 1.1 核心策略与情绪漏斗

传统相册清理类 App 的宣传往往陷入“红色警告 + 手机卡顿焦虑”的廉价广告套路。SwipePP 的真正壁垒在于**将「清理冗余」升维为「策展回忆」**。因此全片采用 5 幕情绪漏斗：

```text
00s    04s         12s               26s            36s      42s
├──────┼───────────┼─────────────────┼──────────────┼────────┤
│ ACT1 │   ACT 2   │      ACT 3      │    ACT 4     │  ACT 5 │
│ 痛点  │  3D画册    │   极致清理三连   │   月历与足迹  │ 隐私收口│
│ 钩子  │  不规则拼图 │ 弧形·摇撤·连拍压缩│ 印章·地图·缩放│ 双主题落版│
└──────┴───────────┴─────────────────┴──────────────┴────────┘
 焦虑共鸣    颜值惊艳       高频爽感卡点       情感仪式感     信任转化
  (冷灰)    (日光画廊)   (Apple微距/拟音)    (暗夜暗房)    (双主题同框)
```

### 1.2 双主题视觉色板（100% 沿用 App 真实设计系统）

后期包装底板、动能文字、数据跳字与转场光效必须严格锁死以下色值，确保真机界面与外部包装融为一体：

| 视觉氛围 | 使用时段 | 角色 | Hex 色值 | 用途说明 |
|---|---|---|---|---|
| **日光画廊（Light）** | 00:04 – 00:26 | 暖白石膏底色 | `#F6F5F0`（渐变 `#FDFCFA` → `#ECEAE2`） | 3D 书架、拼图工坊与清理卡点段的背景底板 |
| **日光画廊（Light）** | 00:04 – 00:26 | 主墨色文字 | `#121316` | 动能主标题、手机阴影基色 |
| **日光画廊（Light）** | 00:04 – 00:26 | 克莱因钴蓝 | `#2548D6` | 关键词高亮、进度条与聚焦光环 |
| **日光画廊（Light）** | 00:04 – 00:26 | 香槟琥珀 | `#D99429` | 典藏金点缀、收藏星标与年份装饰线 |
| **暗夜暗房（Dark）** | 00:26 – 00:42 | 天鹅绒曜石黑 | `#0E1017`（渐变 `#141823` → `#090B10`） | 暗房灯箱、足迹地图与隐私落版段背景 |
| **暗夜暗房（Dark）** | 00:26 – 00:42 | 象牙暖白文字 | `#F3F1EC` | 暗房段主标题与落版 Slogan |
| **暗夜暗房（Dark）** | 00:26 – 00:42 | 荧光钴蓝 / 暖金 | `#6B8FFF` / `#F0B44C` | 暗房光晕、足迹航线与高光角标 |
| **语义动效色** | 全片通用 | 朱砂红 / 翡翠绿 | `#E5394E` / `#0E9F6E` | 上滑清理微光 / 下滑保留与月度「已整理」印章 |
| **硬壳书脊色** | 书架与落版 | 曜石 / 深钴 / 墨青 | `#16181F` / `#1B2E5C` / `#143C42` | 3D 精装年鉴封面阴影与装帧底纸 |

### 1.3 字体排印体系

- **年份与章节大数字**：`Playfair Display Bold`（如 `2026`、`01`、`09`，紧字距 `-2%`，营造摄影画册典藏感）
- **中文主标题 / 动能大字**：`思源黑体（Noto Sans SC）Bold` 或 `苹方-简 中粗`，英文混排配 `Outfit SemiBold / Bold`
- **精密遥测数据（存储、张数、EXIF）**：`JetBrains Mono Medium / Bold`（如 `18,420 PHOTOS`、`+4.8 GB FREED`、`1400×2000 HD`）
- **字幕克制铁律**：单屏关键词不超过 **8 个汉字**，绝不堆砌完整长句；文字出现与消失严格对齐鼓点或交互起止帧（入场 `180ms` Ease-Out 轻上浮 `16px` + 渐显）。

### 1.4 9:16 竖屏社交平台安全区布局（1080 × 1920）

```text
┌─────────────────────────────────────┐ 0 px
│      [顶部安全禁区：0 – 270 px]       │ ← 避开状态栏 / 小红书&抖音顶部搜索栏
├────────────────────────────────┬────┤ 270 px
│                                │    │
│   ★ 上方动能大字区（280–460px）  │ 右 │
│                                │ 侧 │
│   ┌────────────────────────┐   │ 互 │ ← 右侧 140 px 禁放文字与核心按钮
│   │                        │   │ 动 │   （避开点赞/收藏/评论/头像栏）
│   │    真机 / 3D 样机主舞台  │   │ 禁 │
│   │     (约 680 × 1060)    │   │ 区 │
│   │   水平略偏左 15–20px    │   │    │
│   └────────────────────────┘   │    │
│                                │    │
├────────────────────────────────┴────┤ 1540 px
│     [底部安全禁区：1540 – 1920 px]    │ ← 避开平台文案、音乐条、进度条
└─────────────────────────────────────┘ 1920 px
```

---

## 2. 42 秒主片逐镜分镜脚本（12 镜）

> **剪辑基准**：`1080 × 1920` · `60 fps` · 导出码率 `≥ 20 Mbps`（H.264/HEVC 高质量）  
> **节拍结构**：前 12 秒自由温暖节奏（约 88 BPM 钢琴氛围）→ 第 12 秒快门硬切至 124 BPM 极简电子鼓点 → 第 26 秒弦乐延展收缓 → 第 38 秒骤停留白。

| 镜号 | 时间码 | 时长 | 幕次 / 卖点 | 画面构图与真机交互动作 | 运镜与转场 | 屏幕动能大字（中文 / 英文点缀） | 拟音（Foley）与配乐节拍 |
|---|---|---:|---|---|---|---|---|
| **S01** | `00:00.0 – 00:02.5` | 2.5s | **ACT 1** 痛点钩子 | 冰冷灰底满屏密密麻麻的杂乱相册缩略图（重复连拍、截屏、糊片混杂）极速向上滚动；中央弹出极简等宽数字警报：`18,420 张` / `剩余 1.2 GB`（轻微红光呼吸）。 | 镜头微推进（Scale 100%→106%）；结尾瞬间**急停**。 | **相册 18,420 张**<br>`一直懒得理？` | 低频心跳嗡鸣 + 快速翻滚沙沙声；`00:02.5` 清脆**徕卡机械快门声**切断杂音。 |
| **S02** | `00:02.5 – 00:04.5` | 2.0s | **ACT 1→2** 质感反转 | 画面从冷灰瞬间切换为暖白石膏日光画廊（`#F6F5F0`）；零散照片向中心聚拢、折叠，化作一本带硬壳书脊与纸页叠边的 **2026 年度典藏画册** 立于画面中央。 | 3D 翻折聚合动画（或 AI 过渡空镜衔接真机 Bookshelf 首页）。 | **把清理相册**<br>**变成翻阅年鉴** | 柔和温暖的模拟电钢第一枚和弦落下 + 厚实精装书合页声。 |
| **S03** | `00:04.5 – 00:08.0` | 3.5s | **ACT 2** 3D 年度书架 | 真机展示 **影集书架（Bookshelf）**：手指流畅左滑拨动 3D 书架，2026 / 2025 / 2024 年度画册带真实透视旋转与环境光晕切换，停在 2026 封面；左上角轻扫过顶部空间账本胶囊。 | 手机略微斜角 12° 3D 悬浮，随滑屏同步做轻微视差回摆。 | **3D 年度书架**<br>`YOUR YEARS, BOUND` | 每次翻过一本画册配一声精密表冠阻尼滴答声（Tick-Tick）。 |
| **S04** | `00:08.0 – 00:12.0` | 4.0s | **ACT 2** 不规则拼图封面 & 导出 | 点击 2026 封面右上角玻璃圆钮进入 **封面工坊**，切至「拼图」模式：极速连续展示 **杂志斜切 → 拍立得手账 → 艺术嵌窗** 模板切换（每 0.6s 卡点换一版）；手指点选两格**互换照片**、双指缩放微调构图，最后轻点「导出高清图」弹出完成提示。 | 局部 1.35x 微距特写拼图画布区域，导出瞬间拉回全机视野；末尾用「导出完成光闪」硬切进下一幕。 | **不规则杂志拼图**<br>`斜切 · 拍立得 · 高清导出` | 模板切换：干脆磁吸贴合声（Snap×3）+ 导出成功清亮提示音；`00:12.0` **主鼓点正式炸入（124 BPM）**。 |
| **S05** | `00:12.0 – 00:16.5` | 4.5s | **ACT 3** 弧形清理 & 时间刻度条 | 切入 **弧形清理（Arc Cleaner）**：连续三连畅快手势卡拍——① 上滑糊片飞入回收站（边缘闪朱砂红 `#E5394E`）；② 下滑佳作丝滑保留（翡翠绿 `#0E9F6E` 确认）；③ 再次上滑截屏清理。紧接着镜头下移特写**底部贝塞尔时间刻度条**，拇指沿弧形刻度一拖，日期指针顺滑跃迁至 10 月卡片。 | 强节奏匹配剪辑（Match Cut）：每次手势落点严格踩在 1/2 拍上，镜头随上/下滑轻微做 ±2° 动态倾斜呼应惯性。 | **上滑清理 · 下滑珍藏**<br>`弧形刻度，一拖直达` | 空气破风 Whoosh（上滑）+ 温润木琴音（下滑）+ 刻度拖拽细腻齿轮滑音。 |
| **S06** | `00:16.5 – 00:19.5` | 3.0s | **ACT 3** 摇一摇撤销 | 故意将一张极其好看的日落/人物合照上滑误删 → 切入 0.8s **实拍/3D 手持手机轻摇一晃**特写 → 立即切回真机画面，弹出「已摇动撤销 · 媒体回到时光轴」，刚才的照片带 Q 弹物理阻尼瞬间弹回画面中央！ | 故意在误删瞬间做 0.2s 音乐抽空（Beat Drop），摇动瞬间鼓点恢复并配合弹性回弹曲线。 | **手滑误删？**<br>**摇一摇，立刻回来** | 音乐短暂静音 0.2s → 清脆物理弹簧回弹声（Spring Pop）+ 轻微震动低频。 |
| **S07** | `00:19.5 – 00:22.5` | 3.0s | **ACT 3** 连拍智能堆叠精选 | 进入 **画廊（Gallery）** 点击「连拍组」筛选，展开一组 6 张相似连拍，点开对比视图 → 一键点击 **「仅保留最佳」**，其余 5 张叠影瞬间折叠飞走，只留最清晰的一张并点亮优选角标。 | 卡片折叠瞬间加速（Speed Ramp 180%）强化干脆利落感。 | **连拍智能堆叠**<br>`一键仅留最佳` | 扑克牌洗牌收拢声（Card Riffle）+ 清脆勾选叮咚声。 |
| **S08** | `00:22.5 – 00:26.0` | 3.5s | **ACT 3** 安全批量压缩释放空间 | 画廊多选多张大图 → 打开 **批量压缩** 面板，选中「近无损」档位确认 → 画面叠印精密等宽数字高速滚动：`+4.8 GB 已释放`；同步在手机下方滑出安全保障标签条：`保留 EXIF 信息 · 原图暂存回收站可还原`。 | 数据跳字配合微距光束扫过进度条，最后切一个 0.7s **回收站（Trash Vault）** 安心暂存快闪确认镜头。 | **近无损批量压缩**<br>`省空间 · 留EXIF · 可还原` | 高频电子计数器跳字声 + 空间释放达成饱满和弦。 |
| **S09** | `00:26.0 – 00:29.5` | 3.5s | **ACT 4** 翻书月历 & 月度印章 | 节拍转为抒情宽广弦乐——点击年度画册进入 **翻书月历（Flipbook）**：纸页真实翻动从 9 月翻到 10 月，当月最后一项整理完成后，右上角稳稳落下一枚立体翡翠绿 **「已整理」月度印章**，随后一键切换至「月内画廊」并演示双指捏合四阶无级缩放。 | 纸页翻动顺接微推进，印章落下瞬间画面做 2px 极轻微低频震颤（Tactile Impact）。 | **翻书月历**<br>`给每个月，盖上完成印章` | 真实厚纸翻页声（Page Turn）+ 橡皮图章落纸低频闷响（Stamp Thud）。 |
| **S10** | `00:29.5 – 00:34.0` | 4.5s | **ACT 4** 暗夜暗房 & 足迹地图 | 一道暗房遮罩从右向左优雅扫过屏幕，界面丝滑切换为 **暗夜暗房（`#0E1017`）**！展示 **足迹地图（Footprint Map）**：照片簇化作发光锚点散布地图；手指沿右侧**地点快滑轨**上下滑动，镜头从京都优雅飞跃至上海与青岛，底部地点卡片伴随水平手势丝滑切换。 | 水平擦除转场（Daylight → Darkroom）；地图飞跃段叠加轻微胶片暗角与柔和琥珀光晕。 | **暗夜暗房 · 足迹地图**<br>`每一张照片，都记得坐标` | 柔和丝滑的飞行风声 + 定位锚点微弱玻璃清音。 |
| **S11** | `00:34.0 – 00:37.5` | 3.5s | **ACT 5** 纯本地零隐私宣言 | 画面拉远，两台手机呈经典 Apple 斜角双机位同框：左侧**日光画廊 3D 拼图封面**、右侧**暗夜暗房足迹/灯箱**；两机上方依次清晰浮现三个极简毛玻璃胶囊徽章：`100% 本机运行` · `无需登录账号` · `零云端上传`。 | 缓慢匀速拉远（Slow Pull-Back），双机呈现雕塑级边缘高光。 | **你的回忆**<br>**只留在你的手机里** | 鼓点抽离，仅剩空灵钢琴与温暖合成器余韵。 |
| **S12** | `00:37.5 – 00:42.0` | 4.5s | **ACT 5** 品牌定格落版 | 双机优雅淡隐为背景柔光，画面正中呈现 **SwipePP** App 定制图标与衬线/现代无衬线组合标识；下方依次浮现主 Slogan 与轻量行动指引，最后 0.8s 干净定格方便观众截图或点击主页。 | 极简淡入定格，图标边缘一道微弱香槟金高光扫过（Sheen Sweep）。 | **SwipePP**<br>`让整理相册，成为翻阅年鉴`<br>`Android · 开源免费 / 本地优先` | 最后一个清澈的单音钢琴尾音自然消散。 |

---

## 3. 18 秒快剪预告片裁切映射表

> 适用于 **Google Play / 应用商店预览视频**、**Instagram Reels 高频短片** 或 **GitHub README 动图/短视频**，无需重新拍摄，直接从上述 12 个镜头抽取精剪：

| 精剪段 | 时间码 | 复用原镜号 | 剪辑重点与字幕 |
|---|---|---|---|
| **开场钩子** | `00:00 – 00:02.5` | `S01 + S02` 加速版 | 1.2s 相册爆满 → 1.3s 折叠成 2026 硬壳画册（字：`把清理相册，变成翻阅年鉴`） |
| **封面颜值** | `00:02.5 – 00:06.0` | `S03 + S04` 精华 | 3D 书架一划 + 拼图 3 套模板卡点快切（字：`3D 年度书架 · 不规则杂志拼图`） |
| **解压清理** | `00:06.0 – 00:11.0` | `S05 + S06` 精华 | 上滑删/下滑留 + 摇一摇弹回（字：`弧形滑动清理 · 摇一摇秒撤销`） |
| **硬核省空间** | `00:11.0 – 00:14.0` | `S07 + S08` 精华 | 连拍仅留最佳 + `+4.8 GB` 压缩跳字（字：`连拍择优 · 近无损批量省空间`） |
| **足迹与落版** | `00:14.0 – 00:18.0` | `S10 + S12` 精华 | 暗夜足迹一秒飞跃 → 双主题隐私落版（字：`SwipePP · 纯本地 3D 年度影集`） |

---

## 4. 声音设计、配乐曲线与多版本口播稿

### 4.1 音乐情绪与 BPM 曲线

- **`00:00 – 00:02.5`（紧张悬念）**：极简低频 Sub-bass + 手机屏幕急促滚动摩擦声，制造相册积压感。
- **`00:02.5 – 00:12.0`（典藏苏醒 · ~88 BPM）**：干净的毛毡钢琴（Felt Piano）+ 极轻黑胶质感，温暖而不甜腻。
- **`00:12.0 – 00:26.0`（Apple 产品卡点 · 124 BPM）**：快门声触发干脆的极简打击乐（Rimshot + Crisp Hi-hat + 弹性 Pluck Bass），每一记交互手势严丝合缝卡在节拍上。
- **`00:26.0 – 00:37.5`（电影升华 · 124 BPM 减半律动）**：保留轻柔节奏，加入宽广温暖的大提琴/合成器 Pad，配合月历印章与暗房足迹地图。
- **`00:37.5 – 00:42.0`（克制余韵）**：鼓点抽空，只留一枚清澈温暖的钢琴主和弦自然衰减。

### 4.2 关键拟音（SFX / Foley）采购清单

剪辑时可在剪映/Epidemic Sound/Artlist 搜索以下关键词精准铺轨（音量建议压在 BGM 之上 `+2dB`，保持轻盈清脆不刺耳）：
1. `Camera Shutter Mechanical Leica`（`00:02.5`、`00:12.0` 情绪转折切点）
2. `Hardcover Book Close Soft`（`00:03.5` 书本成型）
3. `Watch Crown Click / Subtle UI Tick`（`00:05.0 – 00:07.5` 3D 书架拨动、刻度拖拽）
4. `Magnetic Snap Soft`（`00:08.5 – 00:11.0` 拼图模板切换与槽位互换）
5. `Soft Paper Whoosh` + `Marimba Single Note`（`00:12.5 – 00:16.0` 上滑清理 / 下滑保留）
6. `Elastic Pop / Spring Bounce Subtle`（`00:18.0` 摇一摇撤销照片弹回）
7. `Card Deck Riffle Fast`（`00:21.0` 连拍组一键折叠）
8. `Rubber Stamp On Paper Thud`（`00:27.5` 月度「已整理」印章落下）

### 4.3 可选配音稿（主推无旁白动能字幕版；如需人声配音可直接录用）

#### 方案 A：中文治愈克制旁白版（约 125 字，适配 42 秒从容语速，推荐低沉温柔中性声线）

> **00:00 – 00:04**  
> 手机里攒了上万张照片，却总提不起劲去整理？  
> **00:04 – 00:12**  
> 试试把相册装进 3D 年度画册。自由套用斜切、拍立得不规则拼图，给每一年定制一张专属封面。  
> **00:12 – 00:19**  
> 上滑清理、下滑珍藏，拖动时间刻度直达任意一天；不小心划错了？摇一摇手机，瞬间回来。  
> **00:19 – 00:26**  
> 连拍一键只留最佳，大图近无损批量压缩，保留 EXIF 信息，原图暂存回收站随时可还原。  
> **00:26 – 00:34**  
> 翻完一月，盖下整理印章；切进暗夜暗房，在足迹地图里重走去过的每一座城。  
> **00:34 – 00:42**  
> 全程本地运行，无需账号，零隐私上传。SwipePP，把整理相册变成翻阅典藏年鉴。

#### 方案 B：英文国际版旁白（适配 Reels / YouTube Shorts / GitHub 国际推广）

> **00:00 – 00:04**  
> Thousands of photos sitting untouched?  
> **00:04 – 00:12**  
> Turn your camera roll into a 3D annual monograph—styled with editorial diagonal and Polaroid collage covers.  
> **00:12 – 00:19**  
> Swipe up to toss, swipe down to keep, scrub smoothly through time—and simply shake to undo.  
> **00:19 – 00:26**  
> Pick the best shot from every burst, batch-compress safely with EXIF intact, and reclaim gigabytes in seconds.  
> **00:26 – 00:34**  
> Stamp each month complete, then glide across your footprint map in Nocturnal Darkroom mode.  
> **00:34 – 00:42**  
> 100% on-device. No account. Zero cloud uploads. **SwipePP**—curate your years, not just your storage.

---

## 5. 真机 60fps 录屏实操 SOP 与后期合成参数

### 5.1 录屏前环境准备（避免穿帮的 5 个细节）

1. **开启演示模式状态栏**：通过 Android 开发者选项或 System UI Demo Mode 将顶部状态栏净化为固定时间（如 `09:41`）、满格 Wi-Fi、100% 电量、**零杂乱通知图标**。
2. **素材准备**：
   - 若使用内置体验库：首次打开 SwipePP 在空态页点击 **「加载示例影集」**，内置已含跨年份、带连拍组、带多城市 GPS 坐标的高颜值摄影图，无需担心泄露个人隐私照片。
   - 若使用个人精选实拍图：建议挑选色彩统一、构图优秀的风景/旅行/日常胶片感照片（30–60 张即可），并预先制造 1 组 5–6 张的连拍组和 2 张截屏用于演示清理。
3. **关闭录屏小红点与触摸小白点**：除需要强调手势的镜头外关闭系统小白点（手势提示优先在后期用极简半透明白色微光圆环模拟，质感比系统圆点高一个量级）。
4. **帧率与分辨率**：手机原生录屏设置为 **1080p 或更高、60fps、高码率**；确保系统未开启「省电模式」或「减弱动画」，让 3D 书架与弹簧动效满帧输出。
5. **双主题分段录屏**：先在 **日光画廊（浅色）** 下一次录完 `S03 – S09`，再在顶部主题按钮切至 **暗夜暗房（深色）** 录完 `S10` 与落版素材 `S11`。

### 5.2 分镜录屏动作清单（10 条素材一次拍齐）

- **Clip 01（3D 书架）**：在影集页匀速左滑 2 次、右滑回 2026，每次停顿 0.8 秒让 3D 阻尼回弹自然完整。
- **Clip 02（不规则拼图工坊）**：点封面右上角定制按钮 → 切「拼图」→ 依次点击「斜切三拼」「拍立得四叠」「画中画双窗」→ 点格 1 再点格 2 互换 → 选中一格双指轻微放大并平移 → 点击「导出高清图」。
- **Clip 03（弧形清理）**：点「直接开始 2026 年度清理」→ 利落上滑 1 张、下滑 1 张、上滑 1 张（保持手指干脆，不犹豫）。
- **Clip 04（时间刻度条）**：同一清理页内，拇指按住底部贝塞尔弧形刻度条从右匀速滑向左，让日期浮标连续跳动。
- **Clip 05（摇一摇撤销）**：故意上滑删掉一张好看的风景照 → 停顿 0.3 秒 → 干脆轻摇手机一次，录下「已摇动撤销」提示条与卡片弹回全过程。
- **Clip 06（连拍堆叠）**：画廊页点「连拍组」胶囊 → 点开连拍对比 → 点「仅保留最佳」。
- **Clip 07（安全批量压缩）**：画廊长按多选 4–5 张大图 → 点底部「批量压缩」→ 选「近无损」开始执行，录下完成后的空间账本或结果提示。
- **Clip 08（翻书月历 & 印章）**：点 2026 封面进翻书月历 → 左右翻 2 个月（含已盖「已整理」印章的月份）→ 切至「月内画廊」并双指慢速捏合演示四阶缩放。
- **Clip 09（暗夜足迹地图）**：切换「暗夜暗房」主题 → 进「足迹」页 → 拖动右侧地点快滑轨，录下地图丝滑飞往 2–3 个城市以及底部卡片左右滑动切换动画。
- **Clip 10（双主题静帧/慢扫）**：分别在日光画廊书架页和暗夜暗房灯箱/足迹页录 4 秒稳定静止画面，用于 S11 双机同框合成。

### 5.3 剪映 / AE 后期包装建议

- **手机样机壳**：使用无边框哑光钛金属/深空灰极简 Android 样机（如 Rotato / AE 3D Layer / 剪映智能样机），避免厚重廉价卡通边框；样机周围加柔和扩散投影（`Y +28px`, `Blur 64px`, `Opacity 18%`）。
- **运动模糊**：所有 3D 手机旋转、拼图硬切与加速段开启 `Shutter Angle 120°` 轻微运动模糊，立刻拉出 Apple 官方宣传片丝滑感。
- **微光质感**：在浅色画廊底板顶部叠加 `8%` 不透明度的香槟暖光径向渐变，在暗夜暗房底板叠加 `12%` 钴蓝径向光晕，与 App 内 `ArtisticGalleryBackdrop` 保持 100% 一致。

---

## 6. AI 辅助生成提示词库（视频 / 静帧 / 配乐 / 配音）

> 下列提示词针对 **2026 主流工作流** 编写，可直接复制到 **Veo / 可灵（Kling）/ Runway Gen-3 / Midjourney / Suno** 中使用。核心原则：**AI 只负责电影感空镜、3D 过渡与音乐，绝不让 AI 硬生 App 界面文字。**

### 6.1 AI 视频空镜提示词（Veo / 可灵 / Runway）

#### ① S02 开篇过渡：凌乱照片坍缩装订成硬壳年度画册（9:16）
```text
Vertical 9:16 cinematic macro commercial shot in a serene minimalist fine-art gallery with warm alabaster plaster background (#F6F5F0) and soft natural skylight. Hundreds of scattered translucent photographic prints floating in mid-air gracefully swirl inward and fold seamlessly into a single sculpted obsidian-navy hardcover photography monograph book standing upright in center frame, with crisp cream paper page edges and subtle linen spine texture. Apple product film lighting, ultra-smooth 60fps slow-motion physics, shallow depth of field, clean negative space at top and bottom, no text, no watermark.
```

#### ② S06 中段实拍替代：极简手持微距轻摇手机（用于衔接真机「摇一摇撤销」）（9:16）
```text
Vertical 9:16 minimalist Apple-style studio commercial close-up. A sleek frameless matte titanium smartphone held gently in one hand against a clean warm off-white gallery backdrop (#F6F5F0). The hand performs a crisp, effortless single wrist shake gesture, catching soft specular rim light along the titanium frame. Pure green/neutral screen surface ready for screen replacement, ultra-crisp studio softbox lighting, subtle motion blur, 60fps commercial aesthetics, no logos, no text.
```

#### ③ S10→S11 暗夜暗房氛围过渡背景（用于叠放双主题真机样机）（9:16）
```text
Vertical 9:16 luxury darkroom studio backdrop loop. Deep velvet obsidian gradient (#0E1017 to #141823) with slow, hypnotic volumetric skylight beams in subtle cobalt sapphire (#6B8FFF) and warm champagne amber (#F0B44C) drifting gently across matte textured dark stone. Minimalist Leica darkroom atmosphere, ultra-clean composition with generous central empty space for smartphone UI compositing, subtle fine film grain, 60fps, seamless loop, no objects, no text.
```

### 6.2 AI 封面底图 / 静帧提示词（Midjourney / Nano Banana / Imagen）

#### 小红书 & 抖音高点击 9:16 视频封面底图（留出中间放真机样机）
```text
Minimalist contemporary museum gallery tabletop scene, vertical 9:16 aspect ratio. Soft warm alabaster daylight (#F6F5F0) split diagonally with a velvety obsidian darkroom shadow (#0E1017), delicate natural window light beams casting crisp architectural shadows, subtle fine paper grain texture, clean empty central hero space for placing a floating smartphone mockup, high-end editorial art direction, Apple keynote aesthetics, ultra-clean, 8k, no text, no phone.
```

### 6.3 AI 配乐生成提示词（Suno / Udio）

```text
Style / Tags:
Minimalist Apple Keynote Electronic, Felt Piano, Modern Cinematic Tech Commercial, 124 BPM, Clean Crisp Percussion, Warm Analog Synth Pad, Editorial Luxury, Instrumental Only, No Vocals

Structure / Prompt:
A 45-second sleek instrumental commercial track.
[0:00-0:12] Soft intimate felt piano chords with warm gallery air and subtle analog warmth, calm and refined.
[0:12] Crisp camera shutter transient drop into a tight, upbeat 124 BPM minimalist electronic groove with snappy rimshots, subtle tactile clicks, and bouncy muted pluck bass.
[0:26-0:37] Lush emotional warm synth strings bloom over the half-time beat, cinematic travel nostalgia vibe.
[0:38-0:45] Beat drops out cleanly, ending on one clear resonant felt piano chord fading into pure silence.
```

---

## 7. 多平台发布物料包（小红书 / 抖音 / Reels）

### 7.1 视频封面构图与大字模板（9:16）

- **画面方案**：左高右低双机位（左侧展示日光画廊 **2026 不规则拼图 3D 书封**，右侧微露 **暗夜足迹地图**），左上角贴一枚小号等宽胶囊标签 `纯本地 · 零上传`。
- **封面大字（3 选 1）**：
  1. `这才是相册清理该有的样子`（副标：`3D 年度画册 × 不规则拼图`）
  2. `把 18,000 张照片装进 3D 年鉴`（副标：`上滑清理 · 摇一摇秒撤`）
  3. `终于把相册理成了艺术画册`（副标：`Android 本地宝藏 App`）

### 7.2 分平台标题与正文文案

#### 小红书（重审美、重细节、重“宝藏效率工具”收藏感）
- **备选标题**：
  - `救命！这居然是个相册清理 App？把每年照片做成 3D 杂志画册了`
  - `相册爆满党狂喜！终于找到把清理照片做得像翻画册一样的 Android App`
  - `不联网、无账号！我把一万张废片和旅行照理成了 3D 年度年鉴`
- **正文文案**：
  > 手机里攒了上万张照片，每次打开系统相册看到密密麻麻的网格就瞬间放弃整理……  
  > 直到用了 **SwipePP**，才发现清理相册其实可以是一件很有仪式感的事：
  >
  > ▫️ **3D 年度书架 + 不规则拼图封面**：按年份装订成精装画册，内置杂志斜切、拍立得手账、艺术嵌窗 9 套模板，支持互换槽位、双指微调，还能一键导出高清封面图。  
  > ▫️ **弧形滑动清理 + 摇一摇撤销**：上滑进回收站、下滑保留，拖动底部弧形时间刻度直达任意一天；手滑划错摇一摇手机立刻弹回来。  
  > ▫️ **连拍择优 + 近无损批量压缩**：连拍自动堆叠一键「仅保留最佳」；大图批量安全压缩，保留拍摄时间与 GPS 定位，原图暂存回收站随时可还原。  
  > ▫️ **翻书月历 & 暗夜足迹地图**：每理完一个月自动盖下「已整理」印章，在暗夜暗房里沿着足迹地图重走去过的每座城。  
  > ▫️ **100% 本地运行**：无需登录账号，不上传任何一张照片，纯本地安全省心。
  >
  > 第一次打开也可以先点「加载示例影集」直接体验完整交互，你们手机相册现在囤了多少张照片？评论区比一比 👇
- **推荐标签**：`#宝藏App分享` `#相册整理` `#Android软件` `#独立开发` `#摄影日常` `#手机内存清理` `#极简美学` `#数字断舍离`

#### 抖音（重前 3 秒钩子 + 强节奏解压爽感 + 评论互动）
- **视频标题**：
  > 手机照片堆了上万张一直懒得理？试试这个把相册变成 3D 年度画册的宝藏清理工具：不规则拼图封面、弧形滑动清理、摇一摇秒撤销、连拍一键留最佳，全程纯本地不上传！ `#安卓宝藏软件` `#相册清理` `#手机内存不足` `#效率神器` `#App推荐`
- **置顶评论引导**：
  > 软件叫 **SwipePP**（纯本地运行、无需账号、开源免费），支持日光画廊 & 暗夜暗房双主题，想看「不规则拼图封面」详细玩法的扣 1 👇

#### Instagram Reels / YouTube Shorts（简洁国际审美）
- **Caption**：
  > Stop treating photo cleanup like a chore. Meet **SwipePP** — a local-first Android photo & video organizer that turns your camera roll into a 3D annual monograph.  
  > ✦ 3D Bookshelf & 9 Irregular Editorial / Polaroid Collage Covers (HD export)  
  > ✦ Arc Swipe Cleaner, Bézier Time Scrubber & Shake-to-Undo  
  > ✦ Smart Burst Stacking & Safe Batch Compression (EXIF preserved, reversible)  
  > ✦ Flipbook Month Stamps & Nocturnal Darkroom Footprint Map  
  > ✦ 100% On-Device · No Account · Zero Cloud Uploads  
  > `#AndroidApps` `#PhotoOrganizer` `#IndieDev` `#MinimalistUI` `#DigitalDeclutter` `#PhotographyApp`
