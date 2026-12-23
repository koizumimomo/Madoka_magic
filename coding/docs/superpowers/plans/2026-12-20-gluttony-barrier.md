# 变形的魔女结界「巨胶之胃」Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为变形魔女 `gluttony` 落地封闭式胃腔结界「巨胶之胃」与 5 组模仿召唤招式，接通延迟 Boss、使魔、二阶段变化、出口和读档，并加入牙齿门 GeckoLib 道具。

**Architecture:** 场景用静态方块搭建（`GluttonyBarrierScene`），经 `BarrierScenes` 接入现有场景生命周期；Boss 侧新增包内 `GluttonyMimicCombat`，复用现有 `WitchCast` 预警/命中几何与 `QuintetWitchVisuals` + 三个 GeckoLib 模型渲染器，通过 `GluttonyWitchEntity` 的同步 cast 字段推到客户端。牙齿门用现有 `BarrierPropEntity` 管线加一套 geo/贴图资源。

**Tech Stack:** Java 17 / Forge 1.20.1 / GeckoLib 4.8.4 / Gradle（离线构建）。

**Spec:** `coding/docs/superpowers/specs/2026-12-20-gluttony-barrier-design.md`

## Global Constraints

- 模组版本保持 `1.0.13`；`coding/` 为 Gradle 根目录。
- 结界维度平坦层：y=0 基岩、y=1..2 绿色陶瓦、y=3 `barrier_floor_gluttony`；约定 `FLOOR = 3`，实体站立面 y=4；锚点 `anchor.y = 0`。
- 胃腔可战斗地面（y=3）必须齐平，半径 28；`COMBAT_RADIUS = 26.0`；任何新装饰不得抬高战斗区地面或在 r ≤ 25 内放实体障碍。
- 场景内不得出现其他魔女主题的道具（唯一新道具是 `teeth_gate`）。
- 结界内玩家不可破坏方块、爆炸不破坏方块；场景只用普通方块与标记块，无新方块注册。
- 不改变既有 5 位魔女（梳妆/救济/胡桃夹子/武旦/人鱼）招式行为与配置默认值；只做 owner / 渲染参数类型泛化。
- 构建验证命令（项目无自动化测试，编译即自动检查）：在 `coding/` 下执行
  `export JAVA_HOME="D:/jdk17/jdk-17.0.20.1+1" && ./gradlew build --offline`，期望 `BUILD SUCCESSFUL`。
- 不要自动 git commit / push，除非用户要求。

## Review Focus

- 读档/重进时模仿正在施法：恢复后不卡死、不重复触发半血（由 Task 4 的 `save/load` 与 `splitUsed` 持久化覆盖）。
- 半血瞬间模仿正在前摇/施法：必须立即取消并同步清空客户端预警（Task 4 `split()` 先于 `mimic.tick` 且 `cancelOnSplit`）。
- 玩家退到走廊（胃腔外）再回来：Boss 不在胃腔外空放范围技，模仿起手/维持使用同一 `inside()` 判定（Task 4）。
- 未装灾变 / Alex 洞穴：延迟 Boss 仍能在 gluttony 结界生成 Boss 与史莱姆，不报错（Task 1）。
- 刀叉/箭矢 owner 泛化后，原梳妆魔女与救济魔女的攻击仍只命中本场遭遇访客（Task 3）。

---

### Task 1: 巨胶之胃场景与延迟 Boss 接线

**Files:**
- Create: `coding/src/main/java/io/madoka/magic/dimension/GluttonyBarrierScene.java`
- Modify: `coding/src/main/java/io/madoka/magic/dimension/BarrierScenes.java`
- Modify: `coding/src/main/java/io/madoka/magic/entity/WitchPortalEntity.java`
- Modify: `coding/src/main/java/io/madoka/magic/faction/WitchFamiliars.java`

