# Changelog

本项目在 `0.x` 期间遵循“minor 可包含破坏性变更、patch 不破坏”的原则。  
公开 API 的旧/新对照与迁移片段见 [`docs/api-changes/`](docs/api-changes/README.md)。

## [0.2.4] - 2026-12-15

### Fixed

- **带 `returncode` 的命令现在能收到服务器的裁决**。tsclientlib 把这类应答转成 `StreamItem::MessageResult`，不再作为 `InMessage::CommandError` 的 `MessageEvent` 出现；`process_stream_item` 此前没有这一分支，裁决被整体丢弃。受影响的是所有用 `send_with_result` 发出的命令：
  - `set_nickname` / `set_away` 被拒绝时不再停留在被拒的值上，名册回退并发出 `CommandError`（0.2.3 文档承诺的行为，此前并未生效）；触发 524（flooding）时同样上报。
  - `ftgetfilelist` 被拒绝时该请求从待定表移除，同一目录可以再次请求（此前待定项永不清除，之后一直返回 `InvalidArgument("file list request already in flight")`），并上报 `CommandError`；空目录（1281）仍只发空的 `FileListReceived`，不额外报错。
  - `permoverview` 失败时发 `ChannelPermissionsUpdated`（权限未知）并上报；上传后的 `ftgetfileinfo` 校验失败按原设计发 `FileUploaded`（2568）或 `FileTransferFailed`。

### Added

- `Event::CommandError` 增加 `return_code: Option<u16>`：被拒命令发出时带的 return code，命令不带则为 `None`。Java 的 `command_error` 事件与 Python 的 `command_error` 字典在命令带 return code 时多一个 `return_code` 键。聊天消息、移动频道、静音这些命令不带 return code，据此可以把「自己状态的修改 / 列目录 / 权限查询被拒」与「聊天消息被拒」区分开。

### Changed

- 自己的昵称 / 离开状态：同类的未决修改不再互相取代，各自等待裁决；回退目标改为「服务器当前持有的值」（登录时的值，或本连接内最后一次被接受的修改）。连续两次被拒时回到服务器真正保留的名字；先接受后拒绝时回到被接受的那一个；被更新修改取代的旧修改被拒时不动名册，只上报错误。
- 经 `MessageResult` 得到的 `CommandError.message` 是 `TsError` 的名称（tsclientlib 的应答里没有服务器原文），嵌入方应按 `error_id` 提示。

### Notes

- 没有方法签名变更，没有新增 JNI 符号；Rust 侧 `Event::CommandError` 多了一个字段，逐字段解构或构造它的代码要补上。
- 迁移说明见 [`docs/api-changes/v0.2.4.md`](docs/api-changes/v0.2.4.md)。

## [0.2.3] - 2026-12-14

### Added

- `Client::set_away(away, message)`：离开状态（`clientupdate client_away`，可带 `client_away_message`）。只影响状态显示，语音与文字照常。Java `Client.setAway(boolean, String)`。
- `Client::set_nickname(nickname)`：只在本次连接内有效的临时昵称（`clientupdate client_nickname`），不动身份文件。Java `Client.setNickname(String)`。
- `Client::set_whisper_groups(groups)` / `whisper_groups()`：密语的目标服务器组（上限 10），与客户端/频道目标叠加。一帧之内显式目标共用一个 `C2SWhisper` 包，每个服务器组再各发一个 `C2SWhisperNew` 包。Java `Client.setWhisperGroups(long[])`，新增 JNI 符号 `nativeSetWhisperGroups`；`nativeSetWhisperTargets` 保持两参不变。
- `Client::request_server_group_list()` / `request_channel_group_list()` 与 `list_server_groups()` / `list_channel_groups()`，返回 `GroupSummary { id, name, icon_id }`。Java `getServerGroups()` / `getChannelGroups()` 与新类 `ServerGroup`、`ChannelGroup`。

### Changed

- **名册里自己那一行以本地为准**：`users()` 中自己的昵称与离开状态覆盖为最近一次 `clientupdate` 的值（此前只有输入静音这样做），因为服务器不把 `clientupdate` 回显给发送者。回到在线时离开消息一并清空。
- **被拒的修改自动回退**：`set_nickname` / `set_away` 带 `returncode` 发送；服务器拒绝时（例如昵称重名）名册回到之前的值并递增视图版本，`CommandError` 事件照常发出。已被更新的同类修改取代的旧修改，其迟到的错误不触发回退。
- **重连恢复更完整**：重连后重发临时昵称与离开状态、重新请求组列表；密语目标（含组）全部清空，由嵌入方在 `Reconnected` 后重新下发。
- 连接建立后额外请求 `servergrouplist` 与 `channelgrouplist`，用于给名册里的组 id 配名字。

