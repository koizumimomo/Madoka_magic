# 变形的魔女（gluttony）结界「巨胶之胃」设计

2026-12-20。给 `gluttony` 补上专属结界场景，并在 Boss 战中加入「模仿」召唤：
史莱姆魔女吞下过其他魔女，能在战斗中吐出与她们同款的招式（贪食 + 变形）。

## 意图与为什么

- 变形魔女本体已经是史莱姆（`GluttonyWitchEntity`：滑行、横扫、跃击，半血分裂出两个小史莱姆分身），
  但 `gluttony` 至今没有专属结界，只在旧版平地遭遇里生成。
- 场景按用户选定的「方案一：巨胶之胃（体内回廊）」：玩家从口腔/食道进入，走进魔女半透明的胃腔里战斗。
- 魔女「暴食 + 变形」的玩法主题放在 Boss 招式上：它「吃过」其他魔女，所以能模仿她们的招牌招式，
  **不再**把其他魔女的物品摆进场景里。

## 目标 / 非目标 / 反目标

**目标**
1. 新增封闭式场景 `GluttonyBarrierScene`：食道入口走廊 → 牙齿门 → 胃腔竞技场；半血时场景进入「消化加速」二阶段。
   牙齿门用一个新的 GeckoLib 道具 `teeth_gate`（走 `BarrierPropEntity` 管线）表现，不再用方块拼牙。
2. 延迟生成 Boss：玩家穿过牙齿门踏进胃腔后才生成变形魔女（及史莱姆使魔）。
3. `GluttonyWitchEntity` 增加模仿召唤：按轮换顺序依次施放 5 组改编自其他魔女的招式，全部复用现有预警、判定和渲染。
4. 场景、Boss、使魔、出口传送门、存档读档全部接通，且不影响既有魔女的战斗与场景。

**非目标**
- 不重做变形魔女模型/贴图、不改它的基础近战（滑行/横扫/跃击/半血分裂保留）。
- 不新增使魔种类（沿用 `familiars/gluttony.json`：原版史莱姆）。
- 不新增贴图/模型素材（除可选的少量环境光）；不重画其他五位魔女的场景或招式。
- 不改其他五位魔女的招式行为（只做不改变行为的类型泛化）。

**反目标**
- 模仿招式没有预警直接伤害；或判定范围与预警视觉不一致。
- Boss 在胃腔外/食道里空放范围技；或玩家没进场就被打。
- 未装灾变 / Alex 洞穴时延迟 Boss 生成失效或报错。
- 读档后模仿施法状态丢失导致卡住、永远不攻击或重复触发半血变化。

## 约束

- Forge 1.20.1 / Java 17 / GeckoLib 4.8.4。Mod 版本保持 `1.0.13`。
- 结界维度 `madoka_magic:witch_gluttony` 为超平坦：y=0 基岩、y=1..2 绿色陶瓦、y=3 `barrier_floor_gluttony`；
  `anchor = encounter.arena()`，约定 `FLOOR = 3`，可站立面为 y=4。现存场景一律把地面铺在 y=3，本场景同样。
- 结界内非创造玩家不能破坏方块、爆炸不破坏方块；场景只用普通静态方块与存档标记，无额外方块实体。
- 场景内所有可战斗区域必须齐平（y=4 站立），不放置会挡路或改变高度的实心装饰（模仿招式半径最大 20）。
- 现有可复用配置都挂在 `MadokaConfig` 的各自魔女段落下；不改其默认值。

## 已探明的现状（供实现参考）

- **`GluttonyWitchEntity`**（`entity/GluttonyWitchEntity.java`）
  - 阶段 `HUNT / SWEEP / LEAP / AIRBORNE / SPLIT`，`ATTACK_RECOVERY=28`、`SPLIT_TICKS=120`。
  - `HUNT`：跳向目标；距离 ≤12 格且冷却结束时按 `leapNext` 交替进入 `SWEEP`（前方 65° 扇形，半径 `GLUTTONY_SWEEP_RADIUS=7`）
    或 `LEAP`（跃向目标点，落地砸击半径 `GLUTTONY_SLAM_RADIUS=5`）。
  - 血量 ≤50% 且在地面时 `split()`（`splitUsed` 只触发一次）：本体缩小进入 `SPLIT`，生成 2 个 `FRAGMENT` 小史莱姆扑咬 120 tick，
    碎片受伤转嫁本体。`NBT` 已保存 `Phase/PhaseStart/SplitUsed/...`。
  - 已有 `interruptWindup()`（被荆棘束缚时打断横扫/跃击前摇），`ThornTracker` 会调用。
  - 渲染 `GluttonyWitchRenderer`：原版 `SlimeModel` + 外层半透明层，外加 `WitchAura.crown` 与 36 帧 `gluttony_morph.png` 环绕粒子；
    `verticalScale` 按阶段拉伸/压扁。色板：`witch_styles.json` 的 `gluttony`（crown `#ddff96`、primary `#a3ea5d`、secondary `#517d37`）。