**Interfaces:**
- Consumes: `RelicCourt.Mason`（`put/box/prop`）、`BarrierPropEntity.spawn`、`ModBlocks.BARRIER_FLOORS`、`MadokaSavedData`、`WitchFamiliars.ENCOUNTER_TAG`。
- Produces（`GluttonyBarrierScene`，public final，`dimension` 包）：
  - `public static final String THEME = WitchTypes.GLUTTONY;`
  - `static final double COMBAT_RADIUS = 26.0D;`
  - `static boolean isBuilt(ServerLevel level, BlockPos anchor)` — 检查 `entry(anchor).below()` 是否为标记块 `Blocks.GREEN_GLAZED_TERRACOTTA`。
  - `static void apply(ServerLevel level, BlockPos anchor)` — 幂等建造走廊、胃腔、骨肋穹顶、膜窗、胶池、装饰；入口脚下放标记块；在 `anchor.offset(0, FLOOR + 1, -30)` 调 `BarrierPropEntity.spawn(level, pos, "teeth_gate", yaw)`（yaw 使牙门朝北；Task 2 提供资源）。
  - `static BlockPos entry(BlockPos anchor)` → `anchor.offset(0, FLOOR + 1, -56)`。
  - `static BlockPos center(BlockPos anchor)` → `anchor.offset(0, FLOOR + 1, 0)`。
  - `static boolean inside(BlockPos anchor, Vec3 pos)` — 水平距中心 ≤ 26 且 `pos.y >= FLOOR + 0.5 && pos.y <= FLOOR + 26`。
  - `static BlockPos trigger(BlockPos anchor, Vec3 player)` — `inside` 为真返回 `center(anchor)`，否则 null。
  - `static void onSplit(ServerLevel level, BlockPos anchor)` — 幂等二阶段换块（胶池 r6..10 扩为 `LIME_STAINED_GLASS`/`SHROOMLIGHT`，r<6 池面换 `YELLOW_STAINED_GLASS`，膜窗内侧 `SHROOMLIGHT` 换 `OCHRE_FROGLIGHT`；不触碰入口标记格 `(0,3,-56)`）。

- [ ] **Step 1: 创建 `GluttonyBarrierScene` 骨架与全部场景几何**

按 Spec「场景设计」小节实现（局部坐标 `anchor.offset(...)`；`FLOOR=3`，站立面 y=4）：
  - 食道走廊 z -58..-30、x -3..3、净高 y 4..10，地板 `barrier_floor_gluttony`，墙/顶 `GREEN_TERRACOTTA` / `MOSS_BLOCK` / `PACKED_MUD`，沿墙每 6 格嵌 `LIME_STAINED_GLASS`+`SHROOMLIGHT` 小灯。
  - 胃腔 r ≤ 28 平地（y=3）：中央胶池 r ≤ 6 为 y=3 `LIME_STAINED_GLASS` + y=2 `SHROOMLIGHT`；r 6..10 `MOSS_BLOCK`/`GREEN_TERRACOTTA` 交错环；r 10..28 以 `ModBlocks.BARRIER_FLOORS.get("gluttony")` 为主，确定性哈希铺放射褶皱（`LIME_TERRACOTTA`/`MOSS_BLOCK`）并均匀嵌 `OCHRE_FROGLIGHT`/`SHROOMLIGHT` 于 y=3。
  - 胃壁壳 r 28..31，内壁高度 `FLOOR + round(18 * sqrt(max(0, 1 - (r/34)^2)))`；北侧（z -31..-28、x -3..3、y 4..10）留通走廊的开口；8 个等角度膜窗（`LIME_STAINED_GLASS` 竖条 + 内侧 `SHROOMLIGHT`）；6 条 `BONE_BLOCK` 骨肋半椭圆拱贴壳内侧 1~2 格；顶心 r ≤ 6 的 `LIME_STAINED_GLASS` 平天窗 + 其上/周围 `SHROOMLIGHT`；墙根 r≈26 处 4 组 `OCHRE_FROGLIGHT`+`LIME_STAINED_GLASS` 发光囊。
  - `onSplit` 按 Interfaces 描述实现；需能被重复调用（只换块，不改高度/碰撞）。

