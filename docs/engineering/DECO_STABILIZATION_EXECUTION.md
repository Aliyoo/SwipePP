# Deco 稳定化实施记录

基准：feat/deco-album-ui@c062deb6703502ee306de187986711beb1edc334
整改分支：fix/deco-stabilization

状态说明：IMPLEMENTED 表示已提交静态代码；PARTIAL 表示已实施部分子任务；TODO 表示未实施；VERIFIED 必须有成功测试及适用设备验证证据。本记录不将任何未执行测试标为通过。

| 任务 | 状态 | 关键证据与剩余工作 |
|---|---|---|
| SAFE-01 | PARTIAL | 61747f7、0cdfdbc：查询失败、权限变化、配对视频存在性保护；待分类型扫描快照、取消故障注入及多卷验证 |
| SAFE-02 | IMPLEMENTED | 10a6a86、80001fe、00969bc：发布校验、有效 URI、EXIF 写失败处理、复制字节校验；待设备测试 |
| SAFE-03 | PARTIAL | 62384ec、aa3f4ba、17b2991、00969bc、3173ecf、ab8578e、6f078ac：Room v15 压缩日志、原子提交、非破坏性中断检测；待恢复界面、幂等重试/清理副本、其他媒体操作接入、进程杀死验证 |
| SAFE-04 | PARTIAL | c334319、8c14215、480aec3、bf1c68f：回收站/释放确认/压缩统计事务、当前状态复核；待系统回调持久化、物理文件状态核验及全路径并发验证 |
| SAFE-05 | PARTIAL | 75fe97d、ac8800c、b11f424：双向唯一配对、弱匹配拒绝、暂时阻断启发式配对媒体的永久清理；待真实标识认证和解除配对入口 |
| SAFE-06 | PARTIAL | 91ea39f、28bb5b5、aa3f4ba、6f553ce：Room schema 导出、14→15 迁移、CI schema 归档；待生成并提交历史 schema、升级测试 |
| SAFE-07 | PARTIAL | af0a210、ac8800c：旧版无效 URI 与系统授权失败保护；待 EXIF/移动逐项结果及取消治理 |
| SAFE-08 | TODO | 多卷与媒体 ID 复用、示例数据隔离 |
| AI-01 | PARTIAL | 6a4c58b、284d627：失败保持待重试、游标遍历；待永久/暂时失败分类和跨进程重试调度 |
| AI-02 | IMPLEMENTED | 6a4c58b、6cc2c08：以持久化为依据、失败停止和取消传播；待故障注入 |
| AI-03 | IMPLEMENTED | 1ee9f8a、0a86279、d976061：SessionOptions 释放、模型 SHA-256、独立模型文件锁；待真机初始化性能及模型清单治理 |
| AI-04/05 | TODO | 持久化调度、版本治理、清除/重建索引 |
| AI-06 | PARTIAL | 98efe33、15bd4b6：可见性过滤及缓存失效竞态防护；待分块向量查询、Top-K 和真实 benchmark |
| ARCH-01/02/03 | TODO | 业务域协调器、Undo 与 ViewModel 拆分 |
| PERF-01/02/03/04 | TODO | 增量扫描、真实帧时间、内存预算及大图库测试；已有索引游标和压缩取消检查为局部改进 |
| UX-01/02/03/04/05 | TODO | 设计系统、手势、无障碍、隐私中心、信息架构 |
| ENG-01 | IMPLEMENTED | 1306f81、6f553ce：分支 CI、Wrapper、lint/test/assemble、报告和 schema；CI 实际状态待核实 |
| ENG-02 | PARTIAL | a9a522b、ac2a224、639e519、730597d：新增 8 个回归测试方法，未执行；设备与故障注入测试待完成 |
| ENG-03/04/05 | TODO | 模型和 APK 分发治理、授权与 SBOM、正式版本发布策略 |
| ENG-06 | PARTIAL | e7ecd5d：README 同步 v15、安全行为及 CI；架构文档仍需完善 |
| ENG-07 | TODO | main 独有提交审查及合并治理 |

## 压缩操作安全协议

1. CREATED：先提交唯一操作 ID、原始媒体 ID/URI 与目标文件名，再调用 MediaStore。
2. TARGET_CREATED：保存 MediaStore 返回的目标 URI。
3. FILE_VERIFIED：成功写入、发布并读取副本计算 SHA-256，与临时压缩文件一致。
4. COMPLETED：在同一 Room 事务中校验来源与目标、登记副本、原图暂存、统计、日志完成。
5. FAILED：仅本次新建副本的删除返回成功时记录失败；不触碰原图。
6. NEEDS_RECONCILIATION：不确定状态或进程中断时保留日志、提示用户，不自动删除或暂存原始媒体。