- **属性/使魔**：`WitchTiers` 里 `gluttony` 是论外档；`familiars/gluttony.json` 只有 `minecraft:slime`；
  `WitchFamiliars.spawn` 按 `familiarRingRadius(theme)`（默认 12）在锚点四周生成史莱姆。
- **旧版入口**：`WitchPortalEntity.spawnEncounter` 对 `WitchTypes.GLUTTONY` 走 `ModEntities.GLUTTONY_WITCH` 分支；
  `hasDelayedBoss(theme)` 目前只覆盖灾变/Alex 洞穴主题，`trySpawnPendingBoss` 开头要求至少装了灾变或 Alex 洞穴，
  且只按 `AlexCavesCompat.createBoss` / `CataclysmCompat.createBoss` 创建首领。
- **场景接线点**（`BarrierScenes`）：`hasScene`、`usesVoidRescue`、`hasDelayedBoss`、`delayedBossPoint`、`apply`、
  `hasEnclosedArena`、`enclosedArenaPoint`、`fixedExitPoint`、`entryPoint`、`familiarRingRadius` / `familiarPositionAllowed`。
  参考：`MermaidBarrierScene`（封闭大厅、`hasEnclosedArena` 系）、`AnnegretTeaParty` / `BrunhildeCaldera`（`RelicCourt.Mason` 局部坐标建造）。
- **可复用招式管线**：
  - `WitchCast`（`entity/WitchCast.java`）已定义 `CANDELORO_TEA`、`CANDELORO_CUTLERY`、`ARROW_RAIN`、`PROCESSION`、
    `OPHELIA_DASH`、`WHEEL_WAVE` 等类型；`hitsRow / hitsWheel`、`rowPoint / laneEdge / laneCenter / rowAt`、
    `cutleryDirection / cutleryStart`、`dashDistance` 等几何工具都是现成的。
  - 视觉：`WitchArenaVisuals`（客户端 `AFTER_PARTICLES`）→ `QuintetWitchVisuals`（线条/地面标记/复用 `WitchCast`），
    外加 `NutcrackerPuppetModel`（士兵行进）、`OpheliaDecoyModel`（武旦分身）、`MermaidWheelModel`（车轮）、`CandeloroVisuals.tea`（茶渍）。
    这些模型渲染只依赖 `WitchCast`；`QuintetWitchVisuals.cast` 只在 `cutleryWarning/cross/atonementLine` 里用 `witch.level().clip(...)`。
  - 实体：`LightArrowEntity.fall`（箭雨）、`CandeloroCutleryEntity.fire`（刀叉）目前写死 owner 必须是 `MadokaWitchEntity`。
  - 现有清单元数据：`ARROW_WAVE_INTERVAL=4`、`ARROW_FALL_HEIGHT=11`、`PROCESSION_ROWS=3`、`PROCESSION_SPEED=0.66`、
    `DASH_HALF_WIDTH=1.25`、`WHEEL_BEATS={0b10101,0b01010,0b11001}`、`CANDELORO_FORK_DELAY=14` 等常量在 `QuintetWitchCombat` / `CandeloroCombat`。

## 方案选择

- **方案 A（采用）：复用 `WitchCast` 预警/视觉 + 独立的 `GluttonyMimicCombat` 组件。**
  给 `GluttonyWitchEntity` 增加同步的 `MimicCast` 与一个小型战斗组件，按轮换施放 5 组招式；
  渲染侧让 `WitchArenaVisuals` 也处理 `GluttonyWitchEntity` 的施法。只需泛化 `LightArrowEntity` / `CandeloroCutleryEntity` 的 owner 类型
  与 `QuintetWitchVisuals` 的施法者参数。视觉、判定与原有魔女完全一致，代码量可控。
- **方案 B：真的临时召唤/生成其他魔女实体来放招。** 最字面，但要生成多个首领实体、AI 与血条冲突、清理麻烦，且伤害/归属会乱。
- **方案 C：五个招式各自手写粒子 + 判定 + 渲染。** 不动现有代码，但重复实现预警和模型渲染，工作量大且容易与预警不一致。

