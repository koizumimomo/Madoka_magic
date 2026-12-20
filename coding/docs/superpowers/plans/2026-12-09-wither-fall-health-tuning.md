# 悼亡结界坠落回程与血量调整 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让变身态玩家能从断裂台地低处自己爬回主路/竞技场，并把满纯度悼亡魔女血量改成 500。

**Architecture:** 平滑 `WitherSceneLayout.plateauHeight` 的相邻高度差，并在主路两侧加两级台阶；`run/defaultconfigs` 的 `[wither] max_health` 改为 0，让 `WitchAttributeConfig` 走论外档 200 × 满纯度 2.5 = 500。变形魔女已经按 0 配置走同一公式，不改。

**Tech Stack:** Java 17、Minecraft Forge 1.20.1、Gradle。

**Spec:** `coding/docs/superpowers/specs/2026-12-09-wither-fall-health-tuning-design.md`

> 2026-12-09 更新：玩家实测后要求台地更有高低差；先改为 7–13/相邻 ≤3，后又要求每块独立随机、接地并给竞技场加穹顶。最终实现以 `WitherSceneLayout` 与 spec 的「2026-12-09 追加」段为准。

## Global Constraints

- 不自动 commit；改动留在工作区，提交等用户确认。
- 保留 `BarrierGuardEvents` 的 y<7 坠落救援作为兜底；不扩大救援线。
- 只改 wither 场景与 wither 配置；gluttony 的配置已经是 0，不动。
- 测试存档配置修改前先备份为 `.bak`；默认配置只改 `[wither] max_health`。
- 验证：纯布局测试 + `gradlew build --offline` + `runData --offline`；实机爬台与血量由用户测试。

## Review Focus

- **相邻台地高度差**：任何相邻格高度差必须 ≤1，否则跳跃提升 III 仍可能跳不上。
- **主路回程**：主路边缘每 8 格要有两级台阶，能从台地走到主路。
- **救援兜底**：掉落灰烬底仍会传回出生台/最近主路/竞技场。
- **血量配置**：满纯度 wither 500；低纯度按 200×纯度倍率；gluttony 不变。
- **存档配置**：测试存档的 `[wither] max_health` 要同步为 0，旧 300 会覆盖默认。

---

### Task 1: 平滑台地高度与主路回程台阶

**Files:**
- Modify: `coding/src/main/java/io/madoka/magic/dimension/WitherSceneLayout.java`
- Modify: `coding/src/main/java/io/madoka/magic/dimension/WitherBarrierScene.java`
- Test: `coding/tools/wither-layout-test/WitherLayoutTest.java`

**Interfaces:**
- `WitherSceneLayout.plateauHeight(long seed, int gx, int gz) -> int`（签名不变，高度改为平滑 8–11）
- `WitherSceneLayout.noise(long seed, float x, float z) -> float`（新增，输出 [-1,1]）
- `WitherBarrierScene` 在 `buildFractures` 里按相邻高度补台阶；在 `buildRoute` 里每 8 格加两侧回程台阶。

- [ ] **Step 1: 先写失败测试**

在 `WitherLayoutTest` 里加：
```java
for (int gx = -4; gx < 4; gx++) {
    for (int gz = -9; gz < 2; gz++) {
        int h = WitherSceneLayout.plateauHeight(seed, gx, gz);
        int east = WitherSceneLayout.plateauHeight(seed, gx + 1, gz);
        int south = WitherSceneLayout.plateauHeight(seed, gx, gz + 1);
        check(Math.abs(h - east) <= 1, "east neighbour height step <= 1");
        check(Math.abs(h - south) <= 1, "south neighbour height step <= 1");
        check(h >= 8 && h <= 11, "plateau height 8..11");
    }
}
```
Run 测试，Expected: FAIL（当前独立 hash 高度差可能 >1）。

- [ ] **Step 2: 实现平滑高度**

`WitherSceneLayout` 加 `noise`（与 `BarrierScenes.noise` 同样的 value noise：低频、smoothstep、`hash(seed,x,z)` 取 [0,1) 再映射到 [-1,1]）。`plateauHeight` 改为：
```java
float n = noise(seed ^ 0x57495448L, gx * 0.28F, gz * 0.28F);
return Math.max(8, Math.min(11, 9 + Math.round(n * 2.0F)));
```
Run 测试，Expected: PASS；如果仍有相邻差 2，降低频率到 0.22 或振幅到 1.6，直到 PASS。

