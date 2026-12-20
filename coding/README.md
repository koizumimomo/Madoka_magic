# 魔法少女小圆 · Minecraft 模组

> 当前入口文档：[项目总览](docs/项目总览.md) · [开发交接](docs/开发交接.md) · [魔女待办](docs/魔女待办.md) · [咒具设计](docs/咒具设计.md)
> 历史设计/已完成记录在 [docs/archive](docs/archive/README.md)。

以灵魂宝石、污秽与魔女结界为核心的 Minecraft 独立模组（MC 1.20.1 / Forge 47.4.10 / Java 17，modid `madoka_magic`，当前 `1.0.13`）。
**硬依赖只有 GeckoLib**；Iron's Spells、Curios、JEI、灾变（Cataclysm）与 Alex 的洞穴均为可选/联动，不装也能加载。

当前进度：契约/宝石/污秽/魔女化主循环、四位可玩魔法少女（献身、索取、赎罪、偶像）与各 2 主动技能、50 节点天赋星图（四套主题布局）、咒具合成与 HUD、晶匣合成链、22 个结界维度（16 个主题专属场景，灾变 9 位 + Alex 洞穴 3 位接入）、魔女之夜、偶像主题曲/魔女战 BGM 均已实现。

---

## 1. 环境基线

| 项目 | 当前值 |
| --- | --- |
| Minecraft / Forge | 1.20.1 / 47.4.10（ForgeGradle 6.0） |
| JDK | `D:\jdk17\jdk-17.0.20.1+1`（Java 17） |
| Gradle | 8.14.5（wrapper 管理），缓存 `D:\gradle-home` |
| 工程根目录 | `D:\Mods_create\Madoka_magic\coding`（当前工作树 `.claude\worktrees\madoka-mod-workspace-a088b7\coding`） |
| 整合包部署 | `D:\mc\.minecraft\versions\魔法少女：花与悲叹\mods\madoka_magic-1.0.13.jar` |
| PixelFX 检出 | `D:\Mods_create\Madoka_magic\.pixelfx-tool` |

## 2. 依赖与联动

| 依赖 | 必需性 | 说明 |
| --- | --- | --- |
| GeckoLib 4.8.4 (`8BmcQJ2H:aC5KMoNg`) | **必需** | 实体模型与方块渲染；不要用普通版本号解析 |
| Curios 5.14.1 | 可选 | 咒具栏依赖；主整合包已装 |
| Iron's Spells 'n Spellbooks | 可选（主包不加） | 兼容代码 `compat/IronsCompat` 保留；不装时静默跳过 |
| JEI | 可选 | 祭坛/咒具/晶匣合成信息 |
| Cataclysm / Alex's Caves | 联动模组 | 12 位联动魔女与结界场景，经 `CataclysmCompat` / `AlexCavesCompat` 接入 |
| dummmmmmy（训练假人） | 可选 | 偶像技能假人兼容 + 伤害数字配色注入 |

开发环境若有铁魔法联调需求：`-PwithOptional`；主整合包不装铁魔法。

## 3. 数据驱动

```
src/main/resources/data/madoka_magic/
├─ magical_girls/   角色定义（sacrifice/take/atonement/idol + index）
├─ spells/          技能定义（共 27 个）
├─ passive_trees/   50 节点星图与四套主题布局
├─ curse_effects/   咒具被动（当前 3 份）
├─ curse_stacks/    叠层型咒具（the_harbinger）
├─ damage_type/     自定义伤害类型（magic_burst / curse_debt / familiar_link）
├─ dimension/       22 个结界维度 + witch_idol
├─ recipes/         祭坛仪式、契约、祈愿、咒具（含升级）
├─ advancements/    成就
└─ visuals/         魔女样式、配色与光环
```

字段与扩展步骤见 [docs/数据驱动说明.md](docs/数据驱动说明.md)。加角色/技能大致只需补 JSON、资源与必要的行为实现，不必改注册框架。

## 4. 常用命令

```powershell
Set-Location -LiteralPath 'D:\Mods_create\Madoka_magic\coding'
$env:JAVA_HOME = 'D:\jdk17\jdk-17.0.20.1+1'
$env:GRADLE_USER_HOME = 'D:\gradle-home'
.\gradlew.bat build --offline
.\gradlew.bat compileJava processResources --offline
.\gradlew.bat runClient --offline
```

- `build` 产物在 `coding/build/libs/madoka_magic-1.0.13.jar`。
- 覆盖整合包 jar 前请确认没有 Java/Minecraft 进程占用。
- PixelFX 脚本示例：`node tools/render-idol-fx.mjs D:\Mods_create\Madoka_magic\.pixelfx-tool <preview.png>`。

## 5. 目录结构

```
coding/
├─ build.gradle / gradle.properties / settings.gradle
├─ src/main/java/io/madoka/magic/
│  ├─ MadokaMagic.java          主入口
│  ├─ block/                    祭坛、展示环、人鱼舞台等方块
│  ├─ client/                   界面、HUD、渲染、粒子、偶像演出、BGM
│  ├─ compat/                   灾变 / Alex 洞穴 / 铁魔法 / Curios / JEI 兼容
│  ├─ data/                     玩家数据、角色/技能加载、星图、咒具定义
│  ├─ dimension/                结界维度、场景生成与各主题场景类
│  ├─ entity/                   魔女、使魔、首领战斗与结界入口
│  ├─ event/                    污染、变身、伤害、传送、事件监听
│  ├─ item/                     契约、悲叹之种、魔女之吻、咒具、武器
│  ├─ network/                  协议 26 的网络消息
│  ├─ registry/                 物品/方块/实体/粒子/声音/属性注册
│  ├─ ritual/                   祭坛配方
│  ├─ space/                    灵魂宝石空间（晶匣）
│  └─ spell/                    技能实现、被动、咒具效果、伤害类型
├─ src/main/resources/
│  ├─ data/madoka_magic/        数据包（见上）
│  └─ assets/madoka_magic/      模型、贴图、粒子、音效、语言、视觉样式
├─ tools/                       PixelFX 渲染脚本与辅助工具
├─ docs/                        当前文档 + archive/ 历史归档
└─ run/                         开发运行目录
```

## 6. 当前重点

1. **其他魔女结界**：补齐剩余 6 个原创场景并充实已完成场景细节（见 [docs/魔女待办.md](docs/魔女待办.md)）。
2. **新版咒具**：按 [docs/咒具设计.md](docs/咒具设计.md) 实装 23 个主题的三阶效果（含新增悼亡花环与终幕齿轮）。
3. **偶像魔女**：专属内容暂缓，先把其他结界做完。
4. **成神线与魔兽**、**奇迹礼装**：待设计实现。
5. **整合包**：探索/跑图奖励与阶段解锁待补（见 [docs/整合包扩展方案.md](docs/整合包扩展方案.md)）。

## 7. 编码与资源约定

- `gradle.properties` 中中文使用 `\uXXXX` 转义；`build.gradle` 已为 `processResources` 指定 UTF-8。
- 网络协议变更时递增 `MadokaNetwork.PROTOCOL`（当前 `26`），客户端服务端需同版本。
- 像素画、粒子、图标、符文优先使用 PixelFX（`tools/*.mjs`）；中文资源保持 UTF-8。
- 不自动提交构建产物、`.tmp/`、`.pixelfx-tool/`、测试截图与临时脚本。