- [ ] **Step 2: 接入 `BarrierScenes`**

修改点（保持现有主题行为不变）：
  - `hasScene(theme)` 与 `hasDelayedBoss(theme)` 加入 `GluttonyBarrierScene.THEME.equals(theme)`。
  - `delayedBossPoint` 开头加：`if (GluttonyBarrierScene.THEME.equals(theme)) return GluttonyBarrierScene.trigger(arena, player);`
  - `apply` 加分支：`if (GluttonyBarrierScene.THEME.equals(theme)) { GluttonyBarrierScene.apply(level, anchor); return; }`
  - `hasEnclosedArena(level, arena, theme)` 加：`|| GluttonyBarrierScene.THEME.equals(theme) && GluttonyBarrierScene.isBuilt(level, arena)`；`enclosedArenaPoint` 加 `GluttonyBarrierScene.center(arena)` 分支。
  - `fixedExitPoint` 加：`if (GluttonyBarrierScene.THEME.equals(theme) && GluttonyBarrierScene.isBuilt(level, arena)) return GluttonyBarrierScene.center(arena);`
  - `entryPoint` 加 gluttony 分支，**必须放在末尾 `if (hasEnclosedArena(level, arena, theme)) return AmethystCrabBarrierScene.playerPoint(arena);` 之前**：
    `if (GluttonyBarrierScene.THEME.equals(theme) && GluttonyBarrierScene.isBuilt(level, arena)) return GluttonyBarrierScene.entry(arena);`

- [ ] **Step 3: 延迟 Boss 支持（`WitchPortalEntity.trySpawnPendingBoss`）**

按 Spec「接线改动」实现：
  - 不再要求「必须装了灾变或 Alex 洞穴」才处理：仅当 `theme` 既不是 gluttony 也不属于任一 compat 主题时才提前 return。
  - gluttony 分支创建 `Mob boss = ModEntities.GLUTTONY_WITCH.get().create(level);`，`addEncounterBoss(level, boss, point, 180.0F, id)` 成功后 `saved.markBossSpawned(id)` 并调用 `WitchFamiliars.spawn(level, encounter.arena(), encounter.theme(), id)`；洞穴/灾变分支保持原逻辑。注意 `point` 是 Trigger 返回的 `center(anchor)`（已含 y=4）。

- [ ] **Step 4: 使魔生成高度（`WitchFamiliars.spawn`）**

把 y 计算改为：
  `boolean enclosed = BarrierScenes.hasEnclosedArena(level, arena, theme);`
  `int y = mermaidStage != null ? mermaidStage.getY() : enclosed ? BarrierScenes.enclosedArenaPoint(arena, theme).getY() : level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);`

- [ ] **Step 5: 构建验证**

Run: `export JAVA_HOME="D:/jdk17/jdk-17.0.20.1+1" && ./gradlew build --offline`
Expected: `BUILD SUCCESSFUL`。

- [ ] **Step 6: Commit（仅当用户要求提交时）**

```bash
git add coding/src/main/java/io/madoka/magic/dimension/GluttonyBarrierScene.java coding/src/main/java/io/madoka/magic/dimension/BarrierScenes.java coding/src/main/java/io/madoka/magic/entity/WitchPortalEntity.java coding/src/main/java/io/madoka/magic/faction/WitchFamiliars.java
git commit -m "feat: 变形魔女巨胶之胃场景与延迟首领接线"
```

---

### Task 2: 牙齿门 GeckoLib 道具 `teeth_gate`

