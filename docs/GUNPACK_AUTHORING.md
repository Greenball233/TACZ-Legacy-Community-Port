# 枪包制作者指南（TACZ-Legacy 1.12.2）

> 面向自制 / 移植枪包的作者。本指南对应 **1.12.2 社区移植版（0.9.x）**；字段与目录以仓库内置默认枪包 `tacz_default_gun` 为最贴近的模板。
>
> ⚠️ 上游官方 TACZ 是 **1.20.1** 口径，新版的部分模型动画体系、粒子表达式在本移植版**不保证生效**（见 [§9 已知限制](#9-已知限制与未消费字段)）。从上游搬包前先读这一节。

---

## 1. 包放哪里

- 游戏目录下的 **`tacz/`** 文件夹：`.minecraft/tacz/`（专用服为服务端目录下的 `tacz/`）。
- 包可以是**目录**，也可以是打成一个 **`.zip`**，两种都能被扫描到。
- 包内顶层必须有 **`gunpack.meta.json`**，缺了整包不会被识别。
- 多人服：`data/` 数值/索引/脚本、`display/` 显示定义、`lang/` 名称文案会随包下发到客户端；**贴图 / 模型 / 音效等二进制资源由客户端本地包提供**，不随服务端同步。

> 想直接改默认枪包做调试：在 `tacz/` 配置里把 `DefaultPackDebug` 置为 `true`，否则每次启动默认包会被覆盖；被覆盖的旧包备份在 `tacz_backup/`。

## 2. 最小目录结构

```
<your_pack>/
├── gunpack.meta.json                 # 包元信息（必需）
├── assets/<namespace>/
│   ├── gunpack_info.json             # 包展示名 / 作者 / 图标
│   ├── display/
│   │   ├── guns/<id>.json
│   │   ├── attachments/<id>.json
│   │   ├── ammo/<id>.json
│   │   └── blocks/<id>.json
│   ├── geo_models/...                # 模型（bedrock geo json / OBJ / glTF）
│   ├── animations/...                # bedrock 动画文件
│   ├── textures/...                  # 贴图
│   ├── tacz_sounds/...               # 音效
│   ├── lang/<lang>.json | <lang>.lang
│   ├── player_animator/...           # 第三人称玩家动作
│   └── ads_presets/<name>.json
└── data/<namespace>/
    ├── index/  {guns|attachments|ammo|blocks|melee|throwable|consumable}/<id>.json
    ├── data/   {guns|attachments|blocks|attachment_variants|slot_adapters}/<id>.json
    ├── scripts/<id>.lua
    ├── recipes/<id>.json
    ├── recipe_filters/<id>.json
    ├── tacz_tags/attachments/...
    └── tacz_loot_injectors/<id>.json
```

`<namespace>` 是包的命名空间，所有 `ResourceLocation`（ID）都用它，例如 `mypack:ak47`。**无命名空间的键**（只写 `ak47`）会被解析成 `minecraft:ak47`，通常匹配不到任何东西，容易表现为"写了独占配件却完全没生效"。

## 3. 包元信息

### 3.1 `gunpack.meta.json`（包根，必需）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `namespace` | string | 包命名空间，**不能为空** |
| `dependencies` | object | 可选；`{ "modId": "版本区间" }`，不满足版本区间整包跳过 |

### 3.2 `assets/<ns>/gunpack_info.json`

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `version` | string | 包版本，默认 `1.0.0` |
| `name` | string | 展示名（可用语言键，缺省走 `custom.tacz.error.no_name`） |
| `desc` | string | 包描述 |
| `license` | string | 授权声明，默认 `All Rights Reserved` |
| `authors` | string[] | 作者列表 |
| `date` | string | 日期 |
| `url` | string? | 作者链接（枪匠台手动确认后才跳转） |
| `logo` | string? | 创造栏侧栏包图标，`namespace:path` 或包内相对路径 |

## 4. 实体索引与数据段

路径约定（`<ns>` 为命名空间，`<id>` 为条目 ID）：

| 类型 | 索引（index） | 数据（data） |
| --- | --- | --- |
| 枪 | `data/<ns>/index/guns/<id>.json` | `data/<ns>/data/guns/<id>.json` |
| 配件 | `data/<ns>/index/attachments/<id>.json` | `data/<ns>/data/attachments/<id>.json` |
| 弹药 | `data/<ns>/index/ammo/<id>.json` | —（弹药数值在枪数据里引用） |
| 方块 | `data/<ns>/index/blocks/<id>.json` | `data/<ns>/data/blocks/<id>.json` |

> 索引文件负责"挂到创造栏 / 指向显示与数据"，数据文件负责"数值与配件属性"。两段分开是 TACZ 既有体系，照默认包拆即可。

### 4.1 枪索引字段

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `name` | string | 名称（语言键或文本） |
| `tooltip` | string? | 额外提示 |
| `display` | string? | 显示定义 `ResourceLocation`，指向 `display/guns/` |
| `data` | string? | 数据 `ResourceLocation`，指向 `data/guns/` |
| `type` | string | 枪类型标识 |
| `item_type` | string | 物品类型，默认 `modern_kinetic` |
| `sort` | int | 创造栏排序，0–65536 |

### 4.2 枪数据字段

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `ammo` | string? | 所用弹药 `ResourceLocation` |
| `ammo_amount` | int | 弹匣容量 |
| `extended_mag_ammo_amount` | int[] | 扩容弹匣各档容量 |
| `rpm` | int | 射速（发/分） |
| `weight` | float | 重量 |
| `aim_time` | float | 开镜耗时 |
| `allow_attachment_types` | string[] | 允许安装的配件类型 |
| `exclusive_attachments` | object? | 独占配件：`{ 配件ID: 配件data }`，命中即整份替换该配件自身 data |

### 4.3 配件索引 / 数据

**索引**：`name`、`tooltip`、`display`、`data`、`type`、`sort`、`hidden`（是否隐藏于创造栏）。

**数据**：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `weight` | float | 配件重量 |
| `extended_mag_level` | int | 扩容档位 |
| `modifiers` | object | 属性修饰，见 [§5](#5-配件-modifier-清单) |
| `melee` | object? | 近战段（刺刀等），解析失败只丢近战数据、不拖垮整条配件 |

### 4.4 弹药索引

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `name` | string | 名称 |
| `display` | string? | 显示定义 `ResourceLocation` |
| `stack_size` | int | 堆叠上限，默认 1 |
| `tooltip` | string? | 额外提示 |

## 5. 配件 modifier 清单

配件 `modifiers` 内可用的属性键。数值走修饰求值（基础值 + 配件叠加）；下表状态以本移植版实际消费点为准。

### 5.1 已接入消费（APPLIED）

| modifier 键 | 作用 |
| --- | --- |
| `ads` | 修正开镜时长（可配 `ads_addend` 附加项） |
| `ammo_speed` | 覆盖基础弹速 |
| `armor_ignore` | 穿甲比例 |
| `bullet_friction` | 子弹空气阻力 |
| `bullet_gravity` | 子弹重力 |
| `damage` | 逐距离段伤害 |
| `effective_range` | 距离衰减首段距离 |
| `explosion` | 爆炸属性聚合 |
| `head_shot` | 爆头倍率 |
| `ignite` | 点燃（`entity` / `block` 两档） |
| `inaccuracy` | 战斗精度（另支持 `inaccuracy_addend` 附加项） |
| `pierce` | 穿透次数 |
| `movement_speed` | 移速三分量 `base` / `aim` / `reload` |
| `recoil` | 后坐力（`pitch` / `yaw`） |
| `recoil_push` | 射击后坐力物理推进 |
| `rpm` | 射速间隔 |
| `silence` | 距离修饰 + 消音音效开关 |
| `weight_modifier` | 重量惩罚（可配 `weight` 字段） |

### 5.2 已注册但当前未消费

| modifier 键 | 说明 |
| --- | --- |
| `knockback` | 命中击退在本版整体移除，暂无消费点；写了不会生效 |

> 启动 / 重载时日志会打印 `[ModifierAudit]` 守门结果：`APPLIED`（已消费）、`GUI_ONLY`（仅界面）、`UNCONSUMED`（注册了没人读）。想确认某个键是否真的生效，先看这条日志。

## 6. 模型、动画、贴图与音效

### 6.1 模型格式

- **Bedrock geo JSON**：新旧 `format_version` 均可解析。
- **OBJ**：`assets/<ns>/geo_models/...`。
- **glTF**：`.gltf`；外部 `.bin` 按模型文件所在目录相对解析。
- 定位顺序：先 classpath 内置资源，再已打开的枪包目录 / zip。

**固定管线会丢弃的内容**（1.12.2 限制，不是 bug）：骨骼蒙皮、形变目标（morph target）、节点层级动画、多材质组、切线 / 副切线。依赖这些特性的上游模型，可能出现缺面、错位或动画不动。

### 6.2 动画

- 枪体动画走 **bedrock 动画文件**，放 `assets/<ns>/animations/`。
- 第三人称玩家动作：`assets/<ns>/player_animator/` 下的 `.player_animation.json`，由模组按枪械状态挑选 clip；枪包没自带动作时，按枪型借用默认包的通用姿势（步枪 / 手枪 / 加特林三套）。

### 6.3 贴图与音效

- 贴图：`assets/<ns>/textures/`（gun / attachment / ammo / block / shell / flash / crosshair 等）。
- 音效：`assets/<ns>/tacz_sounds/<gun_or_group>/`，按枪 ID 或配件组路由。

## 7. 脚本、配方、标签与战利品注入

| 段 | 路径 | 说明 |
| --- | --- | --- |
| Lua 脚本 | `data/<ns>/scripts/<id>.lua` | 枪包数据脚本；沙箱已移除 `os` / `io` / `luajava` / `load` 等高危入口 |
| 配方 | `data/<ns>/recipes/<id>.json` | 枪 / 配件 / 弹药 / 功能方块合成 |
| 配方过滤器 | `data/<ns>/recipe_filters/<id>.json` | `whitelist` / `blacklist`，支持正则；白名单为空即放行 |
| 配件标签 | `data/<ns>/tacz_tags/attachments/...` | 适配器、允许配件、内置标签分组 |
| 战利品注入 | `data/<ns>/tacz_loot_injectors/<id>.json` | 向目标战利品表追加 pools；`loot_tables`（数组）优先于 `loot_table`（单值） |

> 战利品注入只在服务端生效，不下发客户端。**顶层非空 `conditions` 在外 1.12.2 无法求值，整个注入器会被拒绝。**

## 8. 配件变体、槽位适配器、ADS 预设

| 段 | 索引 | 数据 | 显示 |
| --- | --- | --- | --- |
| 配件变体 | `data/<ns>/index/attachment_variants/<id>.json` | `data/<ns>/data/attachment_variants/<id>.json` | `assets/<ns>/display/attachment_variants/<id>.json` |
| 槽位适配器 | `data/<ns>/index/slot_adapters/<id>.json` | `data/<ns>/data/slot_adapters/<id>.json` | `assets/<ns>/display/slot_adapters/<id>.json` |
| ADS 预设 | — | — | `assets/<ns>/ads_presets/<name>.json`，被枪 display 的 `ads_preset` 引用 |

## 9. 已知限制与未消费字段

移植版仍在补齐中，以下内容**当前不生效或部分生效**，自制包时不要依赖：

- **自定义粒子表达式**：`particle_definitions/` 目前只登记 ID，**不渲染**；枪口火光 / 烟雾这类自定义粒子可能不出现。
- **UGC 未消费字段**：`destroy_multiplier`、`trigger_on_explode`、`screen_shake_time` / `screen_shake_amplitude` 已解析进数据模型，实体行为尚未接入；近战左右攻击多段 combo / 轮换、OBB 翻滚角（roll）未接；UGC 物品的第三人称捏雷 / 抛出 / 中断姿态回放仍是 TODO（其他玩家暂看不到 UGC 物品动作）。
- **手臂肘部**：1.12.2 没有 ModelPart，手臂只能整体刚性旋转，**肘部不能弯曲**。
- **腰射镜片**：未开镜时镜片有透视错位，分划刻线暂未随镜显示，待渲染层重写。
- **模型动画特性**：骨骼蒙皮、形变目标、节点层级动画在固定管线下被丢弃（见 §6.1）。
- **第三人称动作**：枪包没自带动作时借用通用姿势，怪异手型（如火箭筒）可能略不贴合，可在 display 里写 `player_animator_3rd` 单独指定。

## 10. 排障速查

| 现象 | 先查什么 |
| --- | --- |
| 整包不加载 | 根目录有没有 `gunpack.meta.json`；`namespace` 是否为空；`dependencies` 版本区间是否匹配；日志里的包跳过原因 |
| 枪 / 配件在创造栏找不到 | 索引 `display` / `data` 指向的 ID 是否对得上；配件 `hidden` 是否为 true；日志 modifier 守门是否 UNCONSUMED |
| 物品名显示裸键（`item.xxx.name`） | `lang/` 下对应语言文件是否补了这个键；键名与索引 `name` 是否一致 |
| 模型 / 贴图 / 音效全不显示 | 包是否以**目录或 zip 的绝对路径**被定位；`sourceFile` 退化相对路径会导致整包资产跳过；核对 display 里引用的模型 / 贴图路径 |
| 数值改了没变化 | 对应 modifier 是否在 §5.1 清单内；是否被 `exclusive_attachments` 整份替换；看 `[ModifierAudit]` 日志 |

## 11. 参考

- 最贴近本版的模板：内置默认枪包 `assets/tacz/custom/tacz_default_gun/`。
- 字段体系与上游 TACZ（1.20.1）同源，但管线与已消费字段以本版为准；上游文档可作格式对照，差异处以上述 §9 为准。
- 反馈 / 排障：仓库 Discussions 讨论区；Bug 请附游戏日志、版本与复现步骤。