## 场景设计「巨胶之胃」

### 坐标与布局

局部坐标以 `anchor` 为原点（x 东、z 南、y 上；`FLOOR=3`，站立面 y=4）。

```
                    z = -58  ← 入口（食道口）
                 ┌────┴────┐
                 │  食道走廊 │   x -3..3, z -58..-30, 高 7
                 │  (宽 7)  │   moss/绿色陶瓦，嵌发光
                 └────┬────┘
                 ╰── 牙齿门 ──╯   z ≈ -30..-28（骨块/石英牙，开口 x -3..3, y 4..10）
          ┌───────────────────────────┐
          │   半透明胶壁 + 膜窗（发光）   │
          │       ╭─────────╮         │
          │       │ 中央胶池 │ r ≤ 6   │   胃腔：半径 28 圆形平地
          │       │ (发光绿) │         │   Boss 在中心 (0, 4, 0) 生成
          │       ╰─────────╯         │   肋骨穹顶，顶心胶膜天窗
          │   骨肋拱顶 · 胃壁褶皱       │
          └───────────────────────────┘  z = +28
```

- **食道走廊**：z 从 -58 到 -30，宽 7（x -3..3），净高 7（y 4..10，地板块在 y=3，顶棚在 y=10）。
  地板用 `barrier_floor_gluttony`；墙面用 `Blocks.GREEN_TERRACOTTA` / `Blocks.MOSS_BLOCK` / `Blocks.PACKED_MUD` 做凹凸肉壁感，
  每 6 格嵌一处 `Blocks.LIME_STAINED_GLASS` + `Blocks.SHROOMLIGHT` 小灯。`entry = (0, 4, -56)`，玩家传送后朝南（yaw 0）正对牙齿门。
- **牙齿门**（z ≈ -30..-28）：走廊与胃腔交界处放置 GeckoLib 道具 `teeth_gate`（无碰撞、可穿过），
  开口保持约 7 宽 × 6.5 高居中对齐走廊，上下牙/两侧牙龈/臼齿围绕开口；不改变高度。
- **胃腔**：以 (0,0) 为圆心，半径 28 的圆形平地（y=3 一个平面）：
  - **中央胶池**：r ≤ 6 的圆盘，y=3 为 `Blocks.LIME_STAINED_GLASS`（发光绿“胶”），y=2 换 `Blocks.SHROOMLIGHT`；实心可站立。
  - **环带与地面纹路**：r 6..10 为 `Blocks.MOSS_BLOCK` / `Blocks.GREEN_TERRACOTTA` 交替环；r 10..28 以 `barrier_floor_gluttony` 为主，
    用确定性坐标哈希铺出放射状胃壁褶皱（`Blocks.LIME_TERRACOTTA`、`Blocks.MOSS_BLOCK` 细纹）和均匀分布的嵌地灯（`Blocks.OCHRE_FROGLIGHT` / `Blocks.SHROOMLIGHT` 替换 y=3 地板格，保持平面）。
  - **胃壁与穹顶**：半径 28..31 筑 3~4 格厚的壳，内壁高约 `roofY(r) = FLOOR + round(18 * sqrt(1 - (r/34)²))`（顶心 y≈21，贴墙处 y≈13），
    `Blocks.GREEN_TERRACOTTA` / `Blocks.MOSS_BLOCK` / `Blocks.LIME_TERRACOTTA` 按高度与角度做竖向肌理；北侧 z≈-31..-28、x -3..3、y 4..10 留出与走廊连通的开口。
  - **膜窗**：胃壁上 8 个等角度（避开门的方向）嵌竖长条 `Blocks.LIME_STAINED_GLASS` 窗，内侧藏 `Blocks.SHROOMLIGHT`，透出胃壁的绿光。
  - **肋骨穹顶**：6 条 `Blocks.BONE_BLOCK` 骨肋拱从墙根跨过穹顶（沿 6 个方向的半椭圆弧，始终在壳内侧 1~2 格）；顶心留圆形“胶膜天窗”
    （半径约 6 的 `Blocks.LIME_STAINED_GLASS` 平顶，上方围一圈 `Blocks.SHROOMLIGHT` 光源）。
  - **胃壁腺体**：墙根 r≈26 处 4 组 `Blocks.OCHRE_FROGLIGHT` 外裹 `Blocks.LIME_STAINED_GLASS` 的小发光囊（不进入 r≤25 的战斗平地），只作装饰与光源。
  - 场景内**不放置**任何其他魔女主题的道具（不放茶杯、齿轮、钟表、刀叉道具等）；只有史莱姆/胃/骨/胶的通用素材。