**Files:**
- Create: `coding/src/main/resources/assets/madoka_magic/geo/teeth_gate.geo.json`
- Create: `coding/src/main/resources/assets/madoka_magic/textures/entity/teeth_gate.png`
- Create: `coding/tools/render-gluttony-teeth.mjs`
- Modify: `coding/src/main/java/io/madoka/magic/entity/BarrierPropEntity.java`
- Modify: `coding/src/main/java/io/madoka/magic/client/renderer/BarrierPropRenderer.java`

**Interfaces:**
- Consumes: `BarrierPropRenderer` 按 `variant` 自动解析 `geo/<variant>.geo.json` + `textures/entity/<variant>.png`；共用的 `animations/barrier_prop.animation.json`。
- Produces: 新 variant `"teeth_gate"`；Task 1 的 `GluttonyBarrierScene.apply` 已按此名生成道具。

- [ ] **Step 1: 生成贴图脚本与贴图**

写 `coding/tools/render-gluttony-teeth.mjs`（纯 Node + zlib 生成 PNG，或沿用仓库 PixelFX 管线），输出 `coding/src/main/resources/assets/madoka_magic/textures/entity/teeth_gate.png`（建议 64×64：骨白牙釉 `#e8e0c8`/`#cdbf9c`、牙龈 `#6f8f5b`/`#4d6b3d`、口腔阴影 `#3a2a2c`、裂纹/污渍亮点）。运行 `node coding/tools/render-gluttony-teeth.mjs` 生成贴图并检查 PNG 可打开。

- [ ] **Step 2: 编写 `teeth_gate.geo.json`**

`format_version: "1.12.0"`，`minecraft:geometry[0].description`: identifier `geometry.teeth_gate`，`texture_width/height: 64`；
单骨骼 `gate`，pivot `[0,0,0]`。方块以道具落点为地面（y=0）围绕开口排布：
  - 开口至少 7 格宽 × 6.5 格高（x -3..3、y 0..6.5 中空）；
  - 左右牙龈柱（x ±3.5..4.5，z -0.8..0.8，y 0..7.5）、上方牙龈拱（y 7..8.3 跨 x -4.5..4.5）；
  - 上排牙（y 从 7 向下，约 6 颗，左右犬齿更长到 y≈5.4）；下排牙（y 从 0 向上，约 6 颗，犬齿到 y≈1.8）；两侧后臼齿块；
  - 所有 cube 使用 `uv` 盒式 UV（`uv: [u, v]`），贴图区域覆盖上述材质。

- [ ] **Step 3: 接线渲染与剔除**

  - `BarrierPropEntity.getBoundingBoxForCulling` 增加 `case "teeth_gate": return new AABB(getX()-5, getY()-0.5, getZ()-2.5, getX()+5, getY()+9, getZ()+2.5);`
  - `BarrierPropRenderer.applyRotations` 的 `case` 列表加入 `"teeth_gate"`；`getBlockLightLevel` 加 `case "teeth_gate" -> 8;`。

- [ ] **Step 4: 构建验证**

Run: `node coding/tools/render-gluttony-teeth.mjs` 然后 `export JAVA_HOME="D:/jdk17/jdk-17.0.20.1+1" && ./gradlew build --offline`
Expected: `BUILD SUCCESSFUL`，jar 内含 `geo/teeth_gate.geo.json` 与 `textures/entity/teeth_gate.png`（可用 `unzip -l` 核对）。

- [ ] **Step 5: Commit（仅当用户要求提交时）**

```bash
git add coding/src/main/resources/assets/madoka_magic/geo/teeth_gate.geo.json coding/src/main/resources/assets/madoka_magic/textures/entity/teeth_gate.png coding/tools/render-gluttony-teeth.mjs coding/src/main/java/io/madoka/magic/entity/BarrierPropEntity.java coding/src/main/java/io/madoka/magic/client/renderer/BarrierPropRenderer.java
git commit -m "feat: 巨胶之胃牙齿门 GeckoLib 道具"
```

---

### Task 3: 施法者 / 弹射物 owner 泛化