- [ ] **Step 3: 断裂台地边缘补台阶**

`WitherBarrierScene.buildFractures` 在放完一块台地后，比较东/南邻格高度；若高差 ≥2，在低侧格边缘 1 格宽处抬高 1 格（高差 3 时再内移一格抬高 1 格），形成可跳的台阶。只加在低侧格上，不改变高侧格。

- [ ] **Step 4: 主路两侧加回程台阶**

`WitherBarrierScene.buildRoute` 每 8 个 dz（跳过 z>-30 与 z<-86）在主路两侧各放两级台阶：
- `x = centerX ± 3`，y = `surface - 1`
- `x = centerX ± 4`，y = `surface - 2`
每级用 `Blocks.COBBLED_DEEPSLATE`，下方从 y=4 到台阶底放支撑柱；台阶不挡主路中心 3 格。

- [ ] **Step 5: 编译与纯测试**

Run: `javac ... WitherSceneLayout.java WitherLayoutTest.java && java ... WitherLayoutTest`
Expected: `WitherLayoutTest: all checks passed`。
Run: `.\gradlew.bat build --offline`
Expected: BUILD SUCCESSFUL。

---

### Task 2: 悼亡血量改 500（配置）

**Files:**
- Modify: `coding/run/defaultconfigs/madoka_magic-witches.toml`
- Modify (external test saves): `D:/mc/.minecraft/versions/魔法记录/saves/魔女测试2_0/serverconfig/madoka_magic-witches.toml`
- Modify (external test saves): `D:/mc/.minecraft/versions/魔法记录/saves/新的世界/serverconfig/madoka_magic-witches.toml`

**Interfaces:**
- `WitchAttributeConfig` 不需要改：`max_health=0` 时 `health = tierHealth(TIER_EXTRA) * (1 + purity/100 * 1.5)`，满纯度 = 200 × 2.5 = 500。
- gluttony 保持 `max_health=0`，已经满纯度 500。

- [ ] **Step 1: 改默认配置**

把 `run/defaultconfigs/madoka_magic-witches.toml` 的 `[wither] max_health` 从 `300.0` 改为 `0.0`；`armor` 保留 `4.0`。确认 `[gluttony] max_health` 仍是 `0.0`。

- [ ] **Step 2: 备份并改测试存档**

对两个测试存档的 `serverconfig/madoka_magic-witches.toml`：
1. 复制为 `madoka_magic-witches.toml.bak`。
2. 把 `[wither] max_health` 从 `300.0` 改为 `0.0`。
3. 不改 `[gluttony]`。

- [ ] **Step 3: 核对**

Run: `grep -A4 '^\[wither\]'` 三个文件，Expected: `max_health = 0.0`。
Run: `grep -A4 '^\[gluttony\]'`，Expected: 仍是 `0.0`。

---

### Task 3: 最终验证与文档

**Files:**
- Modify: `coding/docs/superpowers/specs/2026-12-09-wither-fall-health-tuning-design.md`（若实现有偏差）
- Modify: `coding/docs/魔女待办.md`、`coding/docs/开发交接.md`（补一句台地可爬回与 wither 500）

- [ ] **Step 1: 构建**

Run: `.\gradlew.bat build --offline`
Expected: BUILD SUCCESSFUL。
Run: `.\gradlew.bat runData --offline`
Expected: BUILD SUCCESSFUL，日志 `loaded 3 magical girl(s) and 26 spell(s)`，无 ERROR。

- [ ] **Step 2: 文档同步**

在 `魔女待办`/`开发交接` 的 wither 条目补：台地高度平滑到相邻 ≤1、主路两侧有回程台阶、满纯度 500；变形魔女已按 0 配置走纯度，不需要改。

- [ ] **Step 3: 汇报**

说明未运行实机；用户进游戏验证：变身态从低台跳回主路、满纯度 wither 500、灰烬底救援仍生效。不 commit。

---

## Self-Review

- Spec coverage: 相邻高度差、回程台阶、救援兜底、wither 500、gluttony 不动、存档配置均有任务。
- Step scan: 每步给出文件、签名、数值或命令；噪声参数允许按测试微调，符合 spec 的「留给实现」。
- Type consistency: `plateauHeight` 签名不变；`noise` 新增；`buildFractures`/`buildRoute` 使用现有方法名。
- Review Focus: 五个失败模式分别落到 Task 1（高度/台阶/救援）与 Task 2（血量/存档）。
- Proportion: 计划只固定接口、数值和验证，不写完整方法体。