- **`onSplit` 二阶段（消化加速）**：`GluttonyWitchEntity` 在 `split()` 时调用 `GluttonyBarrierScene.onSplit(level, arena)`（幂等）：
  1. 中央胶池扩大到 r ≤ 10（r 6..10 的 y=3 改为 `LIME_STAINED_GLASS`、y=2 改 `SHROOMLIGHT`）；原 r<6 的池面 `LIME_STAINED_GLASS` 换成 `YELLOW_STAINED_GLASS`（更亮的酸液感）。
  2. 胃壁膜窗里的 `SHROOMLIGHT` 换成 `OCHRE_FROGLIGHT`（整体色调变暖变亮）。
  3. 地面碰撞/高度完全不变。
  4. 战斗节奏：半血后模仿冷却缩短为 75%（`GLUTTONY_MIMIC_INTERVAL * 0.75`，仅影响之后新起的模仿），预警/速度/伤害数值不变。
- **常驻氛围（轻量）**：`GluttonyMimicCombat` 空闲时每 20~40 tick 在胶池边缘/胃壁随机位置生成少量 `ParticleTypes.ITEM_SLIME` / `BUBBLE` 粒子；
  每 ~100 tick 低声播放 `SoundEvents.SLIME_SQUISH`（音量低、音调低），让胃腔始终在“消化”。

### 牙齿门 GeckoLib 道具（teeth_gate）（已移除）

> 2026-12-20 实机未显示，已删除该道具的资源、脚本、渲染接线与生成调用；走廊口保留 7×7 方块开口。
> 以下为原设计记录。

- 新增资源（不走新方块注册，零碰撞）：
  - `assets/madoka_magic/geo/teeth_gate.geo.json`：静态 GeckoLib 模型，单骨骼 `gate`；以道具落点为原点（y=0 为地面），
    上下颌/牙龈沿开口四周布置，开口 ≥ 7 格宽 × 6.5 格高（x -3..3、y 0..6.5 清空可通行）；上排牙向下、下排牙向上，
    两侧犬齿更长，后侧带臼齿块；宽度略大于走廊（约 9~10 格）以便嵌进胃壁/走廊口。
  - `assets/madoka_magic/textures/entity/teeth_gate.png`：骨白牙齿 + 偏绿粉的牙龈 + 暗红/墨绿口腔阴影；由 `coding/tools/` 下的
    `render-gluttony-teeth.mjs`（或同风格脚本）生成，便于复现。
  - 动画复用共用的 `animations/barrier_prop.animation.json`（静态即可）。
- 代码接线：
  - `BarrierPropEntity.getBoundingBoxForCulling` 增 `teeth_gate` 分支（约 ±5 x、-0.2..8 y、±2.5 z 的盒）。
  - `BarrierPropRenderer.applyRotations` 把 `teeth_gate` 加入与其他静态道具相同的 `180° - yaw` 列表；
    `getBlockLightLevel` 给 `teeth_gate` 约 8~9 的保底光。
  - `GluttonyBarrierScene.apply` 在牙齿门位置 `anchor.offset(0, FLOOR + 1, -30)` 调
    `BarrierPropEntity.spawn(level, pos, "teeth_gate", yaw)`；yaw 取让牙门正面朝北（面向走廊来路）的方向，
    只需保证开口正对走廊（x=0、中轴 z 上）；道具无碰撞，不挡路。
  - 走廊墙体/顶棚在门口留出足够断面（开口 x -3..3、y 4..10），模型只做门框与牙，不封口。

### 场景类约定

`dimension/GluttonyBarrierScene.java`（public final）：
- `public static final String THEME = WitchTypes.GLUTTONY;`、`static final double COMBAT_RADIUS = 26.0;`
- `static boolean isBuilt(ServerLevel level, BlockPos anchor)`：检查**入口脚下**（`entry(anchor).below()`，即局部 (0,3,-56)）是否是标记块
  `Blocks.GREEN_GLAZED_TERRACOTTA`（不放中心，避免被二阶段胶池换色覆盖）。
- `static void apply(ServerLevel level, BlockPos anchor)`：`isBuilt` 则直接返回；用 `RelicCourt.Mason`（或同款局部坐标辅助）一次性铺设，
  最后在入口脚下放标记块，并在牙齿门位置生成 `teeth_gate` 道具。
