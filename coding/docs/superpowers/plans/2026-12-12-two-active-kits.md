# 三系魔法少女 2 主动重构 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 把 `sacrifice` / `take` / `atonement` 三位可玩魔法少女的主动技能统一为 2 个，其余效果并入主动或转为被动；C 的 `unpayable_promise` 改为 `atonement_repay` 被动固定 15% 减伤。

**Architecture:** 数据层先改 `magical_girls` / `spells`，再按 A→B→C 改各自的 Java 派发、状态机和被动；最后清理 `SpellPreview`、被动树、粒子、语言和图标。C 移除 `PromiseState` 的玩家数据/网络同步并升协议。所有数值放进 spell JSON 的 `parameters`，代码只读数据。

**Tech Stack:** Java 17、Minecraft Forge 1.20.1、Gradle、现有 `SpellRegistry`/`SpellCasting`/`PassiveEffect` 数据驱动。

**Spec:** `coding/docs/superpowers/specs/2026-12-12-two-active-kits-design.md`

## Global Constraints

- 不自动 commit；改动留在工作区，等制作人确认。
- 不改魔女形态的 2 个技能、咒具、契约材料、22 个结界和被动星图的 50 节点结构。
- 不实现新角色 D（爱恶 / 偶像）；本轮只做三系 2 主动重构。
- 数值全部数据驱动；C 的固定减伤先按 `reduction = 0.15`。
- C 的 15% 在 `TaintEvents.onLivingHurt` 的 `damage_taken` 和同阵营修正之后结算；`sin_mark` 记录减伤后的实际伤害。
- 现有 `atonement_repay` 的 5% 伤害回魔保留为该被动的副效果，和 15% 减伤一起结算。
- 删除主动后，`spells/index.json`、`SpellPreview`、语言、图标、轮盘/详情页/数字键都要同步；`spells/index.json` 是 jar 兜底，不能漏。
- 协议从 22 升到 23（移除 promise 同步字段）；联机时客户端/服务端一起更新。

## Review Focus

- **花落爆炸触发点**：只在 `BlossomState.enterFall`（魔力耗尽）触发；干净脱战不炸，保留花期风险。
- **C 的减伤顺序**：15% 必须在 `damage_taken`/同阵营之后、`onTakeDamage` 之前；`sin_mark` 不能记减伤前的账。
- **蜜蜂击退**：`HoneySwarm.tickFlight` 是直接 `target.hurt(playerAttack(owner))`，不是 `Bee.doHurtTarget`；用无击退伤害源或命中后清零水平速度，保留击杀归属。
- **被动显示**：`SpellWheelScreen`、`HudElements`、`MagicalGirlSkillsScreen`、`SkillDetails` 按 `spell.active` 过滤；`SpellPreview` 还有硬编码 case。
- **星图**：`PassiveTree.java` 的 `passives` 集合和 `passive_trees/default.json` 的 `nature_refinement` signature 要确认新被动是否吃 5%；不让新被动挤掉角色专属被动。
- **数据/资源遗漏**：`spells/index.json`、`ModParticles`、`DevotionVisuals`/`TakeVisuals`、`ContractWeapon`、`lang`、`textures/gui/spells`。

---

### Task 1: 献身（A · 蝴蝶）

**Files:**
- Modify: `coding/src/main/java/io/madoka/magic/spell/BlossomState.java`
- Modify: `coding/src/main/java/io/madoka/magic/spell/MadokaSpellEffects.java`
- Modify: `coding/src/main/java/io/madoka/magic/spell/PollenTracker.java`
- Modify: `coding/src/main/java/io/madoka/magic/spell/SpellEffects.java`（注册 pollen 被动）
- Modify: `coding/src/main/java/io/madoka/magic/spell/SpellPreview.java`（A 的 case）
- Modify: `coding/src/main/java/io/madoka/magic/client/MagicalGirlSkillsScreen.java` 等按 active 过滤的文件只在数据改后自动生效。
- Modify: `coding/src/main/resources/data/madoka_magic/magical_girls/sacrifice.json`
- Modify: `coding/src/main/resources/data/madoka_magic/spells/blossom.json`（爆炸参数）
- Modify: `coding/src/main/resources/data/madoka_magic/spells/pollen.json`（`active:false`）
- Delete: `tulip_burst.json`、`wither.json`
- Modify: `spells/index.json`、`lang/zh_cn.json`、`lang/en_us.json`

**Interfaces:**
- `BlossomState.enterFall(...)`：在进入花落时调用一次 `MadokaSpellEffects.flowerFallExplosion(player, level, ...)`；爆炸复用 `tulipBurst` 的范围/标记和 `wither` 的伤害/粒子。
- `pollen` 被动：保留 `PollenTracker`，通过 `SpellEffects.registerPassive("pollen", ...)` 在每一秒对带蝴蝶标记的敌人施加/刷新花粉 DoT；`pollen.json` 改 `active:false`，参数保留。
- `sacrifice.json`：`skills: ["butterfly_slash","blossom"]`，`passives: ["devotion_wing","pollen","obsession","ember"]`。

