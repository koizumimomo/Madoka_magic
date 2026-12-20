# 悼亡结界场景（WitherBarrierScene）实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为 theme `wither` 实现专属结界场景：下沉灰烬盆地、断裂台地、碎石主路和中央圆形墓台竞技场。

**Architecture:** 新增 `dimension/WitherBarrierScene.java` 负责场景生成与地面判定；`BarrierScenes` 负责分发与入口回退；`WitchFamiliars` 增加场景感知的使魔环半径；`MourningWitchCombat` 改用场景地面判定生成凋零玫瑰；客户端增加灰烬粒子。整场景用世界 seed 派生、幂等构建，旧存档遭遇保持旧入口。

**Tech Stack:** Java 17、Minecraft Forge 1.20.1、Gradle 8.14.5。

**Spec:** `coding/docs/superpowers/specs/2026-12-09-wither-barrier-scene-design.md`

## Global Constraints

- 本工程没有单元测试/GameTest 源集；每个任务的验证是 `.\gradlew.bat build --offline` 加进游戏实测，不新增测试框架。
- 不自动 commit；所有改动留在工作区，提交等用户确认。
- 场景方块写入统一用 `Block.UPDATE_CLIENTS`；生成前先预加载场景范围区块。
- 确定性：布局只依赖世界 seed、维度 id 与固定常量，不使用 `level.random`。
- 幂等标记：`anchor.offset(0, 9, 0)` 放 `CRYING_OBSIDIAN`；`isBuilt` 只认它。
- 不改其他主题的场景和使魔行为；wither 之外 `familiarRingRadius` 保持 12。
- 旧存档已有 wither 遭遇但不满足 `isBuilt` 时，入口必须回退到旧的 `arena.offset(0,0,-16)` + 高度图逻辑，不能把玩家传到未建场景。
- 设计细节以 spec 为准；本计划只固定实现所需的类、签名、坐标和方块。

## Review Focus

- **旧存档回退**：已有 encounter 但没有新场景时，玩家不能掉进未建的出生台。Task 1 的 `entryPoint` 检查。
- **裂口跌落**：玩家掉进 2–4 格裂口后要有 y=4 的灰烬底可站，且能走回主路。Task 1 的底部与支撑柱。
- **玫瑰落点**：玫瑰只能长在实心场景地面上，不能悬空或长在装饰/路面上。Task 3 的 `isPlantableGround` 与排除区。
- **使魔站位**：使魔不能生成在竞技场内或虚空里。Task 3 的半径 25 + 北侧走廊排除 + 高度图。
- **生成开销**：场景一次性构建不能把服务器卡死；台地只铺顶部 3 层、底部 1 层，并预加载区块。Task 1 与 Task 5 的实测。

---

### Task 1: 场景骨架、地形、主路与竞技场

**Files:**
- Create: `coding/src/main/java/io/madoka/magic/dimension/WitherBarrierScene.java`
- Modify: `coding/src/main/java/io/madoka/magic/dimension/BarrierScenes.java`（`hasScene`、`apply`、`entryPoint`）

**Interfaces:**
- Consumes: `ModBlocks.BARRIER_FLOORS.get("wither")`、`BarrierTreeEntity`（Task 2 才用）、`WitchTypes.WITHER`。
- Produces:
  - `WitherBarrierScene.THEME = "wither"`
  - `WitherBarrierScene.playerPoint(BlockPos anchor) -> BlockPos`
  - `WitherBarrierScene.isBuilt(ServerLevel level, BlockPos anchor) -> boolean`
  - `WitherBarrierScene.apply(ServerLevel level, BlockPos anchor, long seed) -> void`
  - `WitherBarrierScene.isPlantableGround(ServerLevel level, BlockPos below) -> boolean`
  - `WitherBarrierScene.isRoseExcluded(BlockPos anchor, BlockPos pos) -> boolean`
  - `BarrierScenes` 对 wither 分发与入口回退。

**坐标常量（相对 arena anchor）：**
- `BOTTOM_Y = 4`
- `ARENA_Y = 10`
- `ARENA_RADIUS = 20`
- `APRON_RADIUS = 27`
- `SPAWN_OFFSET = 96`
- `SPAWN_Y = 12`
- `WALL_TOP = ARENA_Y + 3`

- [ ] **Step 1: 创建 `WitherBarrierScene` 的常量与入口**

写入类骨架：`THEME`、上述常量、`MARKER = Blocks.CRYING_OBSIDIAN`、`FLOOR`（wither 拼贴地板）、`public static BlockPos playerPoint(BlockPos anchor)` 返回 `anchor.offset(0, SPAWN_Y + 1, -SPAWN_OFFSET)`、`public static boolean isBuilt(ServerLevel level, BlockPos anchor)` 检查 `anchor.offset(0, ARENA_Y - 1, 0)` 是否为 `MARKER`。