### Notes

- 迁移说明见 [`docs/api-changes/v0.2.3.md`](docs/api-changes/v0.2.3.md)。
- 未改动 `tslib-ffi`、`tslib-python`。

## [0.2.2] - 2026-11-16

### Fixed

- **未建模属性变化不再被丢弃**：`handle_property_changed` / `handle_property_removed` 的兜底分支现在会标记视图变脏。频道父级与排序（频道树结构）、频道图标、密码标志，以及服务器在线人数与运行时长等属性此前不产生事件也不触发失效，在视图失效改为显式打标后这些变化不会再传到嵌入方。
- `Client::users()` 的文档补充说明：快照中的 `User::is_talking` 是构建快照那一刻的值，不是实时状态；需要实时说话状态应消费 `TalkStatusStart` / `TalkStatusStop`。

## [0.2.1] - 2026-11-16

### Added

- `Client::view_revision()`：只读的视图版本号，供嵌入方在轮询名册前短路（避免无变化时重新序列化全部用户/频道）。Java `Client.getViewRevision()`。
- `NoiseSuppressionLevel`（`Low`/`Moderate`/`High`/`VeryHigh`）与 `Aec3EchoEngine::with_noise_suppression`；`Aec3EchoEngine::new` 行为不变（HIGH）。
- Java `OpusDecoder`：仅解码器的句柄，接收侧每个远端说话者一个，不再顺带分配闲置编码器。新增 JNI 符号 `nativeCreate/nativeDestroy/nativeDecode/nativeDecodePlc`。
- Java `EchoCanceller(sampleRate, frameSamples, tailSamples, nsLevel)` 重载与 JNI `nativeCreateWithNoiseSuppression`；三参构造器行为不变。

### Changed

- **视图失效粒度收窄**：`ViewChanged` / `ViewReady` 的 revision 现在只在用户、频道或服务器信息真正变化时递增。此前 pump 内产生任意事件（聊天消息、poke、文件传输进度、talk 状态翻转）都会让 revision +1，导致下游把整份名册通过绑定层重新序列化一次——talk 翻转以音频速率发生，是其中代价最高的一项。
- `Aec3EchoEngine::reset()` 重建时沿用创建时选择的噪声抑制档位，不再固定回 HIGH。

### Notes

- `User::is_talking` 仍会写入快照，但不再单独触发视图失效；需要实时说话状态的嵌入方应消费 `TalkStatusStart` / `TalkStatusStop`，不要依赖快照里该字段的时效性。
- C wrapper 新增 `tslib_aec3_create_with_config(sample_rate, ns_level)`；`tslib_aec3_create` 保留且等价于 `ns_level = 2`（HIGH）。
- 未改动 `tslib-python`、`tslib-ffi`。
- 迁移说明见 [`docs/api-changes/v0.2.1.md`](docs/api-changes/v0.2.1.md)。

## [0.2.0] - 未发布

### Added