**Files:**
- Modify: `coding/src/main/java/io/madoka/magic/faction/WitchFamiliars.java`
- Modify: `coding/src/main/java/io/madoka/magic/entity/LightArrowEntity.java`
- Modify: `coding/src/main/java/io/madoka/magic/entity/CandeloroCutleryEntity.java`
- Modify: `coding/src/main/java/io/madoka/magic/client/renderer/QuintetWitchVisuals.java`
- Modify: `coding/src/main/java/io/madoka/magic/client/renderer/OpheliaDecoyModel.java`

**Interfaces:**
- Produces：
  - `WitchFamiliars.allowsAttack(Entity source, ServerPlayer player)`（public static）：`player.isAlive() && !player.getAbilities().invulnerable && FamiliarVisibility.canWitchTarget(player) && isEncounterVisitor(source, player)`。
  - `LightArrowEntity.fall(ServerLevel level, LivingEntity owner, Vec3 from, double damage)`。
  - `CandeloroCutleryEntity.fire(ServerLevel level, LivingEntity witch, WitchCast cast, int lane, boolean knife)`。
  - `QuintetWitchVisuals.cast(Entity witch, WitchCast cast, double time, double runner)`（`cutleryWarning/cross/atonementLine` 的施法者形参同样改成 `Entity`）。
  - `OpheliaDecoyModel.render(WitchCast cast, double time, double runner, boolean center, PoseStack pose, MultiBufferSource.BufferSource buffers)`。

- [ ] **Step 1: 加公共访客判定并改两个实体 owner 类型**

按 Interfaces 修改：`LightArrowEntity.tick`/`canHitEntity` 用 `getOwner() instanceof LivingEntity owner && owner.isAlive()` 与 `WitchFamiliars.allowsAttack(owner, player)`；`CandeloroCutleryEntity.tick`/`canHitEntity`/`onHitEntity` 同理（`mobProjectile(this, owner)` 仍用 `LivingEntity`）。原 `MadokaWitchEntity` 调用方（`QuintetWitchCombat`、`CandeloroCombat`）无需改动即可编译。

- [ ] **Step 2: 泛化渲染器参数**

`QuintetWitchVisuals` 把 `MadokaWitchEntity` 形参改为 `Entity`（仅 `level().clip(...)` 与 `cast.crossEnd(witch.level(), witch, arm)` 用得到施法者）；`OpheliaDecoyModel.render` 加 `boolean center`，循环 `side ∈ {-1,0,1}`，`side==0` 仅当 `center` 为 true 才画；`WitchArenaVisuals` 现有调用传 `false`。

- [ ] **Step 3: 构建验证**

Run: `export JAVA_HOME="D:/jdk17/jdk-17.0.20.1+1" && ./gradlew build --offline`
Expected: `BUILD SUCCESSFUL`。

- [ ] **Step 4: Commit（仅当用户要求提交时）**

```bash
git add coding/src/main/java/io/madoka/magic/faction/WitchFamiliars.java coding/src/main/java/io/madoka/magic/entity/LightArrowEntity.java coding/src/main/java/io/madoka/magic/entity/CandeloroCutleryEntity.java coding/src/main/java/io/madoka/magic/client/renderer/QuintetWitchVisuals.java coding/src/main/java/io/madoka/magic/client/renderer/OpheliaDecoyModel.java
git commit -m "refactor: 泛化魔女招式施法者与弹射物 owner"
```

---

### Task 4: 变形魔女模仿召唤（5 组招式 + 同步 + 渲染）

**Files:**
- Create: `coding/src/main/java/io/madoka/magic/entity/GluttonyMimicCombat.java`
- Modify: `coding/src/main/java/io/madoka/magic/entity/GluttonyWitchEntity.java`
- Modify: `coding/src/main/java/io/madoka/magic/client/renderer/WitchArenaVisuals.java`
- Modify: `coding/src/main/java/io/madoka/magic/config/MadokaConfig.java`