- [ ] **Step 2: 实现 `apply` 的构建顺序**

`apply` 结构固定为：若 `isBuilt` 返回；先预加载 `x ∈ anchor.x ± 48`、`z ∈ anchor.z - 100 .. anchor.z + 32` 的区块；再依次 `buildBase`、`buildFractures`、`buildSpawn`、`buildRoute`、`buildArena`、`decorate`（本任务 `decorate` 为空方法）；最后写 marker。seed 用 `level.getSeed() ^ level.dimension().location().hashCode() * 31L ^ 0x57495448L`。

- [ ] **Step 3: 实现底部灰烬地与断裂台地**

`buildBase` 在 y=4 铺一层，x ±48、z -100..+32；方块按 `hash(seed,x,z)` 在 `SOUL_SOIL`、`GRAVEL`、`BLACKSTONE`、`TUFF` 间选。`buildFractures` 用 12×12 网格：每格高度 `8 + (int)(hash(seed,gx,gz) * 4)`（8–11），只放顶部 3 层（h、h-1、h-2），格内边缘 1 格按 hash 跳过形成缺口；跳过距 anchor ≤ 31 的区域、主路走廊（`Math.abs(x - routeX(dz)) <= 4 && dz >= -90 && dz <= -27`）和出生台 15×15 区域。

- [ ] **Step 4: 实现出生台与主路**

`buildSpawn`：13×13，中心 `anchor.offset(0, 0, -96)`，顶面 y=12 用 `DEEPSLATE_TILES`，下面 y=11 用 `COBBLED_DEEPSLATE`，四角与边缘按 hash 缺失；中心 3×3 支撑柱从 y=4 到 y=10；南缘 z=-90 放两根 4 高断柱（x=±4），顶上一盏 `SOUL_LANTERN`；旁边放一块残碑和一堆灰。`buildRoute`：dz 从 -90 到 -27，宽 5；中线 `routeX(dz) = (int)Math.round(Math.sin((dz + 96) * Math.PI / 69.0) * 6)`；路面高度 `dz >= -78 ? 10 : 10 + (int)Math.ceil((-78 - dz) / 6.0)`；材质在 `GRAVEL`、`COBBLED_DEEPSLATE`、`CRACKED_DEEPSLATE_TILES` 间按 hash 选，边缘用 `DEEPSLATE_TILES`；每 8 格在中线下方从 y=4 到路面-1 放支撑柱。

- [ ] **Step 5: 实现竞技场**

`buildArena`：圆形半径 20、y=10 用 `FLOOR`；半径 20–27 的窄环用 `DEEPSLATE_TILES`/`GRAVEL` 混铺，供使魔站位；半径 20.5–21.5、y=11..13 砌矮墙，北向 `dz <= -18 && Math.abs(dx) <= 3` 留 5 宽缺口，墙顶 y=13 用 `CHISELED_POLISHED_BLACKSTONE`，每 8 格在 y=12 放 `SOUL_LANTERN`；半径 17–19 每 45° 放一根残柱（2–6 高，跳过北向缺口附近），用 `POLISHED_BLACKSTONE`、`CHISELED_POLISHED_BLACKSTONE`、`CRACKED_POLISHED_BLACKSTONE_BRICKS`；中心 3×3 `CHISELED_POLISHED_BLACKSTONE`，半径 8 一圈 `CRACKED_POLISHED_BLACKSTONE_BRICKS`。

- [ ] **Step 6: 实现地面判定与玫瑰排除区**

`isPlantableGround` 返回 `true` 当 `below` 的方块属于集合：wither 拼贴地板、`DEEPSLATE`、`DEEPSLATE_TILES`、`CRACKED_DEEPSLATE_TILES`、`COBBLED_DEEPSLATE`、`BLACKSTONE`、`POLISHED_BLACKSTONE`、`POLISHED_BLACKSTONE_BRICKS`、`CRACKED_POLISHED_BLACKSTONE_BRICKS`、`TUFF`、`GRAVEL`、`SOUL_SOIL`、`SOUL_SAND`、`BASALT`、`SMOOTH_BASALT`。`isRoseExcluded(anchor, pos)` 返回 `true` 当位置在主路走廊（`Math.abs(pos.x - (anchor.x + routeX(pos.z - anchor.z))) <= 4 && pos.z - anchor.z >= -90 && pos.z - anchor.z <= -27`）或出生台 15×15 内。

- [ ] **Step 7: 接入 `BarrierScenes`**

