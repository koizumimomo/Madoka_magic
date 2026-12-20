# 偶像（爱恶）· 实现记录

2026-12-16。第四位可玩魔法少女 `idol`；同日按方案一把聚光与注视为常驻被动，新做第二主动「华彩乐章」与「喝彩」资源。

## 定位

- 名称：偶像；性质：爱恶型；定位：舞台爆发型。
- 色彩：樱粉主题（ink `#1B0E18`、wine `#3A182C`、plum `#6E2749`、roseDeep `#A63A63`、rose `#E56593`、blush `#FFA3C2`、gold `#FFD3A8`、cream `#FFF2F7`），主色 `primary_color` 为 `#E56593`；魔女形态仍为黑紫系列。
- 契约材料：祈愿红玫瑰 `wish_red_rose`（虞美人 + 紫水晶在祭坛祈愿）；契约物品 `contract_idol`。
- 魔女：偶像的魔女；魔女化使用同一套技能与黑紫粒子，`witch_idol` 为最小维度（无专属场景/首领战，后续补）。

## 主动

| 技能 | 参数 | 效果 |
| --- | --- | --- |
| 华彩乐章 `idol_cadenza` | CD 20s，魔力 24，解锁 10 | 两波小范围音符（半径 3，攻击力 45%）→ 三波中等范围（半径 3.5，攻击力 75%）→ 终章大范围（半径 7.5，175% 攻击力 + 每名注视者 0.2，软上限 20）。每波命中敌人时，每名观众（最多 20）提供 1 点喝彩 |
| 谢幕 `idol_finale` | CD 24s，魔力 24，解锁 50 | 半径 12、竖向 4 的大范围爆发，基础 8 + 每点喝彩 0.15；施放后清空喝彩，并在施法者屏幕拉开帷幕 |

## 被动

- 聚光 `idol_spotlight`：变身后头顶聚光灯常驻跟随，看向自己的敌怪自动挂目光标记并计入观众；0 名观众只留很淡的地面光圈，光束与光圈亮度随观众数提升（0 人时第一人称隐藏光束）。
- 注视 `idol_gaze`：24 格、80° 视锥内有视线且正看向自己的存活实体（任意生物/玩家，不可见/旁观者除外）每名提供攻击 +1、护甲 +1、韧性 +0.5、造成伤害 +4%，上限 10 名；每 5 tick 重算。目标为 Mob 时若正以偶像为目标也视为注视。
- 喝彩 `idol_cheer`：上限 100；华彩乐章每波命中按当前观众数（软上限 20）获得喝彩；HUD 元素 `idol_cheer` 注册在 `HudLayout`，可在 HUD 编辑界面中拖动、缩放、显隐。
- 执念 / 余晖：与其他角色共用。魔女形态保留聚光、注视、喝彩。

## 视觉

- 粒子由 `coding/tools/render-idol-fx.mjs` 用 PixelFX 生成：正常 / 黑紫各 10 组（`idol_*`、`idol_witch_*`），共 284 帧。
- `IdolVisuals`（客户端 `AFTER_PARTICLES`）：
  - 每名看向偶像的敌怪头顶绘制目光标记：`idol_mark` 循环常亮、外圈旋转；视线断开后播放 `idol_mark_fade` 12 tick 消散。
  - 偶像周身环绕 6 枚喝彩/玫瑰花瓣；背后渲染 `idol_mote_loop` 星辉法阵，不再渲染脚下法阵（`MagicalGirlCircleVisuals` 对 idol 跳过）。
  - 常驻聚光灯：脚下 `idol_spotlight_ring` 地面光圈 + 头顶 `idol_spotlight_loop` 光束；第一人称自身隐藏光束，其他玩家与第三人称可见；亮度随观众数通过客户端扫描调整。
  - 魔女形态全部换用 `idol_witch_*` 黑紫系列。
- `IdolCurtainOverlay`：谢幕时全屏幕布从中央向两侧拉开并淡出；通过 `MadokaNetwork.IdolFx` 通知施法者。
- 华彩乐章音波方块：每波通过 `IdolWaveFx` 同步，`IdolVisuals` 用 PixelFX 生成的方块贴图（`textures/entity/idol_wave_cube.png` / `idol_witch_wave_cube.png`，`coding/tools/render-idol-wave-cube.mjs`）绘制真正的小立方体；每波一圈小方块绕中心旋转并向外扩散到技能半径，方块高度按音频均衡器起伏后淡出；终章额外带一圈反向旋转的内环与更亮的色泽。协议 26。
- 喝彩 HUD：`IdolCheerHud` + `ClientIdolState`，通过 `MadokaNetwork.IdolCheer` 同步。

## 尚未实现 / 后续

- 每位魔法少女的星图布局已实现并重画：献身·蝴蝶（双瓣翅+身体）、索取·花（中心辐射三片闭合花瓣）、赎罪·荆棘冠（带尖刺荆棘环+折线棘藤）、偶像·麦克风（见 `default.json` 的 `layouts`）。
- 2026-12-16 第二轮测试修正：偶像专属粉色灵魂宝石与信息页配色；背面星辉法阵后移 0.3 格并放大到约 1.8 倍；聚光灯改为平滑 3D 光锥（0 观众也保留淡光锥）；华彩乐章每波加密为多圈方块并放慢扩散，终章/谢幕粒子改为贴地平面扩散；修复不持伴生武器时技能伤害被压成 1 的问题并上调偶像伤害；旧版通用悲叹之种彻底移除；夜视在切换维度/重生/登录/确认契约时强制重挂无限时长。
- 以上新内容尚未实机验收。
- 2026-12-16 第三轮测试修正：循环粒子改为无缝采样且星辉法阵 `mote_loop` 提升到 32 帧；`idol_finale` 重画为无矩形幕布边框的贴地放射星芒；新增魔法少女技能共用伤害类型「魔力冲击」`madoka_magic:magic_burst`（挂 `minecraft:bypasses_cooldown` 无视受击无敌帧，偶像/献身/索取/赎罪与魔女形态技能均已切换，普通近战仍为原版 `playerAttack`）；训练假人 `dummmmmmy` 伤害颜色由 `DummyDamageColorInjector` 自动写入 `#FF66B0` 粉色；偶像技能的假人目标判定兼容 `dummmmmmy` 与盔甲架。
- 偶像魔女的专属结界场景、首领 AI、悲叹之种/魔女之吻藏品与咒具（2026-12-16 决定暂缓，先把其他魔女结界优化完再做）。
- 偶像契约武器（`ContractWeapon.forTheme("idol")` 为 null，不变身发武器）。
- 童话/剧场进入结界、成神线权柄。
- 2026-12-17 BGM 合并：偶像变身曲与偶像魔女战曲已从独立客户端模组 `rose_ui_tweaks` 并入主模组，命名空间改为 `madoka_magic:music.idol_transform` / `madoka_magic:music.idol_witch_battle`；信息页播放器、开关配置 `config/madoka_magic-idol-bgm.txt`、键位冲突文字配色一并迁入，原 tweak jar 已停用备份。