- `static BlockPos entry(BlockPos anchor)` → `anchor.offset(0, FLOOR + 1, -56)`。
- `static BlockPos center(BlockPos anchor)` → `anchor.offset(0, FLOOR + 1, 0)`（Boss 生成/出口/范围技中心）。
- `static boolean inside(BlockPos anchor, Vec3 pos)`：水平距中心 ≤ `COMBAT_RADIUS`(26) 且 y 在 `FLOOR + 0.5` 以上、`FLOOR + 26` 以下。
  延迟 Boss 触发与模仿招式的起手/维持共用这一个判定。
- `static BlockPos trigger(BlockPos anchor, Vec3 player)`：`inside(anchor, player)` 时返回 `center(anchor)`，否则 null。
- `static void onSplit(ServerLevel level, BlockPos anchor)`：二阶段换块（幂等，只改上述位置；跳过入口标记格）。

## Boss 模仿召唤（GluttonyMimicCombat）

新类 `entity/GluttonyMimicCombat.java`（包内可见），由 `GluttonyWitchEntity` 持有，只在服务端 `tickFight` 的 `HUNT` 阶段驱动。

### 轮换与节奏

- 固定轮换顺序（每轮 5 组）：
  1. **招待的回响**：茶渍茶杯（`CANDELORO_TEA`）→ 刀叉齐射（`CANDELORO_CUTLERY`）
  2. **救济的箭雨**（`ARROW_RAIN`）
  3. **胡桃夹子的玩偶冲锋**（`PROCESSION`）
  4. **武旦的分身冲锋**（`OPHELIA_DASH`）
  5. **人鱼的车轮**（`WHEEL_WAVE`）
- 空隙 `readyAt`：进入战斗后首次 `readyAt = now + GLUTTONY_MIMIC_FIRST_DELAY`（默认 40 tick），
  每次模仿自然结束 → `readyAt = castEnd + mimicInterval()`（`mimicInterval()` = `GLUTTONY_MIMIC_INTERVAL`，默认 80 tick；
  半血分裂后 ×0.75 取整）；新增两项配置在 `MadokaConfig` 的 `gluttony` 段。
- 开始条件：目标存在且 `canFight(target)`；**Boss 自身与目标都在胃腔内**（`GluttonyBarrierScene.inside(arena, pos)` 为真；拿不到锚点时退化为在 Boss 20 格内）；
  Boss 在 `HUNT`、在地面、未被 `ThornTracker.isBound`，且此刻没有正在进行的模仿（`readyAt` 已过）。
- 施法期间：`tick()` 返回“忙”：`GluttonyWitchEntity.tickFight` 先判半血分裂，再询问模仿；忙时跳过 `HUNT` 的跳跃/近战选择与 `SWEEP/LEAP`，
  Boss 原地不动（水平速度清零）。`SPLIT` 阶段不施放新模仿。
- **轮换下标 `Turn`**：仅在整组招式**自然完成**（或武旦冲锋探路 `<3` 被跳过）时 +1；被中断（束缚/离开胃腔/半血分裂/荆棘打断）不推进，下次重试同组开头。
- 中断语义：
  - 目标离开胃腔或 `ThornTracker.isBound`：立即取消当前 cast（清空 `MIMIC_CAST` 同步），`readyAt = now + mimicInterval() / 2`，`Turn` 不变。
  - `interruptWindup()`（荆棘束缚调用）：若模仿在 `strike` 之前则走同一取消逻辑（`readyAt = now + mimicInterval()`），`Turn` 不变。
  - **半血分裂优先于模仿**：在 `tickFight` 的 HUNT 分支里先检查 `split()` 条件（未分裂、血量 ≤50%、在地面）再进入模仿；
    `split()` 内取消任何进行中的模仿（清空 cast），`readyAt = now + SPLIT_TICKS(120) + 20`，`Turn` 不变；`SPLIT` 结束回到 HUNT 后至少 20 tick 再起手。
- 存档：`Mimic` 子 NBT 保存 `ReadyAt`、`Turn`（轮换下标）、当前 cast 的 `WitchCast.toTag()` 与子阶段进度/茶渍标记/命中过的玩家 UUID 列表；
  读档后恢复，保证读档不卡死、不重复半血变化。

### 五组招式（全部复用 `WitchCast` 预警与现有渲染）

