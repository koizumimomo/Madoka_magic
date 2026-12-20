# 悼亡的魔女 · 结界场景设计

2026-12-09。对象：theme `wither`，Minecraft 1.20.1 Forge。实现级设计，给 `WitherBarrierScene` 用。

> 2026-12-09 调优：台地改为每块独立随机 **7–13**，边缘补到灰烬底不再悬空，2–6 格高差用台阶/削边爬回；竞技场加凋零打不破的穹顶，首领与出口门改在墓台地面生成。详见 [坠落与血量调整](2026-12-09-wither-fall-health-tuning-design.md) 的追加段。

## 目标

- 给悼亡的魔女一个专属场景，替代当前旧的平地竞技场。
- 设计语言：FRACTURE 断裂地表、黑色石柱、枯木、灰烬、残碑、乌鸦像、碎石小径、矮墙竞技场、灰烬飘落。
- 玩家动线清晰：出生台 → 碎石主路 → 中央墓台竞技场；不要求探索。
- 掉落/使魔不因裂口掉出世界；使魔在竞技场外。

## 非目标

- 不做远景面片渲染（游戏内还没有管线）；用实体枯树和方块残迹代替远景巨构。
- 不做环境音（风声）；本轮只做灰烬粒子。
- 不改其他主题的场景和使魔逻辑。
- 不处理 atonement（另一台电脑已做）和 homulilly（模型未做）。

## 已确认的约束

- `MourningWitchCombat.plantRoses` 原本只认 `barrier_floor_wither`；按制作人要求改为在**结界场景的地面**上生成。新增 `WitherBarrierScene.isPlantableGround`，用场景地面方块集合判定（wither 地板、深板岩系、黑石系、砂砾、凝灰岩、灵魂土），不再要求竞技场地面必须是 `barrier_floor_wither`；竞技场仍用该地板作视觉地面。
- 玫瑰散布半径从 7–22 扩到 7–40，覆盖断裂台地与底部灰烬地；仍避开主路走廊和出生台。
- 首领是原版 `WitherBoss`，由 `WitchPortalEntity.spawnEncounter` 在 `getHeight(arena)` 处生成；竞技场中心必须有可站立的顶面。
- 新场景只在遭遇创建时构建（`spawnEncounter`）；旧存档的旧遭遇不重建，入口回退到旧的 `arena.offset(0,0,-16)`。
- `WitchFamiliars.spawn` 默认半径 12，会落在半径 20 的竞技场内；本轮给 wither 加场景专用半径 25 并避开北侧主路。

## 方案

- **A 浮空断裂群岛**：视觉空灵，但需要虚空救援、使魔与掉落易掉出平台，且与 sacrifice 的虚空风格撞车。
- **B 下沉灰烬盆地（选）**：y=4 灰烬底、y=8–11 断裂台地、中央 y=10 圆形墓台；安全、可读、不与已有场景重复。
- **C 平地纪念庭院**：最快，但不像断裂地表，空间记忆点弱。

## 场景规格

坐标相对竞技场锚点 `anchor`（x/z 为中心，y=0 为锚点高度）。

- **底部**：y=4 一层灰烬/碎石底（深板岩、凝灰岩、砂砾、灵魂土），覆盖 x ±48、z -100..+32。
- **断裂台地**：12×12 网格，高 8–11；每块只保留顶部 3 层（h、h-1、h-2），边缘按 hash 缺口；块间留 2–4 格裂口；少量浮空碎块 y=6–9。
- **主路**：从出生台 z=-96 到竞技场北口 z≈-27，宽 5；先 2 格下坡，再沿台地做 1–2 格台阶；材质砂砾/深板岩瓦/裂纹深板岩瓦；路下每 6–8 格一根支撑柱到 y=4；轻微 S 弯，终点回到 x=0。外缘每 2 格放一段 1 格高矮石牙，首尾各留 4 格不挡出入口。
- **出生台**：13×13，顶面 y=12，边缘破碎；两根断柱作门槛；一株枯树、一堆灰、一块残碑。边缘加 1 格高 broken 护墙，南向留 5 宽出口。
- **竞技场**：圆形半径 20，顶面 y=10，地面 `barrier_floor_wither`；外圈 20–27 为窄环（深板岩瓦/砂砾），供使魔站位；矮墙半径 20.5–21.5、高 3，北向留 5 宽缺口；8 根残柱（2–6 高）分布在半径 16–19；中心 3×3 雕纹黑石 + 半径 8 的裂纹环。内部只保留 1 层底面、外圈挡土墙和稀疏支撑柱，避免逐层填满；外圈 27–31 再铺 4 格平坦缓冲带，接住走偏的玩家。
- **装饰**：枯树 6–8 株（`BarrierTreeEntity`，台地/路边/竞技场外）；残碑 10–14 根；乌鸦像 3–4 座（煤块 + 黑石墙/楼梯拼）；灰堆若干；灵魂灯笼/灵魂火盆少量照明。
- **远景**：远处 1–2 段倒塌的深板岩墙 + 3–4 株大枯树（方块 + 实体），不做 PNG 面片。

## 确定性与幂等

- seed = `level.getSeed() ^ level.dimension().location().hashCode() * 31L ^ 0x57495448L`（"WITH"）。
- 幂等标记：`anchor.offset(0, 9, 0)` 放 `CRYING_OBSIDIAN`；`isBuilt` 检查它。
- `apply` 先预加载场景范围区块，再一次性构建；已建则只修补出生台与清理出生台空域。

## 接入

- `BarrierScenes.hasScene` 加 wither；`apply` 分发到 `WitherBarrierScene.apply`。
- `BarrierScenes.entryPoint`：wither 且 `isBuilt` 时返回 `playerPoint(anchor)`，否则走旧逻辑。
- `WitherBarrierScene.playerPoint`：出生台中心上方；实际首领仍由 `spawnEncounter` 在竞技场中心生成。
- `WitchFamiliars.spawn`：`BarrierScenes.familiarRingRadius(theme)`（wither=25，其他保持 12）；`familiarPositionAllowed` 跳过竞技场北侧主路走廊。
- `MourningWitchCombat.plantRoses`：改用 `WitherBarrierScene.isRoseGround`，散射半径扩到 40，避开主路与出生台；玫瑰只长在实心场景地面（竞技场/台地），不长在灰烬底、装饰或单层浮空碎块上。
- `BarrierGuardEvents`：wither 场景里脚部 y < 7 的生存玩家会被传回出生台、最近主路点或竞技场中心，防止掉到灰烬底后软锁死。
- `BarrierScenes.rebuildsOnEntry`：每次进入 wither 场景都重放 `apply`，已建时只修补出生台，不重复生成枯树实体。
- 客户端 `ClientEvents`：在 wither 维度每几 tick 在玩家周围生成 1–2 个 `ParticleTypes.ASH` / `WHITE_ASH`；不做声音。

## 验证

- `.\gradlew.bat build --offline` 通过。
- 进游戏用测试传送门开 wither 结界：出生台、主路、竞技场、矮墙缺口、残柱、枯树、玫瑰在竞技场/台地/底部灰烬地上的散布、使魔站位、掉落不落虚空、旧存档遭遇回退。
- 代码层检查：`BarrierScenes.entryPoint` 对旧存档不传送到未建场景。

## 留给实现

- 具体台阶节奏、装饰密度、方块数量按实机观感调；不改变上面的结构。