- [ ] **Step 1: 数据**
  - 改 `sacrifice.json`、`blossom.json`（新增爆炸伤害/范围/标记加成）、`pollen.json`（active:false）、`spells/index.json`；删除 `tulip_burst.json`、`wither.json`。
  - `blossom` 参数建议：`explosion_damage`、`explosion_radius`、`explosion_mark_bonus`；具体值先复用原 `wither`/`tulip_burst`。
- [ ] **Step 2: 代码**
  - `BlossomState.enterFall` 加一次性爆炸；`tickBloom` 的脱战安全结束不加。
  - `MadokaSpellEffects` 移除 `tulipBurst`/`wither` 的 active 注册与 case；把它们的伤害/粒子逻辑抽成内部静态方法供爆炸复用。
  - `PollenTracker` 改成可被被动 tick 调用；`SpellEffects.registerPassive("pollen", ...)`。
- [ ] **Step 3: 语言/预览**
  - `SpellPreview` 删除 A 的 `tulip_burst`/`wither` case；`pollen` 改被动预览；语言删除主动名称/描述，补被动描述。
- [ ] **Step 4: 验证**
  - Run: `.\gradlew.bat build --offline`，Expected: BUILD SUCCESSFUL。
  - 进游戏：A 只有斩击/花期；花落爆炸；干净脱战不炸；花粉被动对标记敌人掉血。

### Task 2: 索取（B · 蜂后）

**Files:**
- Modify: `coding/src/main/java/io/madoka/magic/spell/TakeSpells.java`
- Modify: `coding/src/main/java/io/madoka/magic/spell/HoneySwarm.java`
- Modify: `coding/src/main/java/io/madoka/magic/spell/MadokaSpellEffects.java`（`beeSting`）
- Modify: `coding/src/main/java/io/madoka/magic/spell/SpellEffects.java`（illusion/dandelion 被动注册）
- Modify: `coding/src/main/java/io/madoka/magic/spell/SpellPreview.java`
- Modify: `coding/src/main/resources/data/madoka_magic/magical_girls/take.json`
- Modify: `coding/src/main/resources/data/madoka_magic/spells/bee_sting.json`、`swarm_call.json`
- Modify: `coding/src/main/resources/data/madoka_magic/spells/illusion.json`、`dandelion_drift.json`（active:false）
- Delete: `honey.json`、`injection.json`；`spells/index.json`、语言同步

**Interfaces:**
- `beeSting`：命中时复用 `TakeSpells.injection` 的抽血/回魔参数，叠 1 层「被索取」；参数放进 `bee_sting.json`。
- `HoneySwarm.tickFlight`：伤害后清除目标水平 `deltaMovement` 或用无击退伤害源；命中调用蜂蜜减速/黏滞；击杀仍归 owner。
- `illusion` 被动：复用 `TakeSpells` 的 `Illusion`/`onChangeTarget`/`tickIllusion`，改为蜜蜂命中概率触发；参数放 `illusion.json`。
- `dandelion_drift` 被动：低血量/受击触发一次位移+缓降，长冷却；参数放 `dandelion_drift.json`。
- `take.json`：`skills: ["bee_sting","swarm_call"]`，`passives: ["selfish_eye","illusion","dandelion_drift","obsession","ember"]`。

- [ ] **Step 1: 数据** 改 `take.json`、`bee_sting.json`（inject 参数）、`swarm_call.json`（honey 参数）、`illusion.json`/`dandelion_drift.json`（active:false + 被动参数）；删除 `honey.json`/`injection.json`；同步 `spells/index.json`。
- [ ] **Step 2: 代码** `beeSting` 注入；`HoneySwarm` 无击退 + 蜂蜜；`illusion`/`dandelion` 被动注册；`SpellEffects`/`SpellPreview`。
- [ ] **Step 3: 验证** `build --offline`；进游戏：B 只有蜂刺/蜂群；蜂群不推怪、会减速；蜂刺抽蓝/回血；被击低血触发蒲公英；蜜蜂击杀归玩家。

### Task 3: 赎罪（C · 蓝刺芹）