通用：范围技的中心 = `GluttonyBarrierScene.center(arena)`（读 `ENCOUNTER_TAG` → `MadokaSavedData.getEncounter` 拿锚点；拿不到退化用 Boss 脚下）。
目标筛选复用 `GluttonyWitchEntity.canFight`（存活、非创造、非旁观、`FamiliarVisibility.canWitchTarget`、`WitchFamiliars.isEncounterVisitor`）。

1. **招待的回响（茶杯 → 刀叉）**
   - 子阶段 A `CANDELORO_TEA`：选当前目标（须在胃腔内），在目标脚下及其左右 ±105°、距目标 4.25 格处取 3 个地面点；
     落点不能用高度图（会把穹顶当屋顶），改用 `QuintetWitchCombat.findFloor` 式的**从目标脚下向下扫描碰撞面**（最多下探 10 格），
     且只接受仍在胃腔半径内的点。`markerRadius = CANDELORO_TEA_RADIUS`，`warning = CANDELORO_WARNING`，持续 `CANDELORO_TEA_DURATION`；
     到 `strike` 后每 `CANDELORO_TEA_INTERVAL` tick 对站在茶渍轮廓内（`TeaStain.contains`）的目标造成 `CANDELORO_TEA_DAMAGE`
     （无击退直接 hurt）。预警/热茶渍视觉用现有 `CandeloroVisuals.tea`。
   - 子阶段 B `CANDELORO_CUTLERY`：A 结束后立刻接上；方向 = Boss 朝向目标的 yaw，`origin = Boss.position()`，
     `radius = CANDELORO_CAST_RANGE`，`strike = now + CANDELORO_WARNING`，持续 `CANDELORO_KNIFE_DELAY + 12`；
     `strike` 时向 5 条叉道 `CandeloroCutleryEntity.fire(..., lane, false)`，`strike + 14` 时补 1 把刀。
   - 视觉：`QuintetWitchVisuals` 的 `cutleryWarning` 需泛化施法者为 `Entity`；`WitchArenaVisuals` 对 gluttony 也调用 `CandeloroVisuals.tea`。
2. **救济的箭雨（`ARROW_RAIN`）**
   - cast：中心 = 胃腔中心，`radius = SALVATION_ARROW_RADIUS`，`start = strike = now`，`end = now + SALVATION_ARROW_TICKS`，`markers = []`。
   - 每 `ARROW_WAVE_INTERVAL=4` tick 降下 `SALVATION_ARROWS_PER_WAVE` 支 `LightArrowEntity`（半径内随机落点 + 1 支追着玩家偏 3.5 格），
     落点需在胃腔地面内（用 `findFloor` 取 y）；伤害 `SALVATION_ARROW_DAMAGE`。
   - 视觉：现有 ARROW_RAIN 双环地面标记；`LightArrowEntity` 泛化为 `LivingEntity` owner（瞄准与存活检查、`canHitEntity` 用通用的遭遇访客过滤）。
3. **胡桃夹子的玩偶冲锋（`PROCESSION`）**
   - cast 中心 = 胃腔中心，`radius = NUTCRACKER_PROCESSION_RADIUS`，随机 `direction 0..3`、随机 `gap` 车道；`warning = NUTCRACKER_PROCESSION_WARNING`，
     `end = strike + ceil(2 * radius / 0.66)`；共 3 排（`PROCESSION_ROWS`），每排结束后下排随机把缺口挪 ±1 车道；
     伤害判定复用 `cast.hitsRow(player.position(), now)`，每排每名玩家只命中一次，伤害 `NUTCRACKER_PROCESSION_DAMAGE`（`indirectMagic`）。
   - 视觉：现有 `QuintetWitchVisuals.procession` + `NutcrackerPuppetModel`（只依赖 cast）。
4. **武旦的分身冲锋（`OPHELIA_DASH`）**
   - 从 Boss 脚下朝目标方向；用 Boss 碰撞箱沿车道探路取 `length = min(OPHELIA_DASH_RANGE, 可走长度)`（照 `QuintetWitchCombat.clearDashLength` 思路；<3 则直接跳下一组）；
     `markerRadius = DASH_HALF_WIDTH(1.25)`，`warning = OPHELIA_DASH_WARNING`，`end = strike + ceil(length / OPHELIA_DASH_SPEED)`；
     两侧 ±4 格若可通行则置 `hasDecoy(±1)` 位。
   - **Boss 本人不移动**：`strike` 起按 `cast.dashDistance(now)` 沿车道推进命中带，凡玩家 AABB 与推进线段相交（高度 0..2.2、横向 ≤1.25+半宽）且未命中过，
     造成 `OPHELIA_DASH_DAMAGE` 并沿冲锋方向击退 0.72。
   - 视觉：现有车道预警/推进条 + `OpheliaDecoyModel`；给该模型加一个 `boolean center` 参数，模仿时连中线也画出武旦分身（原魔女保持只画左右分身）。
     渲染 `runner` 由 `cast.dashDistance(time)` 得出（不是实体位置）。