`hasScene` 加 `WitherBarrierScene.THEME.equals(theme)`；`apply` 在 `hasScene` 之后、seed 计算之前分发 `WitherBarrierScene.apply(level, anchor, seed)` 并 return；`entryPoint` 在 mermaid/ignis/ender/amethyst 判定之后加：`if (WitherBarrierScene.THEME.equals(theme) && WitherBarrierScene.isBuilt(level, arena)) return WitherBarrierScene.playerPoint(arena);`。

- [ ] **Step 8: 编译验证**

Run: `.\gradlew.bat build --offline`
Expected: BUILD SUCCESSFUL，无新增编译错误。

- [ ] **Step 9: 进游戏检查**

用创造栏 `test_witch_portal` 选择 wither 开门，确认：出生台可站、主路可走到竞技场、竞技场地面是 wither 地板、矮墙北口对齐主路、旧存档 encounter 仍从旧入口进入。

---

### Task 2: 近景装饰与远景残迹

**Files:**
- Modify: `coding/src/main/java/io/madoka/magic/dimension/WitherBarrierScene.java`

**Interfaces:**
- Consumes: `BarrierTreeEntity.spawn(ServerLevel, BlockPos, float)`；Task 1 的 `apply` 调用点。
- Produces: `private static void decorate(ServerLevel level, BlockPos anchor, long seed)` 的完整实现。

- [ ] **Step 1: 实现枯树**

在 `decorate` 里放 6–8 株 `BarrierTreeEntity`，位置固定在 anchor 周围（示例：`(-34,-55)`、`(-28,-20)`、`(30,-40)`、`(38,0)`、`(-36,18)`、`(26,24)`、`(-18,30)`、`(44,-70)`），用 `level.getHeight(MOTION_BLOCKING_NO_LEAVES, x, z)` 取地面，跳过距 anchor < 22 或落在主路/出生台上的位置，yaw 用 `hash(seed,x,z) * 360`。

- [ ] **Step 2: 实现残碑、乌鸦像与灰堆**

残碑 10–14 根：1×1 柱，3–6 高，`CHISELED_POLISHED_BLACKSTONE` 顶、`CRACKED_DEEPSLATE_TILES`/`POLISHED_BLACKSTONE_BRICKS` 身；乌鸦像 3–4 座：2×2 黑石底座、2 高煤块身体、1 块头、`POLISHED_BLACKSTONE_WALL` 喙、两侧 `BLACKSTONE_STAIRS` 翅；灰堆 8–10 处：3×3×1–2 的 `GRAVEL`/`TUFF`，顶上 `DEAD_BUSH`。全部按 hash 选点，避开竞技场内圈（距 anchor < 22）和主路。

- [ ] **Step 3: 实现远景残墙**

在 `(-42, 8)` 和 `(36, 18)` 附近各砌一段 10–14 长、8–12 高的 `DEEPSLATE_BRICKS`/`CRACKED_DEEPSLATE_BRICKS`/`DEEPSLATE_TILES` 断墙，顶部按 hash 缺块；不做 PNG 面片。

- [ ] **Step 4: 补光**

在竞技场墙柱、出生台断柱和主路中段放少量 `SOUL_LANTERN`（每个位置先确认下方是实心方块）；竞技场中心不加光源。

- [ ] **Step 5: 编译与实机检查**

Run: `.\gradlew.bat build --offline`；进游戏确认装饰不挡主路、不进竞技场战斗区、枯树不浮空、乌鸦像可辨认。

---

### Task 3: 凋零玫瑰与使魔站位

**Files:**
- Modify: `coding/src/main/java/io/madoka/magic/entity/MourningWitchCombat.java`
- Modify: `coding/src/main/java/io/madoka/magic/faction/WitchFamiliars.java`
- Modify: `coding/src/main/java/io/madoka/magic/dimension/BarrierScenes.java`

**Interfaces:**
- Consumes: `WitherBarrierScene.isPlantableGround`、`WitherBarrierScene.isRoseExcluded`（Task 1）。
- Produces:
  - `BarrierScenes.familiarRingRadius(String theme) -> double`（wither=25，其他=12）
  - `BarrierScenes.familiarPositionAllowed(String theme, BlockPos arena, int x, int z) -> boolean`

- [ ] **Step 1: 玫瑰改到场景地面**

`MourningWitchCombat.ROSE_SCATTER_RADIUS` 改为 40；`plantRoses` 尝试次数改为 `ROSE_COUNT * 16`；把 `!level.getBlockState(flower.below()).is(floor)` 替换为 `!WitherBarrierScene.isPlantableGround(level, flower.below())`；在候选点确认后加 `if (WitherBarrierScene.isRoseExcluded(anchor, flower)) continue;`；删除不再使用的 `floor` 变量与 `ModBlocks` import。

- [ ] **Step 2: 使魔环半径与排除**