**Interfaces:**
- Consumes：Task 3 的 `allowsAttack` / 泛化签名；Task 1 的 `GluttonyBarrierScene.{isBuilt,center,inside,onSplit,THEME}`；`WitchCast` 全部几何工具；`MadokaConfig` 现有各魔女数值。
- Produces：
  - `GluttonyMimicCombat(GluttonyWitchEntity witch)`（包内可见）：
    - `boolean tick(ServerLevel level, ServerPlayer target)` — 忙/刚开始模仿返回 true；
    - `void cancelOnSplit(ServerLevel level)`；
    - `boolean interruptWindup(ServerLevel level)`；
    - `void ambient(ServerLevel level)`（空闲氛围粒子/音效）；
    - `void save(CompoundTag tag)` / `void load(CompoundTag tag)`。
  - `GluttonyWitchEntity`：
    - `EntityDataAccessor<CompoundTag> MIMIC_CAST`（`defineSynchedData` 默认空 tag）；`public WitchCast getMimicCast()`、`void setMimicCast(WitchCast cast)`、`onSyncedDataUpdated` 里用 `WitchCast.fromTag` 还原缓存字段；
    - `canFight(LivingEntity)` 改包内可见；新增包内 `boolean splitUsed()`；
    - `interruptWindup()` 先询问 `mimic.interruptWindup(server)`；
    - `split()` 先 `mimic.cancelOnSplit(server)`，再按锚点 `GluttonyBarrierScene.onSplit(server, arena)`（`isBuilt` 时）；
    - `NBT` 增加 `Mimic` 子 tag（`mimic.save/load`）。
  - `MadokaConfig` 新增：`GLUTTONY_MIMIC_INTERVAL`（`gluttony` 段 `mimic_interval`，默认 80，范围 20..600）、`GLUTTONY_MIMIC_FIRST_DELAY`（`mimic_first_delay`，默认 40，范围 0..400）。

- [ ] **Step 1: 新增配置项**

在 `MadokaConfig` 的 `gluttony` 配置段（现有 `gluttony_sweep_radius` / `gluttony_slam_radius` 附近）加入上述两项并初始化。

- [ ] **Step 2: 实现 `GluttonyMimicCombat`**

按 Spec「Boss 模仿召唤」逐条实现：
  - 轮换枚举 `TEA_CUTLERY → ARROW_RAIN → PROCESSION → CLONES → WHEELS`；`turn` 仅整组自然完成/跳过时 +1；`readyAt` 首次 `now + FIRST_DELAY`，之后 `end + mimicInterval()`（`splitUsed ? round(INTERVAL*0.75) : INTERVAL`）。
  - 起手条件：`witch` 与目标都在胃腔（`arenaAnchor` 从 `ENCOUNTER_TAG → MadokaSavedData` 取得；`GluttonyBarrierScene.isBuilt` 时用 `inside(anchor, pos)`，否则退化 `pos` 距 Boss ≤20）；`HUNT` 且在地面且未 bound；忙时 `setDeltaMovement(0, y, 0)`。
  - 中断：目标离开胃腔或 bound → 清 cast、`readyAt = now + mimicInterval()/2`，`turn` 不变；`interruptWindup`：仅 `now < cast.strike()` 时取消并 `readyAt = now + mimicInterval()`，返回是否打断；`cancelOnSplit`：清 cast、`readyAt = now + 120 + 20`，`turn` 不变。
  - 5 组招式严格按 Spec 参数（复用现有 `MadokaConfig` 值；常量 `ARROW_WAVE_INTERVAL=4`、`ARROW_FALL_HEIGHT=11`、`PROCESSION_ROWS=3`、`PROCESSION_SPEED=0.66`、`DASH_HALF_WIDTH=1.25`、`WHEEL_BEATS`、`KNIFE_DELAY=14`）。茶渍落点用向下扫描找地面（参考 `QuintetWitchCombat.findFloor`），不用高度图；`OPHELIA_DASH` 探路 `<3` 时推进 `turn`、`readyAt = now + 10`、清 cast 并视为本 tick 忙。
  - `save/load`：保存 `Turn/ReadyAt/Stage/Rows/Beat/Cast(WitchCast.toTag)/HitIds(UUID list)`；空 tag 读作无 cast。`ambient`：每 20~40 tick 在胶池/胃壁随机 `sendParticles(ITEM_SLIME/BUBBLE, ...)`，每约 100 tick 低音量 `playSound(SLIME_SQUISH)`。