**Files:**
- Modify: `coding/src/main/java/io/madoka/magic/event/TaintEvents.java`
- Modify: `coding/src/main/java/io/madoka/magic/spell/AtonementPassives.java`
- Delete: `coding/src/main/java/io/madoka/magic/spell/PromiseState.java`
- Modify: `coding/src/main/java/io/madoka/magic/data/PlayerMadokaData.java`
- Modify: `coding/src/main/java/io/madoka/magic/network/MadokaNetwork.java`（协议 22→23）
- Modify: `coding/src/main/java/io/madoka/magic/client/ClientMadokaState.java`
- Modify: `coding/src/main/java/io/madoka/magic/event/PlayerEvents.java`
- Modify: `coding/src/main/java/io/madoka/magic/data/PlayerTransformation.java`
- Modify: `coding/src/main/java/io/madoka/magic/spell/SpellPreview.java`
- Modify: `coding/src/main/resources/data/madoka_magic/magical_girls/atonement.json`
- Modify: `coding/src/main/resources/data/madoka_magic/spells/atonement_repay.json`
- Delete: `coding/src/main/resources/data/madoka_magic/spells/unpayable_promise.json`
- Modify: `coding/src/main/java/io/madoka/magic/spell/MadokaSpellEffects.java`（移除 `unpayablePromise` 注册）
- `spells/index.json`、语言同步

**Interfaces:**
- `TaintEvents.onLivingHurt` 在 `PromiseState.reduceIncomingDamage` 原位置（约 100 行）改为读 `SpellRegistry.get("atonement_repay").parameter("reduction")`（默认 0.15）并乘算；保留旧 5% 回魔在 `onTakeDamage` 的 REPAY。
- `AtonementPassives.REPAY`：保留 5% 伤害回魔；`atonement_repay.json` 加 `parameters.reduction = 0.15`。
- `sin_mark` 在 171 行继续用减伤后的 `event.getAmount()` 记账。
- 删除 `PromiseState` 及 `PlayerMadokaData`/`ClientMadokaState`/`MadokaNetwork`/`PlayerEvents`/`PlayerTransformation`/`SpellPreview` 中所有 promise 字段/包；协议 23。
- `atonement.json`：`skills: ["thorn_embrace","redemption_blade"]`，`passives: ["sin_mark","atonement_repay","obsession","ember"]`。

- [ ] **Step 1: 代码** `TaintEvents` 15% + REPAY；`AtonementPassives`；删除 `PromiseState` 及同步字段；协议 23。
- [ ] **Step 2: 数据** `atonement.json`、`atonement_repay.json`；删除 `unpayable_promise.json`；`spells/index.json`；语言。
- [ ] **Step 3: 验证** `build --offline`；进游戏：C 只有荆棘/刃；`atonement_repay` 面板显示 15% 减伤；固定伤害源实测承伤约 0.6375；`sin_mark` 记账为减伤后数值；联机协议 23。

### Task 4: UI / 数据 / 资源收尾

**Files:**
- Modify: `SpellPreview.java` all removed cases；`PassiveTree.java`（`passives` 集合/signature）、`PassiveTreeScreen` 自动；`ModParticles`（TULIP/WITHER 复用）；`DevotionVisuals`/`TakeVisuals`；`ContractWeapon`（保留 butterfly_slash/bee_sting）；`lang`；`textures/gui/spells`。
- Modify: `spells/index.json` final；`passive_trees/default.json` 的 `nature_refinement` 注释/签名。
- [ ] **Step 1:** 清理所有对已删除主动 id 的引用；`grep` 全仓确认。
- [ ] **Step 2:** `.\gradlew.bat build --offline`、`.\gradlew.bat runData --offline`，Expected: BUILD SUCCESSFUL；`loaded 3 magical girl(s)` 无 ERROR。
- [ ] **Step 3:** 客户端启动冒烟；轮盘/详情页只有 2 主动；被动列表正确；女巫形态 2 技能。

### Task 5: 文档 / 部署

- [ ] 更新 `docs/开发交接.md`、`docs/魔女待办.md`（技能数量/2 主动）、`docs/献身系技能设计.md`、`docs/赎罪系技能设计.md`、`docs/魔法少女技能设计.md` 的规则；`docs/文件索引.md` 的 spell 说明。
- [ ] 构建后覆盖 `D:\mc\.minecraft\versions\魔法少女：花与悲叹\mods\madoka_magic-1.0.13.jar`，记录 SHA256。
- [ ] 不 commit。

## Self-Review

- Spec coverage: A/B/C 的 2 主动、花落爆炸、蜂群无击退、C 固定 15%、数据/UI/协议均有任务。
- Step scan: 每步给出文件/方法/参数/命令；具体伤害数值允许实测微调。
- Type consistency: `atonement_repay` 的 `reduction` 参数名、`BlossomState.enterFall`、`HoneySwarm.tickFlight`、`SpellEffects.registerPassive` 与现有代码一致。
- Review Focus: 花落触发、C 顺序、蜜蜂击退、被动显示、星图、index.json 六项均有对应步骤。
- Proportion: 计划只固定接口、数据和验证，不写完整方法体。