`BarrierScenes` 加 `familiarRingRadius`（wither 25，其他 12）与 `familiarPositionAllowed`（wither 时跳过 `Math.abs(x - arena.getX()) <= 4 && z < arena.getZ() - 8` 的北侧主路走廊；其他主题返回 true）。`WitchFamiliars.spawn` 把硬编码 12 改为 `BarrierScenes.familiarRingRadius(theme)`，在算出 x/z 后加 `if (!BarrierScenes.familiarPositionAllowed(theme, arena, x, z)) continue;`。

- [ ] **Step 3: 编译与实机检查**

Run: `.\gradlew.bat build --offline`；进游戏确认玫瑰散布在竞技场、台地顶面和底部灰烬地上，不悬空、不长在主路/出生台；使魔在竞技场外墙外的窄环上，少数落在裂口底部也能接受。

---

### Task 4: 客户端灰烬粒子

**Files:**
- Create: `coding/src/main/java/io/madoka/magic/client/WitherAmbience.java`
- Modify: `coding/src/main/java/io/madoka/magic/client/ClientEvents.java`

**Interfaces:**
- Consumes: `MadokaDimensions.witchLevel(WitchTypes.WITHER)`、`ParticleTypes.ASH`、`ParticleTypes.WHITE_ASH`。
- Produces: `WitherAmbience.tick(Minecraft client) -> void`。

- [ ] **Step 1: 实现 `WitherAmbience.tick`**

当 `client.level == null`、`client.player == null` 或维度不是 wither 时 return；否则每 3 tick 有 1 次机会在玩家周围 ±10 格、y +2..+8 生成 1–2 个 `ASH` 或 `WHITE_ASH`，速度 `(0.01, -0.02, 0.01)`。不播放声音。

- [ ] **Step 2: 接入客户端 tick**

在 `ClientEvents.onClientTick` 的 `event.phase == END` 分支末尾调用 `WitherAmbience.tick(client)`。

- [ ] **Step 3: 编译与实机检查**

Run: `.\gradlew.bat build --offline`；进 wither 结界确认灰烬粒子持续、不过密、不影响其他维度。

---

### Task 5: 最终验证与文档同步

**Files:**
- Modify: `coding/docs/魔女待办.md`
- Modify: `coding/docs/开发交接.md`
- Modify: `coding/docs/文件索引.md`
- Modify: `交接文档-仓库.md`
- Modify: `交接文档.md`
- Modify: `coding/README.md`

**Interfaces:**
- Consumes: 前面所有任务。
- Produces: 文档中的场景计数从 6/22 更新为 7/22，剩余 15 个；`WitherBarrierScene` 加入文件索引。

- [ ] **Step 1: 全量构建**

Run: `.\gradlew.bat build --offline`
Expected: BUILD SUCCESSFUL。若出现既有 Curios/JEI 警告，忽略；只看退出码与 ERROR。

- [ ] **Step 2: 进游戏完整走查**

用测试传送门开 wither：出生台 → 主路 → 北口 → 竞技场；检查矮墙缺口、残柱、枯树、乌鸦像、玫瑰、使魔、凋零首领、凋零玫瑰种植、掉落物不落虚空、出口门位置、旧存档回退。

- [ ] **Step 3: 更新文档**

把 `魔女待办.md` 的结界条目改为「已完成 7 个，缺 15 个」，把 wither 从缺口中移到已完成并写上 `WitherBarrierScene`；`开发交接.md` 的现状核对改为 7/22；`文件索引.md` 的 dimension 表加 `WitherBarrierScene.java`；两份根交接文档与 README 的计数同步。

- [ ] **Step 4: 不提交，汇报结果**

`git status` 确认只改了预期文件；不 commit。汇报构建结果、进游戏检查结果、未覆盖项（远景面片渲染、环境音）。

---

## Self-Review

- Spec coverage: 目标、地形、主路、出生台、竞技场、装饰、玫瑰、使魔、灰烬粒子、旧存档回退、验证均有对应任务。
- Step scan: 每个步骤给出文件、签名、坐标或方块；`decorate` 的具体位置留给实现按实机调，符合 spec 的「留给实现」。
- Type consistency: `WitherBarrierScene` 的 `THEME`/`isBuilt`/`playerPoint`/`isPlantableGround`/`isRoseExcluded` 在 Task 1 定义，Task 1 与 Task 3 使用同名；`BarrierScenes.familiarRingRadius`/`familiarPositionAllowed` 在 Task 3 定义并使用。
- Review Focus: 五个失败模式分别落到 Task 1（旧存档、跌落、性能）、Task 3（玫瑰、使魔）的检查步骤。
- Proportion: 计划只固定接口、坐标和方块，不写完整方法体。
