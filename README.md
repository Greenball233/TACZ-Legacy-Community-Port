# TaCZ Legacy: Community Port

> ⚠️ 本项目为社区**非官方移植**，与原作者及官方 TaCZ 项目无关；仓库已脱离原上游 fork 网络，由维护者独立演进。
>
> 📢 本项目已获原作者 **Hikari_Nova** 官方认可与接手授权（见 [授权存档](./docs/AUTHORIZATION.md)）。原作者不再活跃于 1.12.2 领域，后续 1.12.2 移植版由 **wssessapple-ux** 接手持续修复与补全。

📥 **下载**：[CurseForge](https://www.curseforge.com/minecraft/mc-mods/tacz-legacy) · 最新内测版见 [GitHub Releases](https://github.com/wssessapple-ux/TACZ-Legacy-Community-Port/releases)
📖 MC百科词条：[TaCZ-Legacy (1.12.2 Community Port)](https://www.mcmod.cn/class/32682.html)
⭐ 觉得有帮助可以点右上角 Star 支持一下。

---

## 版本与构建信息

- **游戏版本**：Minecraft 1.12.2（Forge `14.23.5.2847`）
- **模组版本**：0.9.1-Beta（Unofficial，Beta 公测版）
- **Java 版本**：Java 8
- **构建可验证性**：发布版 JAR 的 SHA-256 哈希值在每次发布时更新，见对应 Release 页面。

## 语言支持

- **完全支持（已在游戏内实测）**：简体中文、繁体中文、英文。
- **仅翻译（待母语者 / 玩家测试）**：另有 20 种语言已完成全量翻译，尚未经母语者复核；措辞、术语与排版可能随反馈修订。熟悉其中某门语言并发现问题，欢迎提 Issue 或 PR 参与校对。
- 全部语言文件共 **23 个**、覆盖 **490 个**界面键；完整语种清单、翻译规则与贡献方式见 [LOCALIZATION.md](./docs/LOCALIZATION.md)。

## 当前版本亮点（0.9.1-Beta）

**本轮（0.9.1）重点**

- **设置屏与创造栏刷新**：设置屏换冷蓝亚克力风格（磨砂分层面板、分组高亮竖条、长列表滚轮与行距优化）；创造栏 TaCZ 标签页新增枪包分组侧栏，按命名空间过滤，无第三方包时自动隐藏、条目显示展示名，侧栏包名走本地语言表解析。
- **HUD 弹药卡片**：架构抽离为快照 / 布局 / 渲染三层，3D 枪模预览替换原 2D 侧影，配件槽位按状态显示（已装 / 空槽 / 不可用），卡片尺寸收紧不遮挡其他 HUD。
- **PlayerAnimator 内嵌**：第三人称动作动画底层裁剪进本 mod 源码集，不再依赖外部独立 jar；趴下（crawl）状态机、远端同步与第三人称挂身枪渲染落地，远端瞄准 / 拉栓 / 冲刺 / 换弹逐 tick 状态广播。
- **弹道 / 战斗 / 瞄具**：修正开火路径弹速量纲口径、配件弹速口径与全局倍率（普通 + 脚本两份）；多部件实体（末影龙）命中拆分并清本体无敌帧，可正常扫射；ocular 连写 / 复数 / illuminated 节点兼容。腰射分划板纳入静态体的尝试因透明背景黑块问题已回退，腰射刻线仍不显示（见下方遗留问题）。
- **音频按需懒解码**：直连 OpenAL 改成用到哪条解码哪条，启动不再一次性同步解码上千条 OGG，首启不被全量预热卡住；补跨包 namespace 音效兜底与上游默认音效兜底。
- **稳定性与容错**：枪包 JSON 显式 `null` / 非基础类型字段安全读取，避免 `JsonNull` 强转 CCE 崩溃；可选渲染层（lumenized / ctm / codechickenlib）转编译期软依赖，裸装经守卫隔离不崩。

**既有能力（0.9.0 及之前）**

- **UGC 数据驱动物品类型层**：移植 LesRaisins Tactical Equipements 的 UGC 契约作为 Legacy 内部类型层落地，不构成独立 mod。近战 / 投掷物 / 消耗品三类物品由枪包 JSON 定义，另配遥控起爆器（雷管）交接链路；三类物品的多人同步报文落地注册，枪匠台材料支持 `partial_nbt` 子集匹配与组合 ingredient。
- **副手战术道具位**：手雷、无人机、FPV 遥控可放副手右键触发；副手栈不再绘制枪模型与第三人称特效，加本地节流，避免和主手开火串扰。
- **军需官交易商 NPC**：复用原版交易链路落地独立交易商，卖出物（枪 / 弹 / 配件）清单走配置，外观为专属军官制服，免疫范围收窄到仅子弹直伤。
- **展示柜 / 挂板 / 雕像标靶**：新增展示柜（锁定解锁、拼接连接、柜内 3D 摆枪）与挂板（存取、旋转、染色、染色配方）；雕塑、标靶、标靶车接入内置模型 3D 外观与朝向。
- **配件变体与槽位适配器**：配件变体、适配器在换装界面可选，独占替换与近战效果链路接通。
- **瞄具多倍率与测距**：多倍率变率镜开镜后可用滚轮或绑定键（默认 `N`，可在控制设置改）循环切换倍率；测距仪补距离文本与落点预测，镜片遮罩、轮廓距离场、热源遮罩子系统接入。
- **怪物 AI 与精英**：枪手怪走位生存，军人半自动、特种兵全自动分流并接射速倍率；精英减伤、护甲、爆头封顶、爆炸抗性分档入配置。
- **弹道与命中反馈**：子弹重力、阻力接入配件属性并补 clamp；命中音效、弹孔、碎屑粒子接入（数量可配），枪口焰枪烟、枪焰面渲染、配件抑制与手部照亮。
- **区块加载器增强 / 仓储 / 兼容**：面板可切换实体激活或仅加载区块，显示生效档位与覆盖区块总数；弹药库方块仓库与手持箱分级；枪包战利品注入地基；OBJ 解析容错与高版本 display 字段兼容打底。

> 更早版本的完整更新记录见 [GitHub Releases](https://github.com/wssessapple-ux/TACZ-Legacy-Community-Port/releases)。

## 仍存在的问题

- **高倍镜遗留**：绝大多数高倍镜开镜后已可正常显示；腰射未开镜时镜片仍有透视错位、分划刻线暂未随镜显示，受 1.12.2 老管线限制，待渲染层重写。临时方案可搭配 **Actinium** 模组缓解部分倍镜黑屏问题，请勿与 BetterFPS 同时使用。
- **O 键交互工作台无反应**：静态排查未发现回归，待真机打点或改绑复测。
- **音频编码待核**：382 条被标记 INCOMPATIBLE，待核是 Opus / MP3 误判还是文件损坏；另有 Cleanroom / 新 Java 环境无声、个别音效错配等遗留继续跟进。
- **UGC 物品资源缺失**：四件 UGC 物品模型 / blockstate 资源缺失导致启动报错，待补。
- **UGC 类型层遗留**：第三人称捏雷 / 抛出 / 中断姿态回放仍是 TODO；部分已解析字段（`destroy_multiplier`、`trigger_on_explode`、`screen_shake_*`）实体行为尚未消费；近战多段 combo / 轮换与 OBB roll 翻滚角未接；雷管等暂无专属模型贴图。
- **腰射镜体朝向**：待改为跟随镜体本身方向，不跟随准心视角方向。
- **怪物持枪生成**：自然生成 / 刷怪蛋 / 掉落配置待补。
- **性能**：部分场景帧率下降、内存占用偏高，后续持续优化。

完整已知问题列表请查看 [GitHub Discussions](https://github.com/wssessapple-ux/TACZ-Legacy-Community-Port/discussions)。

## 前置与可选依赖（强制项缺失将导致游戏崩溃）

**强制前置共 2 个**（缺失会崩，已随本发布版一同提供）；第 3、4 项为推荐 / 可选增强，缺了照样能玩。

| # | 依赖 | 说明 |
| :--: | --- | --- |
| 1 | **MixinBooter**（Rongmario / CleanroomMC 维护，10.7） | 专为 1.12.2 等老版本设计的核心库，引导和加载 Mixin。 |
| 2 | **Forgelin-Continuous**（Kotlin 运行库，最低 `2.3.0.0`，区间 `[2.3.0.0,)`） | 为 Kotlin 编写的模组提供必要运行环境。 |
| 3 | **JEI**（推荐，非强制，4.16.x 全系列兼容） | 在游戏内直接查看枪械、弹药及工作台的合成配方。 |
| 4 | **Lumenized / GregTech**（可选增强） | 第一人称枪械 bloom 泛光桥接，仅环境里装了对应附属时才启用；裸装不加载、不崩溃。 |

## 合成指南

生存模式新增方块与物品的完整配方（弹药箱、枪匠台、弹药工作台、配件工作台、靶子、靶车、雕像、火药）见 [CRAFTING.md](./docs/CRAFTING.md)；游戏内安装 JEI 亦可直接查看。

## 致谢与参考来源

- **第三人称动作动画**：底层动画系统来自 **zsjs110110-cpu** 的 [playeranimator-1.12.2](https://github.com/zsjs110110-cpu/playeranimator-1.12.2) 移植版（MIT，上游 KosmX `minecraftPlayerAnimator` `1.0.2-rc1`）；MIT 版权声明随源码保留，全文见 `libs/LICENSE-PLAYERANIMATOR.md`。
- **Lua 沙箱安全加固**：`os` / `io` / `luajava` / `load` 等高危入口的移除方案（`secureStandardGlobals`），是参考 zsjs110110-cpu 的源码后自行实现的，不是照搬其代码。
- **原始移植**：Kasumi_Nova（Hikari_Nova），授权与声明见上方「授权声明」。

## 本仓库工作范围

✅ 兼容与修复：移植缺陷、枪包 / 数据兼容、性能与可观测性。
✅ 1.12.2 生存体验补齐：弹药箱、工作台等生存基建。
✅ 原创扩展玩法：自杀式无人机、FPV 侦察无人机、区块加载器等——本项目自有内容，资产版权保留，不属于上游 TaCZ 功能，亦不向上游回推。
❌ 不承接：上游 TaCZ 本体的新枪、新配件、新机制——那请前往上游仓库 [KasumiNova/TACZ-Legacy](https://github.com/KasumiNova/TACZ-Legacy)。

## 问题反馈指引

- Bug 反馈请使用仓库 Issue 模板提交，尽可能附上游戏日志、版本信息、复现步骤。
- 安装、配置、使用类求助请到 **Discussions** 讨论区。
- 行为准则相关举报或私密联系，可发邮件至 <taczlegacy@163.com>，详见 [CODE_OF_CONDUCT.md](./CODE_OF_CONDUCT.md)。
- 上游原始代码产生的缺陷请不要向 KasumiNova 的上游仓库提交反馈。
- 本仓库已脱离原上游 fork 网络，是由维护者独立维护的 1.12.2 社区移植工程；代码起点源自 KasumiNova/TACZ-Legacy 公开源码，后续移植修复、兼容层与原创扩展均在本仓库独立演进。上游及本仓库均按 GPL-3.0 开源。

## 项目目标与技术栈

- **目标**：保持 TACZ 核心玩法、交互与功能一致性；最大化复用现有美术素材与资源命名体系；让 1.20 时代的枪包尽可能平滑迁移并保持兼容；重构 1.12.2 渲染侧架构，提供可扩展的渲染管线。
- **技术栈**：Minecraft Forge `1.12.2`（`14.23.5.2847`）· Kotlin（Forgelin-Continuous）· RetroFuturaGradle 1.4.9 · Sponge Mixin（经 MixinBooter 接入）。

### 开发者编译指南

**环境准备**：JDK 8（编译模组代码）、JDK 21（运行 Gradle 进程，RFG 1.4.9 强制要求），推荐 IntelliJ IDEA。Java 路径在 `gradle.properties` 的 `org.gradle.java.home` / `org.gradle.java.installations.paths` 中配置；国内网络已在 `gradle/wrapper/gradle-wrapper.properties` 配好腾讯镜像。

```
gradlew.bat setupDecompWorkspace
gradlew.bat build
```

构建成功的 JAR 生成在 `build/libs/` 目录。纯编译检查：`./gradlew classes`；客户端加载烟测：`bash scripts/runclient_smoke.sh`。

## 文档导航

- 项目总览：[docs/PROJECT_OVERVIEW.md](./docs/PROJECT_OVERVIEW.md)
- 迁移蓝图：[docs/MIGRATION_PLAN.md](./docs/MIGRATION_PLAN.md)
- 架构与渲染蓝图：[docs/ARCHITECTURE_BOUNDARY_AND_RENDER_PIPELINE.md](./docs/ARCHITECTURE_BOUNDARY_AND_RENDER_PIPELINE.md)
- 资产与第三方组件清单：[docs/ASSETS.md](./docs/ASSETS.md)
- 枪包制作者指南：[docs/GUNPACK_AUTHORING.md](./docs/GUNPACK_AUTHORING.md)
- 语言本地化指南：[docs/LOCALIZATION.md](./docs/LOCALIZATION.md)
- 生存合成配方：[docs/CRAFTING.md](./docs/CRAFTING.md)
- Copilot 协作指引：`.github/copilot-instructions.md`

## 赞助支持

TACZ-Legacy 由单人课余维护，没有团队和资助。模组本体永久免费、按 GPL-3.0 开源，下载和功能不对任何人设限。如果这个项目对你有帮助，可以通过 [爱发电](https://ifdian.net/a/TACZLegacy2026) 自愿支持，用于后续 Bug 修复、枪包兼容和原创玩法更新。赞助回报以署名、进度同步和优先答疑为主，不提供付费专属功能。

## 版权与许可

本模组基于 KasumiNova / TaCZ Team 的《永恒枪械工坊：零 (TaCZ)》源码移植到 Minecraft 1.12.2，继承上游 **GPL-3.0**；本仓库的移植代码、修复与兼容层同样按 GPL-3.0 开源，完整协议见根目录 `LICENSE`。

- **上游美术资源（CC BY-NC-ND 4.0）**：随上游 TaCZ 沿用的贴图、模型、动画、音效、图标等资产，版权归上游 TaCZ Team，按 CC BY-NC-ND 4.0 共享：须署名、仅限非商业用途、不得演绎后再分发。**代码与美术资产分别授权**——GPL-3.0 只覆盖代码，不授予美术资源复用权；本移植未用于商业用途。
- **原创资产（版权保留）**：自杀式 / FPV 无人机、区块加载器、防弹衣、手雷等由维护者原创的模型、贴图、图标、界面、合成方案与文案，随模组按 GPL-3.0 分发，但不得剥离抠取单独搬运或商用、不得去除署名、不得冒充上游官方内容。
- **第三方组件**：luaj / joml / commons-math3（shade 进 jar，各按原始协议），以及 MixinBooter、Forgelin、JEI 等运行期前置 / 软依赖，版权归各自作者。
- **外部枪包**：游戏目录 `tacz/` 下玩家自行放入的枪包资源，版权归对应枪包作者，不在本仓库授权范围内。

> 完整资产归属、逐项模型 / 贴图路径、第三方依赖版本与协议、音效 / 字体清单，见 [ASSETS.md](./docs/ASSETS.md)。

### 安全说明

本模组为开源项目，源码在本仓库可逐行核对，**不包含**远程下载执行外部代码、窃取账号凭据、修改系统启动项 / 注册表或后台联网上报等行为。jar 内 shade 的 luaj / joml / commons-math3 为公开开源库；静态扫描对文件 IO、反射、动态脚本执行、临时文件清理的启发式命中来自这些依赖，**不代表本模组存在恶意行为**。模组内唯一的浏览器跳转（`Desktop.browse`）仅在枪匠台由玩家手动确认后触发，用于打开枪包作者链接，不会自动下载。

### AI 辅助开发声明

本项目部分 Bug 修复（包括 Mixin 失效修复、后坐力重构等）在开发过程中使用了 AI 工具（豆包）进行代码分析、提供修改思路和代码片段辅助。所有 AI 提供的代码和修改方案，均由维护者（wssessapple-ux）在游戏内实测验证通过后才合并到官方版本；核心移植架构和最终版本发布由人工完成。

> 项目目前处于**低频维护**阶段：学业期间更新较慢，但会持续处理社区反馈和关键 bug 修复；寒暑假期间会有集中更新。感谢理解与支持。

## 贡献者

- [KasumiNova](https://github.com/KasumiNova)：上游 TACZ-Legacy 原始仓库作者
- [wssessapple-ux](https://github.com/wssessapple-ux)：Minecraft 1.12.2-Forge 构建发行者
- **BH_wueif**：为本版修复提供了思路参考（Mixin 失效、后坐力）
- **DragoWolfHunter**：反馈了子弹重力异常（霰弹枪射程问题），协助定位了物理引擎参数
- **[lac114514](https://github.com/lac114514)**：提交了首条高质量 Issue，精准反馈了扩容弹夹、换弹逻辑及第三人称渲染等多项核心 Bug
- **笨狐狸**：首席测试工程 / 核心 QA，自 0.4.0 早期开发阶段加入，极限压测并定位了高射速空枪、加特林过热假子弹、爆炸配件贴脸自伤、开火 / 瞄准疾跑拦截逻辑等多项底层状态机漏洞，直接推动了底层逻辑重构
- **[zsjs110110-cpu (真·转瞬即逝)](https://github.com/zsjs110110-cpu)**：独立完成 PlayerAnimator 1.12.2 的反向移植（MIT 协议），为本模组提供了关键的底层第三人称骨骼动画支持
- **[aefawgawga](https://github.com/aefawgawga)**：多次反馈第三人称问题，为第三人称动画打下基础
- **[Greenball233](https://github.com/Greenball233)**：贡献了枪匠台材料 `partial_nbt` 子集匹配与组合 ingredient（`AnyIngredient`）实现，已并入本仓库
- **[羽毛球awa](https://center.mcmod.cn/88373/)**：反馈了瞄具 ocular 部件渲染异常、多部件实体无敌帧、弹速异常、配方 NBT 兼容与交互按键无效等问题，协助定位了 EMX 枪包的多项适配缺陷