5. **人鱼的车轮（`WHEEL_WAVE`）**
   - cast 中心 = 胃腔中心，`radius = MERMAID_WHEEL_RANGE`，随机 `direction 0..3`，三拍车道掩码 `{0b10101, 0b01010, 0b11001}`；
     每拍 `warning = MERMAID_WHEEL_WARNING`，`end = strike + ceil(2 * radius / MERMAID_WHEEL_SPEED)`；
     `strike` 起每 tick 用 `cast.hitsWheel(player.getBoundingBox(), now)` 判定、每拍每名玩家只命中一次，伤害 `MERMAID_WHEEL_DAMAGE`（`mobAttack`）。
   - 视觉：现有 `QuintetWitchVisuals.wheels` + `MermaidWheelModel`。

### 同步与渲染接线

- `GluttonyWitchEntity` 新增 `EntityDataAccessor<CompoundTag> MIMIC_CAST` + 缓存字段 `WitchCast mimicCast`；
  `setMimicCast(WitchCast)` 写 tag，`onSyncedDataUpdated` 用 `WitchCast.fromTag` 还原；提供 `getMimicCast()`。
- `WitchArenaVisuals`：在收集 `MadokaWitchEntity` 之外，也收集 72 格内带 `mimicCast` 的存活 `GluttonyWitchEntity`；
  抽出共用的 `renderCast(Entity caster, WitchCast cast, ...)`（包含现有各模型分支与 `CandeloroVisuals.tea`），原魔女与 gluttony 都走它。
  gluttony 的 `OPHELIA_DASH` runner 用 `cast.dashDistance(now + partial)` 且 `OpheliaDecoyModel` 传 `center = true`。
- `GluttonyWitchRenderer`（可选润色）：模仿前摇期间利用现有 `verticalScale` 逻辑让史莱姆略微拉长、施放瞬间压扁；已有 morph 粒子照常显示。

## 接线改动

- **`BarrierScenes`**：
  - `hasScene`、`hasDelayedBoss` 加入 `gluttony`；
  - `delayedBossPoint` 调 `GluttonyBarrierScene.trigger`；
  - `apply` 调 `GluttonyBarrierScene.apply`；
  - `hasEnclosedArena` / `enclosedArenaPoint` 加入 gluttony（`isBuilt` 时返回 `center`）；
  - `fixedExitPoint` → `GluttonyBarrierScene.center`；
  - `entryPoint` → `GluttonyBarrierScene.entry`；
  - `familiarRingRadius` 维持 12（胃腔半径 28 内足够）。
- **`WitchPortalEntity.trySpawnPendingBoss`**：放宽“必须装了灾变/Alex 洞穴”的前置（gluttony 单独放过），
  非洞穴/非灾变主题创建 `ModEntities.GLUTTONY_WITCH`，登记 `ENCOUNTER_TAG`，`saved.markBossSpawned(id)` 后调 `WitchFamiliars.spawn(level, arena, theme, id)`。
  `spawnEncounter` 的 `bossPending` 分支照旧直接返回；非待生成路径的 `surfaceY` 已由 `hasEnclosedArena` 分支处理。
- **`WitchFamiliars.spawn`**：生成 Y 坐标除 `mermaidStagePoint` 外，若 `BarrierScenes.hasEnclosedArena(level, arena, theme)` 则用 `enclosedArenaPoint(arena, theme).getY()`，
  保证史莱姆落在胃腔地面而不是屋顶高度。
- **`GluttonyWitchEntity`**：接 `GluttonyMimicCombat`、`MIMIC_CAST` 同步、NBT 保存、`split()` 调 `onSplit`、`interruptWindup()` 扩展。

## 文件清单

新增：
- `coding/src/main/java/io/madoka/magic/dimension/GluttonyBarrierScene.java`
- `coding/src/main/java/io/madoka/magic/entity/GluttonyMimicCombat.java`
- `coding/src/main/resources/assets/madoka_magic/geo/teeth_gate.geo.json`
- `coding/src/main/resources/assets/madoka_magic/textures/entity/teeth_gate.png`
- `coding/tools/render-gluttony-teeth.mjs`（生成牙齿门贴图的脚本）