- `FileTransferConfig`（默认 64 MiB 内存上限、30 s 空闲超时、64 KiB 分块）及 `Client::set_file_transfer_config` / `Client::file_transfer_config`。
- `FileTransferConfig::unlimited()`，用于显式关闭内存上限与空闲超时。
- `Error::InvalidArgument`，用于调用方参数校验失败。
- `Error::FileTransferCorrupted`，用于上传后服务器落盘大小与本地不一致。
- `AudioError::UnsupportedCodec`，用于非 Opus 频道。
- Java `Client.moveToChannel(long, String)` 重载，支持频道密码。
- `Client` 新增 `download_file_with_password`、`upload_file_with_password`、`list_files_with_password`、`delete_file_with_password`、`rename_file_with_password`、`create_directory_with_password`。
- `Event::Reconnected`，用于区分首次连接与重连恢复。
- FFI 新增 `tslib_client_wait_connected`、`tslib_client_pump`、文本/状态回调注册。
- Java `Client` 新增 `waitEvents/sendPoke/getNetworkStats/updateServerVariables/setWhisperTargets/setAudioSink` 与 `AudioSink` 接口。
- Java `Identity` 新增 `exportTeamSpeakIni`；`OpusCodec` 新增 `decodePlc/setBitrate/setFec/setExpectedPacketLoss`。
- 新增 Java `EchoCanceller`（AEC3）。
- `DecoderPoolConfig`（默认 5 分钟空闲淘汰、最多 512 个解码器）及 `AudioConfig.decoder_pool`。
- `AudioManager::handle_event` / `handle_events`，把 `UserLeft` 映射为解码器与混音缓冲清理。
- `AudioManager::evict_idle_decoders`、`AudioManager::decoder_count`，用于主动回收与诊断。
- `SampleBufferPool` 与 `CaptureDevice::start_with_pool`，在采集回调与编码任务之间复用 PCM 帧缓冲。
- `ChatHistory::add_server_message` / `add_channel_message` / `add_private_message`（Rust 与 Python 同步）。
- Python 事件字典补齐 `audio_received.data`、`file_downloaded.data`、`file_list_received.files`。
- Python `Client.server_info()` 改为读取实时状态，不再返回上次同步的缓存。
- `MaxClientsKind`（`Unlimited`/`Inherited`/`Limited`/`Unknown`）与 `Channel.max_clients_kind`、`max_family_clients_kind`。
- `ChannelTree::effective_max_clients` / `is_full`，沿父链解析 `Inherited` 上限。
- `ChannelManager::joinable_channels_for_users` / `joinable_channels_with_occupancy`，按人数排除满员频道。
- `PermissionHints { bits, known }` 与 `Channel.permission_hints_known`；Java `Channel.permissionHintsKnown`，Python `Channel.permission_hints(_known)`。
- `Event::ChannelPermissionsUpdated` 新增 `known` 字段。
- `AudioStats` / `CaptureStats` / `PlaybackStats` 与 `AudioManager::stats`、`CaptureDevice::stats`、`PlaybackDevice::stats`（采集丢帧、回调争用、播放静音块、解码/PLC 次数、解码器数量）。
- `Client::users_snapshot` / `channels_snapshot`，事件泵之间重复读取共享同一份 `Arc` 快照；旧 `users()`/`channels()` 保持返回 `Vec`。
- `Event::AudioReceived` 新增 `seq`，下游可检测丢帧；Java/Python 事件字典同步暴露 `seq`。
- `JitterBuffer` / `JitterOutput` / `JitterStats` 与 `JitterBufferConfig`（固定 60 ms、20 ms 帧、最多 3 帧 PLC）。
- `AudioManager::process_incoming_with_seq` 与 `pump_jitter`：按序号缓冲、迟到丢弃、gap 触发 PLC；旧 `process_incoming` 保持直通。
- `ClientConfig.version`（`ClientVersion`）、`initial_input_muted`（默认 `true`）、`reconnect_watchdog`（默认 30 s）。
- `Event::TextMessage.target_id`：频道消息为频道 id，私聊为目标 client id。
- `User.created_at` / `last_connected_at`（unix 秒，服务器提供时）。
- `Event::ConnectionStalled`：临时断线超过 watchdog 时发一次，不改变重连状态。
- `ChannelManager::joinable_channels` 标记 `#[deprecated]`，推荐按人数过滤的新方法。
- `ActorHandle` / `ActorEventStream`：客户端在专用线程运行，命令带超时返回结果，事件按消费者分发；控制事件不丢，语音事件 drop-oldest 并计数。
- `Event::Notification { command }`：未专门映射的协议消息不再静默丢弃。
- FFI 新增 `tslib_actor_*`（连接、pump、命令结果、状态、语音丢弃计数）。
- Java 新增 `ActorClient`（命令结果 + `pumpEvents`），旧 `Client` 保持兼容。
- Python `Client` 改为 actor 后端：构造函数完成连接，`process_events` 非阻塞，新增 `wait_events`。
- `Client::download_file_to_path(_with_password)` / `upload_file_from_path(_with_password)`：路径式流式传输，支持 offset/resume。
- `Client::get_file_info`、`list_file_transfers`、`stop_file_transfer` 公开 `ftgetfileinfo`/`ftlist`/`ftstop`。
- 新事件 `FileDownloadedToPath`、`FileInfoReceived`、`FileTransfersListed`、`FileTransferStopped`。
- `LinearResampler` / `map_channels`，采集与播放按设备实际采样率/声道重采样。
- 设备格式协商：优先 48 kHz/目标声道，否则选择最接近的 f32 配置并重采样；错误包含支持格式。
- `EchoCancellation` 枚举（Disabled/Speex/Aec3）、`AudioManager::set_echo_engine`，播放输出作为 AEC far-end 参考。
- AGC/NS 接线：高通的噪声抑制与平滑 AGC 在采集帧上生效。
- `AudioManager::restart_capture/restart_playback`，供 Android 路由切换使用。
- `PlaybackStats.underruns`（mixer 空缓冲次数）与 `AudioStats` 汇总。
- `Client::pump_stats`（事件泵次数/事件数/耗时/最大耗时）与 `PumpStats`。
- `ActorEventStream::pending_control_events` / `pending_voice_events`，用于队列深度观测。
- 基准：`benches/tree.rs`、`benches/jitter.rs`、`benches/allocations.rs`；`docs/perf-baseline.md`。
- CI 新增 `cargo-semver-checks` API 兼容性检查（`.github/workflows/api.yml`）。
- 类型化 ID（`ClientId`/`ChannelId`/`DatabaseId`/`ServerGroupId`/`ChannelGroupId`/`PermissionId`/`IconId`）。
- 管理命令封装：踢人/封禁/建删频道/编辑频道/组成员/频道与客户端权限。
- `FieldUpdate` 与 `send_field_updates`，用于类型化 raw 字段更新。
- `Client::crc32`/`icon_id_for` 图标 id 推导。
- `Client::send_raw_command`、`send_audio_to_group`（TS6 NEWPROTOCOL 组 whisper）。
- `ServerView` + `view()`/`view_revision()` 与 `ViewReady`/`ViewChanged` 事件。
- `ClientDiagnostics`/`diagnostics()`。
- 头像/图标辅助：`upload_avatar`/`download_avatar`/`set_avatar_hash`/`icon_path`/`upload_icon`/`download_icon`。
- `Identity::unique_id_sha256`、`MAX_UID_LEN`/`uid_fits_limit`。
- 新 crate `tslib-serverquery`（TCP ServerQuery 登录/命令/退出）。
- `docs/packaging.md`、`docs/protocol-behavior.md`、`docs/streams-feasibility.md`、`fuzz/` 骨架。

