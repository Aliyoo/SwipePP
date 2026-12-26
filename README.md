# SwipePP（翻年画报 · Editorial Deco）

[![Android CI](https://github.com/Aliyoo/SwipePP/actions/workflows/android-ci.yml/badge.svg)](https://github.com/Aliyoo/SwipePP/actions/workflows/android-ci.yml)

**SwipePP** 是一款本地优先的 Android 照片与视频整理应用。它把系统相册装订成一套可翻阅的年度画报：竖向年鉴封面、本期目录、月特写跨页、胶片印样画廊、审稿台、山河图足迹、年度珍藏、轻量回顾、最近移出与加密私密影集。整理动作被设计成「留下 / 珍藏 / 移出」的编辑流程，让清理相册更像审阅一期属于自己的杂志。

- 当前主文档对应 `main` 分支的画报版实现。
- 应用名：`SwipePP`；运行时 Application ID：`com.aistudio.flipyear.xkqmvz.deco`。
- 源码包名仍保留脚手架命名空间 `com.example`；`versionName 1.0`。
- SDK：`minSdk 24` · `targetSdk 36` · `compileSdk 36`（minor API level 1）。
- 架构：Kotlin + Jetpack Compose 单 Activity + MVVM + Room，全部媒体内容默认在本机处理，无账号体系。

> 包名说明：项目最初由 Google AI Studio Android 模板生成，applicationId 基础部分沿用模板标识，并加 `.deco` 后缀便于和其他实验构建并存安装；正式发布前可按需统一替换。

## 界面预览

| 年鉴封面 | 本期目录 | 月特写 |
|:---:|:---:|:---:|
| ![年鉴封面](docs/screenshots/deco/yearbook.png) | ![本期目录](docs/screenshots/deco/issue_contents.png) | ![月特写](docs/screenshots/deco/month_feature.png) |

| 印样画廊 | 审稿台 | 山河图足迹 |
|:---:|:---:|:---:|
| ![印样画廊](docs/screenshots/deco/gallery.png) | ![审稿台](docs/screenshots/deco/review_desk.png) | ![山河图足迹](docs/screenshots/deco/footprint.png) |

> 截图来自当前画报版界面与内置示例影集。首次启动空相册页可点击「加载示例影集」体验完整流程；示例数据可随后在设置中一键移除。

仓库还包含一条由代码生成的 9:16 宣传视频：[SwipePP_Promo_9x16.mp4](promo_video/SwipePP_Promo_9x16.mp4)（[预览图](promo_video/SwipePP_Promo_Preview.png)）。

## 核心功能

### 今日：打开就是一张往年今日

- 默认首屏。同一天有往年照片时，每年选一张，按年份从远到近翻看；没有时依次退到同一周、同一个月、最近一天。
- 竖图铺满整页，横图完整显示；上滑进入年鉴。沿用轻量回顾里设置的日期与类型排除规则。

### 年鉴：年度影集封面

- 按年份自动归集本地照片与视频，以竖向长卷陈列每一年；滚动时封面轻微缩放、吸附停稳，右侧年份索引尺可快速跳年。
- 刊头汇总期数、媒体数与地点数，点击可打开存储账本；顶部保留继续整理与设置入口，主题、隐私中心和媒体库维护统一收进设置。
- 封面支持四种模式（`YearbookCoverMode`）：
  - **智能默认**：跟随全局「单图 / 拼图 / 轮播」偏好（默认单图），自动过滤截图与低质图；
  - **不规则拼图**：内置多套杂志/手账模板，支持间距、衬底、槽位互换、单格缩放平移，并可离屏导出 `1400×2000` 高清封面；
  - **单图定格**：锁定一张年度代表作；
  - **多图轮播**：自选 2–6 张高光照片按节拍轮播，系统减弱动画开启时自动降级。
- 长按封面进入封面工坊；点按封面进入该年的「本期目录」。

### 本期目录与月特写

- 「本期目录」以画报排版呈现封面头版、年度珍藏、「回看这一年」入口和各月条目；月份、页码与照片顺序跟随全局正序/倒序设置。
- 年鉴封面 → 目录大封面、目录月小样 → 月特写开篇图使用共享元素转场；双指捏合可返回上一层。
- 「月特写」包含整幅开篇图、按日分栏的图版（末行撑满整宽）和上一/下一月导航；每天第一张在照片足够时可占更大版位。
- 月特写支持长按多选，批量「留下 / 珍藏 / 移出」，也可以通过右上角「整理」直接进入该月审稿台。

### 印样画廊

- 画廊以胶片印样视觉呈现完整时间轴，支持全局正序/倒序、月度分组与媒体类型过滤。
- 双指捏合在四档密度间切换：4 列紧凑网格、3 列标准网格、等高自然比例大图瀑布流、单列沉浸大图流；默认网格密度可在设置中选择。
- 智能筛选覆盖：珍藏、连拍组、模糊/低质、大图省空间、大视频、缺定位、Live 图、动图、截图/录屏、聊天/下载、HEIC/RAW 等特殊格式，以及相似照片。
- 高级搜索支持关键词、日期范围、拍摄地点、元数据标签、智能内容标签、OCR 图中文字与 CN-CLIP 语义画面搜索；弱语义结果会单独分组，避免混淆精确命中。
- 连拍自动堆叠为 Burst 组，可展开、逐帧对比、标记最佳帧或仅保留最佳。
- 多选批处理：留下、珍藏、移出、移动到自定义相册、按当前筛选集合发起审稿台、批量压缩与批量补全定位。
- 相似照片通过 embedding 近似候选 + 精确重排分组，支持整组对比、保护珍藏项、忽略误分组和仅保留基准帧。
- 珍藏照片有独立的馆藏精选/特展视图，并可进入轻量重温。

### 审稿台（清理流）

- 照片始终完整显示；画幅与卡片不一致时，空白处用同一张照片的模糊底色填充。
- 可从月特写、画廊工具抽屉（按当前筛选集合）、足迹地点、无定位媒体或自定义多选集合进入。
- 手势语义统一：上滑移出、下滑留下、双击珍藏、单击原地展开查看、长按打开更多（归入相册 / 跳过 / 逐帧对比）。
- 底部三枚印钮与手势对应：移出（朱红实印）、留下（金环主印）、珍藏（金环小章）。
- 连拍组共用固定卡槽，可整组处理、逐帧对比或仅保留最佳；相似组也可从照片阅读器进入对比与逐张整理。
- 清理会话持久化在 Room 中，支持中断后继续、冲突确认、完成后统计庆祝页、撤销最近一次操作，以及可选摇一摇撤销。
- 月度清理会记录完成印章；年度层面的整理入口在当年没有待审项目时会转为「回看这一年」，避免重复制造待办压力。

### 轻量回顾与年度珍藏

- 「回看这一年」按单年抽取少量照片；全局轻量回顾支持随机回顾与「往年今日」。
- 每轮只取少量照片，不显示剩余总量；左右翻页与日期线预览不改动状态，年度队列按日期翻阅，操作只通过留下/珍藏/移出印章显式提交。
- 支持屏蔽日期区间、排除视频、截图/录屏与文档；回顾进度保存在本机，媒体暂时不可访问时不会误删状态。
- 年度珍藏结合用户已珍藏内容、画质、地点、连拍最佳帧与智能标签做确定性推荐；推荐只提示，不自动改写收藏状态。

### 山河图足迹

- 将带 GPS 的媒体聚合为地点簇，渲染在可缩放的 Slippy 地图上；内置中国大陆 `WGS-84 → GCJ-02` 纠偏。
- 四种底图：中文（高德优先）、国际（ArcGIS/Carto 优先）、OSM、离线矢量网格；瓦片加载失败时可重试，画报双色调滤镜随日夜主题切换。
- 地点详情卡支持拖拽展开、查看该地照片、整理该地媒体；也可集中处理无定位媒体。
- 支持后台补全媒体 GPS/地名索引、基于 24 小时内临近已定位照片的同日推断，以及手动地理编码写入定位（可选同步写入 EXIF）。

### 最近移出与媒体安全

- 普通「移出」不会立即删除系统媒体，而是先进入「最近移出」暂存区；可单张还原、批量还原、按清理会话过滤查看。
- 永久清理前先展示清理方案，区分示例媒体、系统相册媒体与压缩原图；最终删除仍需 Android MediaStore 系统授权确认。
- 压缩副本通过字节完整性验证后才登记；原图先暂存，Room 统计与操作日志按阶段持久化。
- `media_operation_journal` 保存跨 MediaStore/Room 操作的恢复证据；中断后只提示核对，不把未知文件当作可安全删除对象。
- 动态照片配对仍按启发式识别；配对证据不足的媒体不会轻易进入不可逆清理路径。

### 私密影集

- 普通照片或视频可在灯箱中加密移入私密影集；原文件从普通图库移除后，加密副本保存在应用私有目录。
- 加密使用 Android Keystore 保护的 AES/GCM 256-bit 密钥，按 chunk 加密并附带 AAD；同时记录明文 SHA-256 用于完整性核验。
- 查看前需要设备凭据或生物识别解锁；解锁后窗口启用 `FLAG_SECURE`，离开页面自动重新上锁。
- 支持全屏查看、长按多选和批量还原到系统相册；配对动态照片暂不支持移入。

### 桌面小组件

- 提供「那年今日 / 今日影集」桌面小组件：优先显示往年今日照片，缺省时回退到最新照片。
- 小组件同时显示已整理释放空间与连续整理天数，点按回到应用继续整理。

## 本地智能索引与隐私

SwipePP 的智能功能默认在设备端运行；媒体内容不会上传到云端识别。

- **CN-CLIP 语义索引**：按需下载量化视觉/文本 ONNX 模型，生成内容标签、语义向量与画质信号，用于语义搜索、珍藏推荐和相似照片。模型文件来自项目 Release，下载后按大小与 SHA-256 校验，可在隐私中心删除。
- **人物/宠物聚类**：人物使用内置 MobileFaceNet/RetinaFace 流水线提取 embedding；宠物使用 CLIP crop embedding 做低精度相似近似。派生 subject embedding 入库前使用 Android Keystore AES/GCM 加密。
- **OCR 文字索引**：使用设备端 ML Kit 中文文字识别，支持票据/文档识别和图中文字搜索。空结果会记录为已完成，反复失败的媒体不会永久阻塞后台队列。
- **后台索引**：WorkManager 按媒体同步、媒体信息探测、GPS 补全、智能语义、人物宠物聚类、OCR 六个阶段增量执行；每个阶段都可从 Room 状态恢复。
- **隐私中心**：展示本地索引数量、后台索引进度和模型下载状态；可分别关闭、清除或重建智能索引与 OCR 索引。
- **网络暴露边界**：地图瓦片、AI 模型文件下载和系统地理编码可能联网；照片、视频、OCR 内容和语义索引不上传。灯箱另提供「去定位隐私分享」。

## 画报视觉与交互系统

- 双主题：**日光画廊**（暖白纸地、深墨、古金、朱红）与**暗夜暗房**（纸黄、鎏金、朱红），支持跟随系统或手动切换；暗夜底色可选墨绿、镜黑、暖炭、玄青。
- 字体体系：站酷小薇用于稀缺展示标题，搭配 Playfair Display、Outfit、Plus Jakarta Sans 与 JetBrains Mono；数字/编号使用等宽风格，中文正文避免混排滥用。
- 封面装饰都有含义：年份大字的单层套印错位、封面背后的放射纹、有珍藏才盖的「珍」字章、按 12 个月照片量画出的条码。
- 自绘 Deco 组件：纸纹底、双金线、朱红印章、金环印钮、手绘线框图标、胶片齿孔、山河图双色调地图与画报式空态。
- 动效集中在 `ui/theme/Motion.kt`：页面纵深转场、共享元素、印章弹落、快捷报头和减弱动画降级都走统一 token。
- 大字体与无障碍：关键封面和设置控件会随 fontScale 降密或改为纵向排布；装饰性叠影文本清理语义，避免 TalkBack 重复播报。
- 全屏暗房灯箱支持左右翻页、双击/双指缩放、视频播放、下滑关闭、EXIF 参数、分享、外部编辑、私密移入和图注式地点/日期/相似组跳转。
- 宽屏（≥640dp）底部浮动 Dock 自动切换为侧边 NavigationRail。

## 技术栈

| 层 | 选型 |
|---|---|
| UI | Jetpack Compose（Material 3、Navigation-Compose、自绘 Canvas、SharedTransitionLayout、RemoteViews 小组件） |
| 架构 | 单 Activity + MVVM：`MainActivity` → `FlipYearApp` → `FlipYearViewModel` + `LibraryDerivationEngine` → `PhotoRepository` |
| 持久化 | Room 2.7.0（数据库 v23，KSP，导出 schema，注册 v2→v23 迁移）+ SharedPreferences |
| 媒体 | MediaStore 增量扫描、部分照片授权、分区存储写/删授权、EXIF 读取与写回、媒体可访问性 reconciler |
| 图像 | Coil 2.7.0（图片/GIF/视频帧）、分级降采样、离屏封面拼图导出 |
| 视频 | Media3 ExoPlayer / Transformer 1.5.1（内联播放与 H.264/AAC 压缩转码） |
| 本地 AI | ONNX Runtime 1.22.0、CN-CLIP、MobileFaceNet/RetinaFace、ML Kit Chinese Text Recognition 16.0.1 |
| 后台 | WorkManager 2.10.1；索引进度经 Room/SharedPreferences 可恢复 |
| 安全 | Android Keystore AES/GCM、BiometricPrompt 1.1.0、`FLAG_SECURE` |
| 传感与反馈 | 加速度计摇一摇检测、分级触觉反馈 |
| 构建 | AGP 9.1.1、Kotlin 2.4.21、KSP 2.3.5、Gradle 9.3.1 Wrapper、Version Catalog、Secrets Gradle Plugin |

## 项目结构

```text
├── gradlew / gradle/                       # Gradle 9.3.1 Wrapper 与 Version Catalog
├── design/immersive-v2/icon/               # 画报版应用图标设计源文件与渲染脚本
├── promo_video/                            # 9:16 宣传视频、预览图与生成脚本
├── tools/ci/                               # 模拟器巡检、Maven 镜像与专项验证脚本
└── app/src/main/java/com/example/
    ├── FlipYearApplication.kt              # Application：Coil ImageLoader、后台索引调度
    ├── MainActivity.kt                     # 单 Activity、Edge-to-edge、权限与首帧偏好
    ├── data/
    │   ├── LocalMediaScanner.kt            # MediaStore 扫描、媒体探测、GPS/地理编码回填
    │   ├── PhotoRepository.kt              # 统一媒体仓库与批处理入口
    │   ├── FlipYearDatabase.kt             # Room v23 与迁移
    │   ├── FlipYearDao.kt                  # 查询/事务 DAO
    │   ├── PhotoEntities.kt                # 媒体、连拍、封面、清理会话、相似组等实体
    │   ├── BatchMediaEditor.kt             # 压缩、EXIF 定位写入、同日定位推断
    │   ├── CompressionRecovery.kt          # 压缩中断恢复与所有权核验
    │   ├── MediaOperationJournal.kt        # 跨文件/Room 操作日志
    │   ├── YearbookCollageExporter.kt      # 1400×2000 封面拼图导出
    │   ├── modeldist/                      # 模型按需下载、断点续传与 SHA-256 校验
    │   ├── privatevault/                   # 私密影集加密、存储、验证与还原
    │   ├── smarttag/                       # CN-CLIP、内容标签、画质分析、增量索引
    │   ├── subjectcluster/                 # 人物/宠物检测、聚类与 embedding 加密
    │   └── textindex/                      # ML Kit OCR 与图中文字索引/搜索
    ├── sensor/                             # 摇一摇与触觉反馈
    ├── work/LibraryIndexingWorker.kt       # 六阶段可恢复后台索引
    ├── widget/                             # 那年今日桌面小组件
    └── ui/
        ├── FlipYearApp.kt                  # NavHost、顶层导航、全局灯箱、权限和任务编排
        ├── FlipYearViewModel.kt            # 全局状态、媒体操作、AI 索引与批处理调度
        ├── SemanticSearchIndex.kt          # 语义向量缓存、分页评分与取消令牌
        ├── MemoryContinuity.kt             # 跨年鉴/画廊/足迹/整理的记忆上下文
        ├── YearbookCoverCurator.kt         # 年度封面智能策展
        ├── domain/                         # 线性派生、相似分组、珍藏推荐、足迹整理范围
        ├── screens/
        │   ├── BookshelfScreen.kt          # 年鉴首屏与封面工坊入口
        │   ├── issue/                      # 年鉴封面、本期目录、月特写与 editorial kit
        │   ├── GalleryScreen.kt            # 印样画廊、搜索、筛选、批处理与珍藏视图
        │   ├── gallery/                    # 相似对比、批量移动、暗房工具等子模块
        │   ├── ArcCleanerScreen.kt         # 审稿台清理流
        │   ├── cleaner/                    # 卡片手势、连拍对比、完成页与原地查看
        │   ├── EditorialPhotoReader.kt     # 图注链接、照片阅读器与相似组入口
        │   ├── MemoryReviewScreen.kt       # 轻量/年度回顾
        │   ├── FootprintMapScreen.kt       # 山河图足迹
        │   ├── PrivateAlbumScreen.kt       # 加密私密影集
        │   └── TrashVaultScreen.kt         # 最近移出
        ├── components/                     # Deco 图标/纸面/印章、地图、瀑布流、灯箱、设置抽屉等
        └── theme/                          # 双主题、字体、动效 token 与用户偏好
```

路由中的 `flipbook`、`arc_cleaner`、`trash_vault` 是为兼容内部实现与测试保留的历史命名；当前用户面文案分别是「本期目录/月特写」「审稿台」「最近移出」。

## 构建与运行

### 环境要求

- JDK 21（源码/字节码目标为 Java 11；Robolectric 测试也需要 JDK 21）
- Android SDK：`compileSdk 36`，minor API level 1
- Gradle 9.3.1（仓库已内置 `./gradlew` 和 wrapper jar）

### 首次配置

```bash
# 1. 指向本机 Android SDK
printf 'sdk.dir=/path/to/Android/Sdk\n' > local.properties

# 2. 生成本地 debug keystore（已被 .gitignore 排除；CI 也会自动生成）
keytool -genkeypair \
  -keystore debug.keystore \
  -alias androiddebugkey \
  -storepass android -keypass android \
  -keyalg RSA -keysize 2048 -validity 10950 \
  -dname "CN=Android Debug"

# 3. 可选：复制环境变量模板；当前无必填密钥
cp .env.example .env
```

### 常用命令

```bash
# 编译 Debug APK（默认单个 APK）
./gradlew :app:assembleDebug

# 编译 arm64-v8a / x86_64 / universal 分包（CI 中自动启用）
./gradlew :app:assembleDebug -PenableAbiSplits=true

# 安装到已连接设备或模拟器
./gradlew :app:installDebug

# JVM 单元测试 + Robolectric Compose UI 测试
./gradlew :app:testDebugUnitTest

# Android Lint
./gradlew :app:lintDebug

# 仪器测试（需要运行中的模拟器/真机）
./gradlew :app:connectedDebugAndroidTest
```

首次启动后可授予照片/视频权限；也可先点击「加载示例影集」在无权限状态下体验画报流程。示例媒体只用于演示，不计入真实释放空间。

### Release 签名

Release 构建从环境变量读取签名配置：

```text
KEYSTORE_PATH   # 默认 ${rootDir}/my-upload-key.jks
STORE_PASSWORD
KEY_PASSWORD    # keyAlias 固定为 upload
```

请勿提交 `debug.keystore`、Release keystore、`.env`、`local.properties` 或任何真实密钥。

## 权限说明

| 权限 | 用途 |
|---|---|
| `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` | Android 13+ 读取本地照片与视频 |
| `READ_MEDIA_VISUAL_USER_SELECTED` | Android 14+ 部分照片/视频选择性授权 |
| `READ_EXTERNAL_STORAGE`（`maxSdkVersion="32"`） | Android 12L 及以下媒体读取 |
| `WRITE_EXTERNAL_STORAGE`（`maxSdkVersion="28"`） | Android 9 及以下兼容写入 |
| `ACCESS_MEDIA_LOCATION` | 读取未脱敏 EXIF GPS，用于足迹、同日定位推断与地点搜索 |
| `INTERNET` / `ACCESS_NETWORK_STATE` | 加载地图瓦片、按需下载 AI 模型文件 |
| `VIBRATE` | 审稿台、印章、撤销与手势触觉反馈 |

写入 EXIF、批量压缩生成文件、还原私密媒体或永久删除系统媒体时，遵循 Android 分区存储规范，通过 `MediaStore.createWriteRequest` / `createDeleteRequest` 等系统弹窗请求单次确认。

## 测试与 CI

- `app/src/test/java/com/example/`：67 个 Kotlin 测试文件、约 374 个 `@Test`，覆盖 editorial 年鉴、排序、清理会话持久化、撤销、封面拼图、相似分组、语义搜索、OCR、私密加密、压缩恢复、地图几何、轻量回顾、主题/大字体与 Room 派生逻辑。
- `app/src/androidTest/java/com/example/`：12 个设备测试文件，覆盖 MediaStore 身份、压缩恢复、私密影集、视频灯箱、地图元数据、月清理、审稿台动作和完整 editorial 模拟器走查。
- 主 CI：[android-ci.yml](.github/workflows/android-ci.yml) 在 `main`、PR 和功能分支上运行硬编码字符串检查、单元/Robolectric 测试、Lint 与 Debug 构建。
- 额外模拟器巡检脚本位于 `tools/ci/`；其中部分 GitHub workflow 仍保留历史分支触发条件，editorial tour 支持手动 dispatch，其余主要按原有分支/PR 场景或本地脚本运行。

本地提交前建议至少执行：

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

## 宣传视频生成

`promo_video/build_promo.py` 使用仓库内字体、示例照片、应用图标和 Deco 色板，以 ImageMagick + FFmpeg 生成 1080×1920、60fps 的五幕宣传视频，并用 `build_audio.py` 合成氛围音乐与触感音效。

```bash
# 需要 Python 3、ImageMagick（convert）和 FFmpeg；在仓库根目录运行
python3 promo_video/build_promo.py

# 复用已生成视觉资产/音频，只重渲染部分幕
python3 promo_video/build_promo.py --skip-assets --skip-audio --acts 2,3
```

输出：`promo_video/SwipePP_Promo_9x16.mp4` 与 `promo_video/SwipePP_Promo_Preview.png`。

## 相关文档

- [画报版整改与验收](docs/editorial-design-remediation.md)
- [稳定化整改实施计划](docs/engineering/DECO_STABILIZATION_PLAN.md)
- [稳定化执行记录](docs/engineering/DECO_STABILIZATION_EXECUTION.md)
- [Deco UI 整改说明](docs/engineering/DECO_UI_REMEDIATION.md)
- [足迹流程验证](docs/validation/footprint-flow.md)
- [月清理锚点验证](docs/validation/calendar-month-anchor.md)

## 贡献与反馈

- 欢迎通过 Issue 反馈问题或建议，也欢迎 PR。
- 请沿用现有 Kotlin + Jetpack Compose、单 Activity + MVVM、Room schema 导出与测试先行风格。
- UI 文案优先使用「年鉴 / 画廊 / 审稿台 / 山河图 / 留下 / 珍藏 / 移出 / 最近移出」这一套当前术语；不要重新引入旧版「月历 / 弧形清理 / 回收站」作为用户面名称。
- 修改媒体删除、压缩、私密影集或定位写入逻辑时，必须同时考虑 MediaStore 授权失败、进程中断、部分授权和恢复路径。

## License

本项目以 [MIT License](LICENSE) 开源。

## 备注

- `google-services` 插件以 `MissingGoogleServicesStrategy.WARN` 容错模式启用：未放置 `google-services.json` 也可直接编译运行；Firebase / Google Maps 相关依赖在 `app/build.gradle.kts` 中默认处于注释预留状态。
- `.env` 由 Secrets Gradle Plugin 注入 `BuildConfig`，已加入 `.gitignore`。
- `.hallmark/flipyear-deco-debug.apk` 为历史画报版预构建调试包归档，不代表当前 main 的最新实现。
