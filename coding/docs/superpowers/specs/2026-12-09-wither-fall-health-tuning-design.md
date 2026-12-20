# 悼亡结界：坠落回程与血量调整（短设计）

2026-12-09。接在 `2026-12-09-wither-barrier-scene-design.md` 之后，属于同一场景的调优。

## 问题

- 玩家测试后反馈：掉到断裂台地下面后回不来。当前救援只覆盖脚部 y<7（灰烬底）；断裂台地高度在上一版被压到 8–11、相邻差 ≤1，实际看起来「全是一个高度」，且低台被 2–3 格台壁挡住时救援不会触发。
- 玩家希望台地在当前高度上下约 3 格浮动，形成明显高低差。
- 满纯度悼亡魔女是 300 HP。原因是 `run/defaultconfigs/madoka_magic-witches.toml` 的 `[wither] max_health=300.0`；`WitchAttributeConfig` 只在 `max_health=0` 时走「档位基础值 × 纯度加成」，所以 300 是写死的，纯度只影响攻击。
- 变形魔女检查：`WitchTiers.of("gluttony")` 是论外档，但配置是 `max_health=0`，已经按 200 × 2.5 = 500 走纯度；不需要改。

## 决定

- **坠落：C 浅化/阶梯化台地**。台地高度改为 7–13（以约 10 为基准 ±3），相邻差允许 1–3；在 2–3 格高差的裂口里砌 3 格宽两级台阶，让变身态（常驻跳跃提升 III）能从低台自己爬回主路或竞技场；保留 y<7 的救援作为兜底。
- **血量：悼亡满纯度 500**。`[wither] max_health` 改为 0，护甲保留 4；变形不动。

## 实现

- `WitherSceneLayout.plateauHeight` 改为中频值噪声：高度 7–13，相邻格高度差 ≤3；纯测试断言范围与场内高差。
- `WitherBarrierScene.buildFractures` 在相邻高差 ≥2 的裂口里补 3 格宽、两级台阶（gap1 = lower+1，gap2 = lower+2），支撑柱落到 y=5；主路每 8 格在走廊边缘保留两级回程台阶。
- 保留 `BarrierGuardEvents` 的 y<7 救援，防止玩家还是掉到灰烬底。
- `run/defaultconfigs/madoka_magic-witches.toml`：`[wither] max_health 300 → 0`；测试存档的 `serverconfig/madoka_magic-witches.toml` 同步改为 0（改前备份原文件）。
- 不改 gluttony。

## 验证

- 纯布局测试：高度 7–13、相邻差 ≤3、场内有明显高差；台阶位置确定。
- `gradlew build --offline` + `runData --offline`。
- 进游戏：变身状态掉到低台地，能跳回主路；满纯度 wither 血量 500；普通坠落仍由救援兜底。

## 留给实现

- 噪声参数、台阶密度和方块材质按实机观感微调；不改变「台地可爬回主路」的目标。

## 2026-12-09 追加：穹顶、接地与独立随机台地

- **穹顶**：竞技场加抛物线石穹顶（半径 22、顶心 y=23，顶心哭曜石兼旧场景升级标记）；北门上方留 3 格高开口，凋零（3.5 格高）进不去，玩家可通行。结界原有的 `ExplosionEvent.Detonate` 与 `EntityMobGriefingEvent` 已禁止凋零破坏方块，穹顶本身不需要特殊材质。`BarrierScenes.hasEnclosedArena` 纳入 wither，`enclosedArenaPoint` 返回墓台地面，避免首领/出口门落在穹顶顶面。
- **台地高度**：每块 12×12 独立 hash 7–13，替换原来的平滑噪声；`groundPlateaus` 用「顶块 + 两层身块」识别实际顶面，把暴露边缘从灰烬底补到台地底部，旧场景也能补。竞技场外 27–31 缓冲带也补实到灰烬底，避免外圈悬空。`crackSteps`/`carveHighEdge` 让 2–6 格高差都能爬：低边抬 1 格，裂口两阶，5–6 格时把高边顶块削低 1 格并接地。
- **玫瑰**：穹顶下用墓台地面高度，避免 `getHeight` 落到穹顶顶面；穹顶外仍按地表。
- **旧遭遇**：进入时补穹顶与接地；独立随机台地只对新遭遇生效。
- **验证**：纯布局测试覆盖穹顶覆盖/门洞净高/台阶序列；`gradlew compileJava --offline` 通过；实机由制作人验证建新遭遇后的台地观感、穹顶包围与首领/出口位置。
