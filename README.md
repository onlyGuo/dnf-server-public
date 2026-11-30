# DNF 服务器管理平台

DNF 服务器管理平台（简称**平台**）是一个开放的 Web 后台，用于管理 DNF 游戏服务（简称**服务**）。平台既提供 GM 日常运营功能，也覆盖服务运维、登录器、客户端配置和数据库管理，让运营人员通过统一界面完成常用操作。

平台和服务是独立项目：

- [DNF 服务](https://github.com/onlyGuo/dnf)：基于 [1995chen/dnf](https://github.com/1995chen/dnf) 的服务项目，提供集成平台的一体化镜像。
- [DNFLogin 登录器](https://github.com/onlyGuo/DNFLogin)：配套的客户端登录器，读取平台提供的登录器和版本配置。
- [PVF/NPK 解析器](https://github.com/onlyGuo/dnf_parser)：平台使用的资源解析项目。

## 更新进度

### 2026-11-29 · 20261129-004824
- 修复 `PvfItemEditorModal.vue` 中 `物品组名 [item group name]` 下拉框选择后无法清除的问题（补充 `allow-clear` 及序列化空值安全处理）。
- 发布镜像 `guoshengkai/dnf:20261129-004824` 与 `guoshengkai/dnf-server:20261129-004824`（及 `latest`）。

### 2026-11-29 · 20261129-001210
- **PVF 保存/删除改为 SSE 实时流式推送 + 后台异步重启频道**：
  - `PvfController` 新增 `POST /api/v1/pvf/item/save/stream` 与 `DELETE /api/v1/pvf/item/{kind}/{id}/stream`，前端通过 `pvfSse.ts` 接收实时百分比阶段进度（编码、重打包、校验、安装、异步重启），不再依赖放大 HTTP 超时时间；`ChannelService.installPvfAndRestart` 改为后台异步重启与状态校验。
- **修复 `PvfBinaryCodec` 重打包与 `df_game_r` 的二进制兼容性**：
  - 目录树按无符号 32 位整型（`Integer.compareUnsigned`）排序，新增条目使用与 `df_game_r` `PackSet::find_const -> _hash` 一致的 DJB2 + 末尾 NUL 字节路径哈希（`pvfPathHash`），并保留原始 `stringtable.bin` 与目录路径原始字节。
- **补全消耗品属性增益与表单校验**：
  - 补齐 `STAT_CHANGE_KEY_OPTIONS`（含 `fire/water/light/dark resistance`、`all activestatus resistance`、`separate attack` 等 30+ 词条）、`stun` 异常状态、消耗品类型与移动音效，修复 `[stat change]` 百分比格式（`%`）与 `[active status recovery]` 多参数解析、HP/MP 回复默认值及 `[/custom animation]` 闭合顺序，并为 `[detail explain]` 增加 `240` 字上限提示；README 明确标注宿主机内存从 8G 起步。
- 发布镜像 `guoshengkai/dnf:20261129-001210` 与 `guoshengkai/dnf-server:20261129-001210`（及 `latest`）。

### 2026-11-28 · 20261128-215100
- 重构 `PvfItemEditorModal.vue` 整体布局并修复消耗品脚本解析：
  - 全部 6 个分页采用分区卡片（`editor-card`）与 2/3/4 列对齐网格，顶部标签栏固定可见，图标 3 列居中预览，触发特效与技能采用带中文小标题的两行卡片。
  - 修复 `PvfManager.vue` 中 `resolveItemKind` 对“道具”大类的判断及列表行宽挤压截断，修正 `[hp recovery]`/`[mp recovery]` 参数顺序（`%`/`+` 模式、数值、时长、`myself`/`party` 目标）及 `[stat change]` 两种写法解析，补充 `npc gift disallowance` 词条汉化。
- 发布镜像 `guoshengkai/dnf:20261128-215100` 与 `guoshengkai/dnf-server:20261128-215100`（及 `latest`）。

### 2026-11-28 · 20261128-212630
- 修复 `PvfItemEditorModal.vue` 中“武器动画”分页因缺少 `layout="vertical"` 导致 `Variation [0, 1]` 输入框挤压遮挡与重叠的问题，以及“基础信息”中 `冷却(ms)` 标签换行错位的问题。
- 发布镜像 `guoshengkai/dnf:20261128-212630` 与 `guoshengkai/dnf-server:20261128-212630`（及 `latest`）。

### 2026-11-28 · 20261128-211930
- 根据浏览器实测逐页优化 PVF 编辑器 UI 与交互细节：
  - 弹窗宽度改为自适应 `min(1080px, 94vw)` 并限定内容区垂直滚动，解决中等视口下右侧按钮与表单裁切的问题。
  - 修复 `PvfManager.vue` 中 `ResizeObserver` 监听非 `Element` 节点导致的控制台报错；还原说明文本中的 `\n` 换行与 `%%` 百分号显示（保存时自动转回 PVF 格式）。
  - 优化 `Variation`、装备攻防双值（`~` 分隔）、`触发特效与技能` 卡片式两行排版（数值框加宽以完整显示 `1000000` 等大数值），并补充 `skill data up`、`creation rate` 中文词条说明及 `usable job` 多值下拉、隐藏闭合标签 `+ 值` 按钮。
- 发布镜像 `guoshengkai/dnf:20261128-211930` 与 `guoshengkai/dnf-server:20261128-211930`（及 `latest`）。

### 2026-11-28 · 20261128-210450
- 修复 `PvfEditorService.parseLevelPropertySlots()` 中 `[level property]` 条目步长 Bug：实际每个占位符在 PVF 二进制中对应 `(标志位, 槽位号, 缩放系数)` **三元组**（`i += 3`），此前按二元组（`i += 2`）读取导致每隔一项漏解析及槽位与文本错位（如 `冰刃·波动剑` 槽位 `1`/`4`/`5`、`自动格挡` 槽位 `1` 等），修复后全职业技能成长与静态数据槽位均已精准对应。
- 发布镜像 `guoshengkai/dnf:20261128-210450` 与 `guoshengkai/dnf-server:20261128-210450`（及 `latest`）。

### 2026-11-28 · 20261128-205315
- 修复 `PvfEditorService.parseLevelPropertySlots()` 按行对齐导致 429 个多占位符技能（如 `A~B`、`A + B` 同行多参数）成长与静态数据槽位错位的问题，改为按 `<...>` 占位符逐一匹配解析并标注 `(最小)/(最大)`、`(倍率)/(固定值)`，全量覆盖所有职业 1498 个带 `[level property]` 技能脚本。
- 发布镜像 `guoshengkai/dnf:20261128-205315` 与 `guoshengkai/dnf-server:20261128-205315`（及 `latest`）。

### 2026-11-28 · 20261128-204610
- 完善 PVF 编辑器**技能静态/成长数据槽位名称适配**与**简体中文化**：
  - `PvfEditorService.getSkillCatalog()` 解析每个 `.skl` 技能脚本的 `[level property]` 模板与槽位映射表（`levelSlots` / `staticSlots`），前端编辑器在选择具体技能与 `[level]`/`[static]` 类型时，槽位下拉框直接显示对应技能的实际中文属性名（如 `持续时间`、`小冰柱数量`、`冰冻几率`、`波动眼 · 天照冷却时间` 等）。
  - `PvfEditorService.toTagDtos()` 对读取出的 PVF 文本（物品名称、基础/详细说明、背景描述、套装名等）统一转换为简体中文展示（保存时仍自动按 `Big5` 写回）。
- 发布镜像 `guoshengkai/dnf:20261128-204610` 与 `guoshengkai/dnf-server:20261128-204610`（及 `latest`）。

### 2026-11-28 · 20261128-202910
- 修复 PVF 编辑器 `[skill data up]` 7 元组解析与保存：`[dungeon type]`/`[all]`/`[pvp]`（适用范围）、`[cooltime]`/`[mp]`/`[level]`/`[static]`/`[skill consume item]`（修改类型）、数据槽位索引（`[level]`/`[static]` 时下拉可选 `0..11`）与 `%`/`+`（单位）均完整保留并改为中文下拉可选，修复如 `#520000` 同时修改冷却时间与 MP 消耗量时显示相同且保存会互相覆盖的 BUG。
- 发布镜像 `guoshengkai/dnf:20261128-202910` 与 `guoshengkai/dnf-server:20261128-202910`（及 `latest`）。

### 2026-11-28 · 20261128-202400
- 修复 `PvfBinaryCodec` 与 `PvfEditorService.getSkillCatalog()` 的 `n_string.lst` 本地化字符串解析：通过 `n_string.lst` 将文件编号映射为 `.kor.str` 路径后调用 `Pvf.getNString(nFile, key)`，使技能列表（如 `格挡`、`银光落刃` 等）及装备/道具脚本中的引用名称正确显示为中文名称而非 `name_xxxxx` 占位键。
- 发布镜像 `guoshengkai/dnf:20261128-202400` 与 `guoshengkai/dnf-server:20261128-202400`（及 `latest`）。

### 2026-11-28 · 20261128-201715
- **PVF 在线编辑器**全面增强选择联动与特效编辑：
  - 新增 `GET /api/v1/pvf/skills` 接口，直接解析 `Script.pvf` 各职业技能列表供前端按职业联动选择技能名称与 ID。
  - **武器类型**（太刀/巨剑/光剑/短剑/钝器/手套/臂铠/左轮/自动/手炮/魔杖/法杖/十字架/镰刀/匕首/双剑等 28 种）与**防具材质**（布/皮/轻/重/板甲）改为下拉选择，自动联动 `[sub type]`、`[item group name]` 与 `[usable job]`；`[item group name]` 改为按物品分类联动下拉可选。
  - 新增**触发特效与技能**可视化分页：支持图形化编辑 `[skill levelup]`（技能等级增加）、`[skill data up]`（技能效果增强%）与 `[if]/[then]` 触发类特效（攻击时、受击时、施放技能时、定时/每分钟触发，联动属性增益、附加白字伤害%、黄字/暴伤%、异常状态、HP/MP 恢复与重置技能冷却）。
- 发布镜像 `guoshengkai/dnf:20261128-201715` 与 `guoshengkai/dnf-server:20261128-201715`（及 `latest`）。

### 2026-11-28 · 20261128-201220
- 增强 **PVF 在线编辑器**（`pvfTagCatalog.ts`、`PvfItemEditorModal.vue`、`PvfManager.vue`）：
  - 基于真实 `Script.pvf` 物品结构分析内置完整中文 PVF 词条字典，提供中文名称与参数说明，参数枚举项支持中文下拉选择（交易类型、职业、装备部位、消耗品分类、移动/使用音效、异常状态、增益属性等）。
  - 支持按物品大类与子类型动态联动（武器/称号/防具/时装/消耗品/礼盒/附魔自动筛选并优先推荐对应词条与表单区块，防具子类型支持布/皮/轻/重/板甲下拉）。
  - 新增**复制物品**功能：列表行点击“复制”即可基于原物品脚本自动分配全新未占用 ID 与独立脚本路径并进入编辑保存。
- 发布镜像 `guoshengkai/dnf:20261128-201220` 与 `guoshengkai/dnf-server:20261128-201220`（及 `latest`）。

### 2026-11-28 · 20261128-200304
- 新增 **PVF 在线编辑与导出** 功能：
  - 新增 `PvfBinaryCodec`（PVF 目录树/脚本/`stringtable.bin`/`.lst` 二进制编解码与未改条目加密块直拷贝增量重打包）、`PvfEditorService` 与 `PvfController` 编辑/下载接口（`GET /api/v1/pvf/item/{kind}/{id}`、`GET /api/v1/pvf/item/next-id`、`GET /api/v1/pvf/animations`、`POST /api/v1/pvf/item/save`、`DELETE /api/v1/pvf/item/{kind}/{id}`、`GET /api/v1/pvf/imagepacks/assets`、`GET /api/v1/pvf/imagepacks/frames`、`GET /api/v1/pvf/download`、`GET /api/v1/pvf/imagepacks/download`）。
  - 新增图形化编辑器 `PvfItemEditorModal.vue` 与图标资源浏览器 `NpkIconPickerModal.vue`，支持**装备（含所有部位/武器/称号）**与**消耗品/可堆叠道具**的新增、编辑、删除：包含全面的一级词条分组表单（基础信息、图标/角标/掉落图可视化挑选与实时预览、武器 `[animation job]`/`[variation]`/`[layer variation]`/`[equipment ani script]` 动画组、称号 `[custom animation]`、全套装备属性/属强/异常抗性、消耗品回复与 `[stat change]` 增益效果，以及全部一级词条高级兜底编辑器）。
  - 保存后自动重打包 `Script.pvf`、原子替换服务端持久化与运行文件并重启运行中频道立即生效；在 PVF 管理页新增一键下载 `Script.pvf` 与 `ImagePacks2.zip` 功能。
- 发布镜像 `guoshengkai/dnf:20261128-200304` 与 `guoshengkai/dnf-server:20261128-200304`（及 `latest`）。

### 2026-11-28 · 20261128-193711
- 新增**自定义 Buff**（`/api/v1/charac/buffs/custom`、`/{id}/buffs/custom`，`PlayerRoles.vue` 新增“自定义 Buff”页）：经验倍率（载体经验道具 + 覆盖 `SetExpAffectItemEffect` 倍率，×1.1～×50）与掉落品质（读取 `etc/serverparameter.etc` 的 `[luck point]` 档位，持续期间维持幸运点下限，到期恢复）。
- `character_actions.h` 新增 `action=6` 与 5 个经校验的 `df_game_r` 函数（`IsExpAffect`、`SetExpAffectItemEffect`、幸运点读写、`enableSaveCharacStat`），补充原生与 Java 单元测试。
- 说明：攻速/移速/施放速度/暴击等由客户端 PVF 计算，服务端无法注入任意数值。
- 发布镜像 `guoshengkai/dnf:20261128-193711` 与 `guoshengkai/dnf-server:20261128-193711`（及 `latest`）。

### 2026-11-28 · 20261127-235931
- 彻底重构后台左侧导航栏（`Index.vue`、`RuoyiIcon.vue`），移除深色 `a-menu` 风格并改为浅色分层直达导航栏与折叠图标模式，同步优化 `Dashboard.vue` 快捷入口。
- 新增**服务器配置**模块（`ServerLevelPatcher`、`ServerConfigService`、`ServerConfigController`、`ServerConfig.vue`），支持直读并原子修改 `df_game_r` 中 15 处最高等级相关指令字节（默认 `70` 级），自动登记 `supported-sha256.txt`、在 `dnf_admin` 启动时自动校验校准并支持保存后自动重启频道即时生效；同时补全 `init.sql` 的 `SERVER_CONFIG` 表并改进 `prepare.py` 与 `patch_monitor.py`。
- 同步构建并发布镜像 `guoshengkai/dnf:20261127-235931` 与 `guoshengkai/dnf-server:20261127-235931`（及 `latest`）。

### 2026-11-27 · 20261127-232622
- 新增**制裁管理**功能（`/api/v1/sanctions` 与 `SanctionsManager.vue`），全面覆盖 `member_punish_info`、`user_ban`、`bad_user`、`auto_punish_*`、`member_doubt_trade`、`charac_trade_limit_info`、`*_cerashop_restrict`、`limit_create_character*`、`dnf_hack_log`、`dnf_restrict_state` 等表，支持单条解除、按账号解除、全库一键清理及施加制裁，并在账号/角色列表接入制裁入口与状态标识。
- 扩展 `mail_notify.so`（`character_actions.h` `action == 5`）与 `OnlineCharacterBridge`，实现实时同步更新在线玩家 `df_game_r` 内存中的 `CUser::TradePunishType` 与踢下线，修复 `punish_type=11` 导致“正在处于限制交易状态”而无法交易及无法删号的问题。
- 美化整体管理端与登录页 UI（`admin-theme.css`、`Index.vue`、`Dashboard.vue`、`Login.vue`、`RuoyiIcon.vue`），并发布镜像 `guoshengkai/dnf:20261127-232622` 与 `guoshengkai/dnf-server:20261127-232622`（含 `latest`）。

### 2026-11-27 · 20261127-230938

- 修复**自动清理任务**在游戏端引发客户端崩溃与 `CHackAnalyzer(402 / 0x192)` 异常的问题：`quest_actions.h` 改为直接调用 `CUser::quest_reward` 完成可交付任务并跳过 `quest_action(0x24)` 的 2 次/秒限制；对于击杀、寻人、过图、条件未满足或背包不足等无法常规交付的任务，先调用 `quest_action(0x22)` 让客户端干净释放任务栏位，再调用 `CQuestClear::setClearedQuest` 与 QP/碎片更新并同步 `(1, 0x1c9)` 调试清榜包及清榜列表，防止客户端 20 个活跃任务槽位冲突崩溃。
- 修复在线金币下发在 `df_game_r` 日志报 `MakeItemPacket(INVEN_TYPE, int, PacketGuard&)(2180)` 的问题：`character_actions.h` 将金币更新通知的 `space` 参数由 `3` 修正为 `0`（`INVEN_TYPE=1, slot=0`）。
- 优化 `QuestRequirementHelper` 与 `QuestAutoCleanService`：自动清理任务每轮对本轮新接任务扣减 `[depend give item]` 已随接取发放的数量，避免任务栏背包重复堆叠材料；同步重编 32 位 `mail_notify.so` 并补充原生 C 测试与 Java 单元测试。
- 独立平台 `guoshengkai/dnf-server` 与一体化服务 `guoshengkai/dnf` 已发布固定版本 `20261127-230938`，同步更新 `latest`。

### 2026-11-27 · 20261127-004303

- 角色管理新增**附加 Buff**（要求角色在线）：从已加载 PVF 的效果道具（`[effect maintenance]` / `[stat change duration]`）中解析可选 Buff（带内置回退列表），支持搜索、分类筛选、多选与自定义持续时间，实时写入游戏内存及数据库并通知客户端。
- 角色管理新增**自动清理任务**交互窗口（要求角色在线）：仅处理普通任务（`[common unique]`）与主线任务（`[epic]`），每轮最多接取 20 个、直接下发物品/金币并完成清榜，自动循环直到无可接普通/主线任务，界面实时轮询展示轮次、任务标签与日志并支持中途停止。
- 在线完成任务优化为：角色在线时直接向背包下发所需物品和金币，不走邮件渠道；角色离线时继续使用邮件补发。
- 修复在线修改角色属性/等级等场景的实时持久化与登录器配置兼容问题，同步更新 32 位在线组件 `mail_notify.so`。
- 独立平台 `guoshengkai/dnf-server` 与一体化服务 `guoshengkai/dnf` 已发布固定版本 `20261127-004303`，同步更新 `latest`。

### 2026-11-05 · 文档维护

- 新增更新进度，补齐近期功能和镜像发布记录。后续每次提交同步追加对应记录。

### 2026-11-05 · 20261105-203131

- 增加在线完成任务。平台与服务同环境运行并加载任务组件时，后台可将已接任务实时推进到可交付状态，无需切换角色，已通过游戏内实测。
- 收集类任务继续通过邮件补发材料。执行前核对实时任务列表，任务状态变化时提示重试。
- 独立平台和一体化服务均已发布固定版本 `20261105-203131`，同步更新 `latest`。

### 2026-11-05 · 20261105-094955

- 修复后台发送邮件后需要重新选择角色的问题，在线角色可立即收到新邮件通知，已通过游戏内实测。
- 集成服务启动时自动加载通知组件，无需指定加载频道。平台显示通知结果，通知未确认时会给出提示。
- 统一镜像名称。`guoshengkai/dnf-server` 提供独立平台，`guoshengkai/dnf` 提供完整一体化服务，两个项目的部署说明同步更新。

## 快速开始

> **系统要求**：运行完整游戏服务与后台平台时，宿主机**内存从 8G 起步**（单个游戏频道约占用 1 GB 内存，另需预留 PVF 解析缓存、`--shm-size 8g` 共享内存及数据库空间）。

已有游戏服务和数据库时，可以单独启动平台。将下面的数据库地址、账号和密码改成实际值：

```bash
mkdir -p platform-data
docker run -d --name dnf-platform --restart unless-stopped \
  -p 8003:80 \
  -e 'SPRING_DATASOURCE_URL=jdbc:mysql://数据库地址:3000/dnf_service?useUnicode=true&characterEncoding=utf8&autoReconnect=true' \
  -e 'SPRING_DATASOURCE_USERNAME=数据库用户名' \
  -e 'SPRING_DATASOURCE_PASSWORD=数据库密码' \
  -v "$PWD/platform-data:/app/data" \
  guoshengkai/dnf-server:latest
```

打开 `http://服务器地址:8003/login`。没有超管时，已有的第一个账号会被设为超管；空账号库的第一个注册账号会成为超管。

想一次启动整套游戏服务？使用 [DNF 一体化服务的快速开始](https://github.com/onlyGuo/dnf#快速开始)。数据库连接和相应端口的防火墙策略请按自己的部署环境配置。

平台容器内 Nginx 默认监听 80，Java 服务默认监听 9001，可分别通过 `NGINX_PORT` 和 `SERVER_PORT` 调整。

游戏登录授权还需要与服务公钥匹配的现有私钥：可放入挂载目录的 `private.key`，或将私钥挂载进容器并通过 `DNF_PRIVATE_KEY_PATH` 指向容器内的路径。独立平台不会自动生成与服务无关的密钥。

容器首次启动时默认只添加缺失的数据库表和字段，不执行 `init.sql` 中的 `DROP` 或示例数据插入；设置 `DNF_DB_AUTO_INIT=false` 可关闭初始化。不要直接对已有数据库执行完整的 `init.sql`。

## 部署方式

| 方式 | 可用能力 |
| --- | --- |
| 平台单独运行或单独使用 Docker | 连接已有游戏数据库，管理账号、角色、邮件等数据库功能；未发现服务时，文件和进程管理不可用。 |
| 平台与服务部署在同一宿主机 | 平台发现服务目录和 Supervisor 后，还可管理频道、PVF 和密钥。 |
| 平台与服务集成在同一个容器 | 一个容器运行整套服务和平台，可使用上述服务管理功能。 |

仅让独立平台容器使用 `host` 网络并不会自动共享宿主机的文件或进程。要管理服务，还需要平台能访问对应目录及 Supervisor；不需要给平台挂载 Docker socket。

## 功能预览

### 玩家、角色与邮件

管理账号、角色属性、任务和游戏邮件；发送物品时可按名称、分类或 ID 查找，并查看物品属性。受支持的一体化服务会向在线角色发送新邮件通知，无需重新选择角色。角色背包与快捷栏可以同时查看和编辑；编辑前需要退出游戏，避免游戏内存与数据库互相覆盖。

![角色管理](doc/screenshots/role-management.png)

![角色背包与快捷栏](doc/screenshots/inventory-management.png)

![发送邮件与选择物品](doc/screenshots/mail-items.png)

### PVF 与物品图标

从服务目录读取 `Script.pvf`，浏览装备和道具属性。超管可上传新 PVF：校验成功后更新服务文件及已有持久化副本，并重启运行中的频道。

物品图标从 `data/ImagePacks2` 中的 NPK 读取。上传 ZIP 时，既支持压缩包包含 `ImagePacks2/` 文件夹，也支持直接包含文件夹内的内容；新 NPK 校验成功后替换旧资源并立即生效。

![PVF 管理](doc/screenshots/pvf-management.png)

### 频道与动态地址

在页面新增、编辑、启用、停用和重启频道；默认通告地址和各频道地址可分别使用固定 IPv4 或 DDNS。页面显示总内存、已用内存、频道进程占用以及每频道约 1 GB 的预估。

频道类型可选择游戏默认值、地下城、交易、亡者峡谷、普通决斗场、自由决斗场或公平决斗场；指定类型时只更新运行状态表。单个频道地址变化时只重启该频道，无需重启容器或重新启动整套服务。默认地址影响共用中继和 STUN 地址，因此变化时还会重新加载相关公共进程和已启用频道。

![频道管理](doc/screenshots/channel-management.png)

### 登录器与客户端配置

在平台配置登录器标题、背景、整包下载地址和版本更新列表，配套登录器根据配置获取更新。客户端配置集中管理服务器地址、等级上限、画质、自动拾取等选项，并由配套客户端读取；具体生效范围取决于客户端实现。

![登录器配置](doc/screenshots/launcher-settings.png)

![版本管理](doc/screenshots/launcher-versions.png)

![客户端配置](doc/screenshots/client-settings.png)

### 数据库与密钥

超管可浏览数据库和表、查看结构、编辑表数据并执行 SQL。密钥管理支持上传匹配的 RSA 公私钥对或重新生成 2048 位公私钥，并同步平台和服务的密钥；更换后会重启运行中的相关进程。

![数据库管理](doc/screenshots/database-management.png)

账号权限由后台控制：`admin=2` 为超管、`1` 为 GM、`0` 为普通玩家。普通注册不接受客户端提交的管理员权限；首次初始化管理员按平台规则处理。管理员也可以使用登录器作为普通玩家进入游戏。

## 已发布镜像

| 镜像 | 用途 | 已发布架构 |
| --- | --- | --- |
| `guoshengkai/dnf-server:latest` | 独立平台 | `linux/amd64` |
| `guoshengkai/dnf:latest` | 集成平台的服务 | `linux/amd64` |

```bash
docker pull guoshengkai/dnf-server:latest
docker pull guoshengkai/dnf:latest
```

固定版本和发布信息见 Docker Hub 的[平台镜像](https://hub.docker.com/r/guoshengkai/dnf-server)和[一体化服务镜像](https://hub.docker.com/r/guoshengkai/dnf)。集成镜像的完整 `docker run`、宿主机防火墙和新增频道端口示例见 [服务项目 README](https://github.com/onlyGuo/dnf) 和 [集成部署说明](deploy/integrated/README.md)。

## 与服务一起运行

平台与服务同机或同容器运行时，按以下路径发现服务：

| 环境变量 | 用途 | 默认值 |
| --- | --- | --- |
| `DNF_GAME_DIR` | 服务运行目录，包含 `Script.pvf` 和游戏公钥 | `/home/neople/game` |
| `DNF_DATA_DIR` | 服务持久化数据目录 | `/data` |
| `DNF_SUPERVISORCTL` | 服务进程管理命令 | `/usr/local/bin/supervisorctl` |
| `DNF_CHANNEL_DDNS_INTERVAL_MS` | 频道 DDNS 刷新间隔 | `10000` |

管理进程需要具备访问这些目录和 Supervisor 的权限。集成服务镜像在宿主机网络模式下默认通过 **8003** 提供平台；桥接模式下容器内平台端口为 9001。更换 PVF 或密钥会断开受影响频道的在线玩家。

平台数据目录应持久化 `private.key`、`ImagePacks2` 和初始化标记。旧版 `data/imagepacks-uploads` 中的当前资源会在启动时尝试迁移到 `ImagePacks2`，旧目录不会自动删除。

## 从源码构建与宿主机运行

需要 Node.js 22、Java 17 或更高版本及 Maven：

```bash
cd webui2
npm ci
npx vite build
cd ..
mvn -Dmaven.test.skip=true package
```

生成的 `target/dnf-server-0.0.1-SNAPSHOT.jar` 包含平台页面，默认监听 9001。构建不会将源码目录中的旧私钥文件打入新 JAR。

在服务所在宿主机运行时，可在项目目录中配置数据库和服务路径：

```bash
export SPRING_DATASOURCE_URL='jdbc:mysql://127.0.0.1:3306/dnf_service?useUnicode=true&characterEncoding=utf8&autoReconnect=true'
export SPRING_DATASOURCE_USERNAME='数据库用户名'
export SPRING_DATASOURCE_PASSWORD='数据库密码'
export DNF_GAME_DIR=/home/neople/game
export DNF_DATA_DIR=/data
export DNF_SUPERVISORCTL=/usr/local/bin/supervisorctl
```

按实际环境修改数据库地址、凭据和路径。将与游戏公钥匹配的现有私钥放到运行目录的 `data/private.key`，或通过 `DNF_PRIVATE_KEY_PATH` 指定。

JAR 直接运行时不会执行 Docker 入口脚本的数据库初始化。首次安装且数据库尚未包含平台表和字段时，可使用 Python 3 与 MySQL 客户端生成增量 SQL，检查后应用。下面以本机 3306 和 `dnf_service` 数据库为例：

```bash
export DNF_DB_INIT_HOST=127.0.0.1 DNF_DB_INIT_PORT=3306 DNF_DB_INIT_NAME=dnf_service
export DNF_DB_INIT_USER="$SPRING_DATASOURCE_USERNAME"
export DNF_DB_INIT_PASSWORD="$SPRING_DATASOURCE_PASSWORD"
export DNF_INIT_SQL="$PWD/init.sql"
python3 deploy/integrated/init_db.py > /tmp/dnf-platform-init.sql
# 检查生成的 SQL 后执行：
MYSQL_PWD="$DNF_DB_INIT_PASSWORD" mysql -h "$DNF_DB_INIT_HOST" -P "$DNF_DB_INIT_PORT" -u "$DNF_DB_INIT_USER" < /tmp/dnf-platform-init.sql
unset DNF_DB_INIT_PASSWORD
```

准备好数据库、密钥及服务路径后启动，访问 `http://服务器地址:9001/login`：

```bash
java -jar target/dnf-server-0.0.1-SNAPSHOT.jar
```

本地模拟说明见 [deploy/local-sim/README.md](deploy/local-sim/README.md)，邮件通知细节见 [doc/online-mail.md](doc/online-mail.md)。