### Changed

- `Channel.order` 由 `i32` 改为 `u64`，语义明确为“前驱频道 id”；Java `Channel.order` 同步为 `long`，Python 暴露为 `u64`。
- `Event::AudioReceived.data` 由 `Vec<u8>` 改为 `Arc<[u8]>`，广播订阅者与返回事件共享同一份音频负载。
- 上传完成事件改为在 `ftgetfileinfo` 校验服务器落盘大小后发出；无浏览权限（2568）记录 warning 后视为成功。
- 频道树按 `channel_order` 前驱链还原兄弟顺序，不再按数值排序；环/缺失前驱按 id 回退。
- `ChannelTree::add_channel` 每次重建结构，重复/乱序插入不再产生重复节点。
- 文件传输改为按 chunk 读写、每个 chunk 重置 idle timeout，移除 5 s/10 s 总超时。
- `wait_connected` 不再丢弃握手期间的非 `BookEvents`，改为缓存到下一次事件泵。
- `disconnect()` 后所有发送 API 统一返回 `NotConnected`。
- `send_audio` 与 `set_whisper_targets` 增加帧大小/目标数量校验。
- `ClientConfig.channel_password`、`hardware_id`、`connect_timeout` 已接线并生效。
- `Connected` 只在状态同步后发送一次，不再重复。
- Bot 每轮驱动 `wait_events`；owner-only 使用发送者 UID；插件命令在加载时注册；`BotConfig` 的密码/频道参数传入客户端。
- `AudioManager` 仅对 Opus Voice/Music（4/5）解码，其他 codec 返回 `UnsupportedCodec`。
- `AudioManager` 按用户维护解码器时间戳：空闲超时自动淘汰，数量超限淘汰最久未用；`process_incoming` 创建解码器失败返回错误而不是 panic。
- 文件列表/权限查询按 `return_code` 关联，支持并发；同一频道/路径重复请求返回 `InvalidArgument`。
- `move_to_channel` 不再发送后立即写 `channel_id`，只在服务器确认后更新。
- 重连后重订阅频道、同步状态、恢复静音，并清空失效的 whisper 目标。
- `User.country/description/idle_time/connected_time` 映射依赖层已有字段。
- `ServerInfo.uid` 按服务器版本计算 SHA-1/SHA-256，banner 字段同步映射。
- 用户离开按 reason 区分为频道踢出、服务器踢出、封禁；自己移动频道发 `ChannelJoined`。
- 文件权限缺失不再默认允许；权限查询失败只保留 join hint。
- `User.is_talking` 随音频与 TalkStatus 维护。
- 逐事件/逐文件/权限计算日志从 info 降到 debug，降低热路径开销。
- 说话超时改为有序截止时间检查：无人说话时零扫描，有更新时为 O(log n)。
- 采集回调不再创建中间 `Vec`，帧缓冲从池中复用；播放与混音的 PCM 临时缓冲跨回调复用，稳态回调不再逐帧分配。
- 采集/播放回调改用 `try_lock`：拿不到锁时丢弃本次采集或输出静音，实时线程不再等待网络/解码线程。
- `Channel::is_full` 优先使用结构化上限；`max_clients` 保留原有 `-1` 语义。
- 权限查询失败不再回退 `JOIN` 提示，改为 `known=false`、`bits=0`，调用方可区分“未知”和“拒绝”。
- `Client::users()` / `channels()` 改为返回 `Arc<[User]>` / `Arc<[Channel]>`，事件泵/状态变更后重建；`users_snapshot` / `channels_snapshot` 作为弃用别名。
- 初始输入静音改为由 `ClientConfig.initial_input_muted` 控制，默认仍为 `true`。
- `auto_reconnect` / `reconnect_delay` / `max_reconnect_attempts` 标记 `#[deprecated]`（重连策略由依赖层负责）。
- `AudioConfig.echo_cancellation` 由 `bool` 改为 `EchoCancellation` 枚举；`playback_buffer_ms` 默认 60 → 40。
- `AudioManager::process_incoming` 复用每用户 PCM 缓冲，减少逐包分配。
- `ChannelTree::remove_channel` 删除整棵子树（与服务器行为一致）；新增 `remove_subtree` 返回全部被删频道。
- `ChannelTree::update_channel` 统一重建结构，拒绝把频道挂到自己的后代下；`path_to`/`print_tree` 遇环终止。