- [ ] **Step 3: 接入 `GluttonyWitchEntity`**

按 Interfaces 接线；`tickFight` 的 `HUNT` 分支改为：先判半血 `split()`（保持原条件），否则 `if (mimic.tick(server, target)) { /* 原地施法 */ }`，否则原有近战/跳跃逻辑；`SPLIT` 期间照常 tick 本体，不驱动模仿。`tick()` 中空闲时调用 `mimic.ambient(server)`（每 tick 内部自行节流）。`onSplit` 调用需要从 `ENCOUNTER_TAG` 解析锚点。

- [ ] **Step 4: 扩展 `WitchArenaVisuals` 渲染 gluttony 模仿**

收集 72 格内带 `getMimicCast() != null` 的存活非碎片 `GluttonyWitchEntity`，与 `MadokaWitchEntity` 共用抽出的单 cast 渲染逻辑（所有现有分支 + `CandeloroVisuals.tea` + 3 个模型渲染器）；gluttony 的 `OPHELIA_DASH` runner 取 `cast.dashDistance(now + partial)` 并调用 `OpheliaDecoyModel.render(..., true, ...)`；原魔女保持 `false` 与按实体位置算 runner。保留原有各 layer 的 `endBatch`。

- [ ] **Step 5: 构建验证**

Run: `export JAVA_HOME="D:/jdk17/jdk-17.0.20.1+1" && ./gradlew build --offline`
Expected: `BUILD SUCCESSFUL`。

- [ ] **Step 6: Commit（仅当用户要求提交时）**

```bash
git add coding/src/main/java/io/madoka/magic/entity/GluttonyMimicCombat.java coding/src/main/java/io/madoka/magic/entity/GluttonyWitchEntity.java coding/src/main/java/io/madoka/magic/client/renderer/WitchArenaVisuals.java coding/src/main/java/io/madoka/magic/config/MadokaConfig.java
git commit -m "feat: 变形魔女模仿召唤五组招式"
```

---

### Task 5: 润色、文档与最终构建

**Files:**
- Modify: `coding/src/main/java/io/madoka/magic/client/renderer/GluttonyWitchRenderer.java`（可选挤压动画）
- Modify: `coding/docs/魔女待办.md`

- [ ] **Step 1: 可选润色**

`GluttonyWitchRenderer.verticalScale` 在 `witch.getMimicCast() != null` 时按 `cast.start/strike` 让史莱姆前摇微微拉长（最大 ~1.2）、`strike` 后回落；若实现，保持现有 SWEEP/LEAP 分支不变。

- [ ] **Step 2: 更新待办文档**

`docs/魔女待办.md` 的「结界场景」条目补记 gluttony 场景已完成、模仿招式已实装；删除 gluttony 从「缺 6 个原创魔女」列表（改为缺 5 个），其余不变。

- [ ] **Step 3: 最终构建验证**

Run: `export JAVA_HOME="D:/jdk17/jdk-17.0.20.1+1" && ./gradlew build --offline`
Expected: `BUILD SUCCESSFUL`，`coding/build/libs/madoka_magic-1.0.13.jar` 更新。

- [ ] **Step 4: Commit（仅当用户要求提交时）**

```bash
git add coding/src/main/java/io/madoka/magic/client/renderer/GluttonyWitchRenderer.java coding/docs/魔女待办.md
git commit -m "chore: 巨胶之胃润色与待办更新"
```