安全边界：日志仅已接入压缩。当前恢复是非破坏性检测与保留证据，不是完整的自动续传或补偿。系统授权回调、多卷 ID 复用、相册提供者特殊行为仍需设备验证。动态照片永久清理限制是临时安全措施。

## 验证记录

- 已通过 GitHub 读取并核对分支差异及关键修改源码。
- 当前执行环境存在 JDK 21，但没有 Android SDK/Gradle 构建环境，未执行编译、lint、单元或仪器测试。
- GitHub combined status 接口对 15bd4b6 返回空状态列表，不能由此判断 push workflow 已运行或通过。
- 新增测试：重复清理回调、重复释放确认、索引游标与不可见媒体过滤、配对歧义与空相册、压缩冲突回滚、压缩记账、日志原子完成、中断日志保护。
- 发布门禁 Gate A–D 均未验收通过。未合并、未发布。

## 下一批实施优先级

先在真实 Android 构建环境完成编译与测试，修复验证问题；随后补齐 v14→v15 迁移验证、媒体授权与进程中断故障注入、日志恢复界面及回调持久化，再进入分域架构、性能、隐私和发布治理。历史版本 schema 不能以推测生成的文件替代真实编译产物。

## 第三轮实施记录 · 系统状态核验、恢复界面与分域治理

本轮建立草稿 PR #30（fix/deco-stabilization → feat/deco-album-ui），用于持续审查和 CI 验证。不是发布申请，不自动合并。

| 任务 | 新增证据与状态 |
|---|---|
| SAFE-03 | PARTIAL：43abd8c、6f81623、4cf1661、3669b21、7b6d10b、520c7b7：恢复记录流、人工查看原图/副本、ACKNOWLEDGED 状态和回收站入口；关闭记录不改动媒体。尚缺自动续传、安全补偿和其他媒体操作日志。 |
| SAFE-04/07 | PARTIAL：d35282d、0fc40a6、d45b0f4、276e6bf：使用 QUERY_ARG_MATCH_TRASHED/IS_TRASHED 与 pending 状态核验授权结果；仅确认的目标推进回收状态；保存授权目标 ID。尚缺真实设备、跨进程授权与外部存储卷验证。 |
| SAFE-02 | IMPLEMENTED：09556ad、4a6d6a2、798571d：压缩副本不继承回收/索引状态，来源变化时拒绝提交。待完整构建和真机测试。 |
| AI-01/02 | PARTIAL/IMPLEMENTED：aa1af8a、e1a5c5a、05f5f96、7a2eac3：媒体身份乐观校验、提交计数、异常向量拒绝、取消传播；持久化失败重试及退避未完成。 |
| AI-05 | PARTIAL：974ddb1：索引版本 5→6，重新处理旧版可能误判完成的照片；元数据变化重置标签版本，清理孤立向量；尚缺用户清除/重建开关及独立模型版本治理。 |
| AI-06 | PARTIAL：6357d2a：按版本/可见性以每页 512 行加载；仍缓存全库，未完成 ANN/Top-K 或真实 benchmark。 |
| ARCH-01 | PARTIAL：ccab616、df0a2bf：MediaMutationCoordinator 抽离压缩及恢复；扫描和压缩共享互斥边界；其他媒体写操作、ViewModel 分域待实施。 |
| ENG-02 | PARTIAL：2d1ee1d：新增 4 个回归测试方法（恢复确认幂等、媒体变更拒绝索引、分页及孤立向量、系统状态未确认不推进），累计 12 个新增测试方法。尚未确认 Android 测试结果。 |

### 验证证据

- PR #30 已真实创建；初次 PR CI run 46652462311 进入 JVM/Robolectric 测试步骤后因并发取消机制被取消；lint 和 assemble 被跳过。
- 截至 798571d，PR CI run 46654080962 状态 in_progress，不能视为通过。
- 使用本地 SQLite 在简化 v14 测试表上执行与 MIGRATION_14_15 一致的建表 SQL，验证 10 列、原媒体行保留、ACKNOWLEDGED 条件更新的重复调用行为：通过。此为 SQL 冒烟检查，不是完整历史 Room schema 迁移或 Android 测试。
- 本地仍无 Android SDK/Gradle，直接 Git 克隆网络不可用。完整构建、Robolectric、lint、真机和迁移验证均未确认。

### 关键剩余风险

- 系统回收站缺失判断受媒体权限、提供者实现、存储卷及 ID 复用影响；没有可靠证据时应保留记录。真正的物理空间释放仍需验证。
- 恢复界面只提供人工复核及保留文件后的记录关闭；不会自动清理或重新提交副本。
- 索引版本升级会产生一次后台重建负载；分块读取仅减少单次 SQL 查询规模，不是全量向量缓存内存上限。
- 大规模架构重构、隐私中心、增量扫描、WorkManager 调度、依赖及许可证治理仍未完成。Gate A–D 未验收，不发布。

