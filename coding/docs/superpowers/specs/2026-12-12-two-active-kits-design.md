# 三系魔法少女 2 主动重构 · 设计

2026-12-12。对象：`sacrifice` / `take` / `atonement` 三位可玩魔法少女。目标：每位固定 **2 个主动 + 3–5 个被动**；旧主动里保留最有辨识度的效果，其余并入现有主动或转为被动。新角色 D（爱恶 / 偶像）另开设计，不在本次范围。

## 目标

- **献身**：保留 `butterfly_slash` + `blossom`。`tulip_burst`、`wither` 并入 `blossom` 的花落爆炸；`pollen` 转为被动。
- **索取**：保留 `bee_sting` + `swarm_call`。`injection` 并入蜂刺；`honey` 并入蜂群；蜜蜂攻击不造成击退；`illusion`、`dandelion_drift` 转为被动。
- **赎罪**：保留 `thorn_embrace` + `redemption_blade`。删除 `unpayable_promise` 主动，改为被动 `atonement_repay`：固定 **15%** 减伤（数值数据驱动，实测再调）。
- 轮盘和详情页只显示 2 个主动；被动仍按角色显示；女巫形态各 2 个技能不变。

## 非目标

- 不改魔女形态技能、咒具、契约材料、22 个结界和被动星图的 50 节点结构。
- 不在本轮实现新角色 D（爱恶 / 偶像）；它的聚光 + 谢幕两主动设计另开。
- 不重做伤害公式和阵营层；数值先按占位，实测再调。

## 三系规格

### 献身（A · 蝴蝶）

| 技能 | 处理 |
|---|---|
| `butterfly_slash` | 保留；Lv1，斩击 + 蝴蝶标记，参数不变。 |
| `blossom` | 保留；Lv7，绽放/花落状态机不变；**花落时追加一次爆炸**。 |
| `tulip_burst` | 删除主动；范围与“给周围敌人补标记”并入花落爆炸。 |
| `wither` | 删除主动；伤害并入花落爆炸，不再单独扣 15% 生命或 +10 污染。 |
| `pollen` | 转为被动；对带蝴蝶标记的敌人持续掉血，参数可调。 |

花落爆炸：

- 触发点：**花落**（魔力耗尽进入的花落状态）。因脱战而干净结束的绽放只清加成、不爆炸，保留“拖不得”的风险。
- 范围 4 格；伤害 = 凋零的基础伤害 ×（1 + 当前绽放加成）+ 每层蝴蝶标记加成；给范围内敌人补 1 层标记（原郁金香爆）。
- 代价：沿用花落本身的属性下降与污染，不额外扣生命；原凋零的“用命/用污染”二选一取消。
- 视觉复用原凋零的爆发粒子 + 花粉扩散。

被动：`devotion_wing`、`pollen`、`obsession`、`ember`。

### 索取（B · 蜂后）

| 技能 | 处理 |
|---|---|
| `bee_sting` | 保留；并入 `injection`：命中抽少量魔力/生命，并叠 1 层“被索取”（每层受伤 +5%，最多 3 层）。 |
| `swarm_call` | 保留；蜜蜂攻击**不造成击退**；蜜蜂命中施加减速/黏滞（原 `honey`）。 |
| `injection` | 删除主动；效果并入蜂刺。 |
| `honey` | 删除主动；效果并入蜂群命中。 |
| `illusion` | 转为被动：蜜蜂命中概率让目标短暂攻击附近同伴。 |
| `dandelion_drift` | 转为被动：低血量/受击时触发一次蒲公英逃生，长冷却。 |

被动：`selfish_eye`、`illusion`、`dandelion_drift`、`obsession`、`ember`。

蜜蜂不击退：蜂群的目标是“黏住、持续消耗”，不是把敌人推出控制区；蜂刺负责榨取，蜂群负责控场。

### 赎罪（C · 蓝刺芹）

| 技能 | 处理 |
|---|---|
| `thorn_embrace` | 保留；Lv1，定身、持续伤害、主动攒罪责、反刺。 |
| `redemption_blade` | 保留；Lv5，消费罪责爆发，自伤反噬。 |
| `unpayable_promise` | 删除主动；改为被动 `atonement_repay`。 |

`atonement_repay` 被动：

- 固定 **15%** 减伤；与角色 `damage_taken = 0.75` 相乘结算；数值放 `spells/atonement_repay.json` 的 `parameters.damage_reduction`。
- 减伤后的实际伤害再记入 `sin_mark` 的罪责账本，避免“减伤前记账”。
- 不再有约定池、目标、到期返还和 32 格限制；她只是学会了把每一笔债少背一点。
- 15% 是占位值，实测后只改数据。

被动：`sin_mark`、`atonement_repay`、`obsession`、`ember`。

## 数据与代码影响

- `magical_girls/*.json`：`skills` / `passives` 数组改为上表；`planned_skills` 清空。
- `spells/index.json`：移除被删除的主动 id；`pollen`、`illusion`、`dandelion_drift`、`atonement_repay` 以 `active: false` 保留。
- 删除或停止注册：`tulip_burst`、`wither`、`honey`、`injection`、`unpayable_promise` 的主动 JSON/类/派发分支；能复用的代码并入现有主动或被动。
- UI：`SpellWheelScreen`、`MagicalGirlInfoScreen`、`MadokaHud` 只列 2 个主动；被动列表增加新被动；轮盘/数字键不再指向已删除技能。
- 语言与图标：删除主动名称/描述；新增/复用被动名称与图标；`spells` 的 tooltip。
- `passive_trees/default.json` 的 50 节点结构不动；角色“性质”节点仍用其专属被动，新增被动只作为角色被动显示。
- 女巫形态 `witch_form.skills` 保持各 2 个；`half-witch` 使用改造后的 2 主动。

## 验证

- `gradlew build --offline`、`runData --offline`。
- 进游戏：A 只有斩击/花期，花落爆炸；B 只有蜂刺/蜂群，蜜蜂不击退且能减速/抽蓝；C 只有荆棘/赎罪之刃，`atonement_repay` 固定减伤且罪责记账正确；轮盘/详情页/数字键没有已删技能；女巫形态不变。
- C 的 15% 用固定伤害源对比开关前后的实际承伤；A 的花落爆炸用带标记/不带标记两目标对比；B 的蜂群用近战怪确认不被推走。

## 留给实现

- 花落爆炸的基础伤害、标记加成、范围；`pollen` 被动每跳伤害/间隔；`illusion` 触发概率/持续；`dandelion_drift` 触发血线/冷却/位移方式；`atonement_repay` 的 15% 和结算顺序。均可按实测微调，不改变上面的结构。