修改：
- `dimension/BarrierScenes.java`（场景接线；`entryPoint` 的 gluttony 分支必须放在现有 `hasEnclosedArena(...) → AmethystCrabBarrierScene.playerPoint` 兜底之前）
- `entity/WitchPortalEntity.java`（延迟生成 gluttony Boss 与史莱姆使魔）
- `faction/WitchFamiliars.java`（封闭场景使魔生成高度）
- `entity/GluttonyWitchEntity.java`（模仿组件、同步 cast、NBT、二阶段触发、打断）
- `entity/LightArrowEntity.java`、`entity/CandeloroCutleryEntity.java`（owner 泛化为 `LivingEntity` + 通用访客过滤）
- `entity/BarrierPropEntity.java`、`client/renderer/BarrierPropRenderer.java`（`teeth_gate` 的剔除盒/朝向/保底光）
- `client/renderer/WitchArenaVisuals.java`（gluttony 模仿 cast 渲染 + 共用方法）
- `client/renderer/QuintetWitchVisuals.java`（`cast` / `cutleryWarning` 等施法者参数由 `MadokaWitchEntity` 改为 `Entity`）
- `client/renderer/OpheliaDecoyModel.java`（可选 `center` 分身渲染）
- `client/renderer/GluttonyWitchRenderer.java`（可选模仿前摇挤压动画）
- `config/MadokaConfig.java`（`gluttony_mimic_interval` 默认 80、`gluttony_mimic_first_delay` 默认 40；半血后冷却 ×0.75）
- 完成后更新 `docs/魔女待办.md`（gluttony 场景与模仿招式标记完成）。

## 验收

- 构建：`./gradlew build --offline` 通过（项目无自动化测试，编译 + 实机验证）。
- 实机清单（由用户执行）：
  1. 进入 gluttony 结界：出生在食道走廊，朝南即可看到牙齿门与发光的绿色胃腔；走廊/胃腔内照明均匀、可正常走出。
  2. 踏入胃腔中心 24 格内才生成 Boss 和史莱姆；未踏进前 Boss 不出现、不隔空打人。
  3. Boss 按 5 组顺序轮流模仿，每组都有可躲避的预警（茶渍圈、刀叉线、箭雨环、玩偶车道与缺口、分身通道、车轮车道），命中与预警一致。
  4. 半血：Boss 分裂分身的同时，中央胶池扩大变色、膜窗变暖；二阶段变化只发生一次，读档后保持。
  5. 读档/退出重进：进行中的模仿能恢复或干净取消，Boss 不会卡住不攻击；`interruptWindup` 能打断模仿前摇。
  6. 击败后出口传送门出现在胃腔中心；史莱姆使魔只在本结界出现。
  7. 回归：梳妆魔女的茶渍/刀叉、救济魔女的箭雨仍正常（泛化 owner 未破坏原行为）。

## 已做的决定（供检查）

- 模仿招式中心大多固定为胃腔中心（箭雨/玩偶/车轮），茶渍跟目标、刀叉与分身从 Boss 出发；Boss 施法时原地不动。
- 五个招式直接复用其他魔女现有 `MadokaConfig` 数值，不新增各自独立配置；仅新增模仿节奏配置。
- 场景内不放任何 `BarrierPropEntity` 其他魔女道具；装饰全部用方块搭建，**唯一例外**是牙齿门用新道具 `teeth_gate`。
- 半血二阶段只改颜色/胶池视觉，不改变地面碰撞与可走面积；战斗节奏仅把之后的模仿冷却缩到 75%。
- 延迟生成 Boss 与模仿起手/维持共用同一胃腔判定 `inside()`（半径 26、y 范围 3.5..29）；Boss 也必须待在胃腔内才会起手模仿。
- 半血分裂立即取消进行中的模仿（`Turn` 不推进，重试同组）；`Turn` 只在整组自然完成或武旦冲锋被跳过时推进。
- 茶渍落点用向下扫描找地面（不用高度图），适配穹顶场景。
- 标记块放在入口脚下（局部 (0,3,-56)），不放中心，避免被二阶段胶池换色覆盖。
- `BarrierScenes.entryPoint` 的 gluttony 分支放在现有人鱼/封闭场景兜底判断之前。