### Fixed

- 文件下载超过 10 MiB 时被静默截断且仍报成功；现在超限返回明确的 `FileTransferFailed`。
- 上传 resume offset 超过数据长度时可能静默截断；现在返回 `FileTransferFailed`。
- 握手期间到达的文本/音频事件被丢弃。
- 频道 id 大于 `i32::MAX` 时 `Channel.order` 溢出。
- 断开后仍可能把命令交给残留连接。
- `Connected` 事件重复发送（第一次 server_name 为空）。
- Bot 不驱动事件流导致收不到消息；owner-only 永远失败；插件命令未注册。
- 非 Opus 频道被喂给 Opus 解码器产生噪声。
- Java `nativeMoveToChannel` 参数个数与 Rust 导出不一致，调用会 `UnsatisfiedLinkError`。
- FFI 没有 runtime/事件泵，连接无法被驱动。
- 文件列表/权限查询并发时互相覆盖。
- 重连后订阅、静音和本地状态丢失。
- 长时间多用户会话中，已离开或长期静默用户的 Opus 解码器常驻内存。

### Security

- BBCode HTML 渲染对标签外文本和属性做 HTML 转义，拒绝 `javascript:`/`data:` 等显式 scheme，非法颜色/字号降级为纯文本。
- 修复 `<script>`、`javascript:` 链接、`data:` 图片等 XSS 向量。
- `ClientConfig`、`ClientConfigBuilder` 的 `Debug` 不再输出服务器密码/频道密码，改为 `<redacted>`。
- JNI `FileListReceived.files` 改用 `serde_json` 序列化，文件名中的引号、反斜杠、控制字符不再破坏 JSON。
- JNI 发布构建日志级别固定为 `Info`（debug 构建为 `Trace`）；Rust 侧不再在日志中输出消息正文，只记录长度。

### Migration

- 完整迁移说明：[`docs/api-changes/v0.2.0.md`](docs/api-changes/v0.2.0.md)
- 破坏性项：`Channel.order` 类型、Java/Python 绑定字段类型、`Error` 新增变体、文件超限/超时行为。
