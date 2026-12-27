# 北小艾（拒否）NPC

2026-11-25。制作人正式命名为「北小艾」，魔法少女性质为「拒否」。模型来自工作区 `model/silver_oc/actions`。首件商品为枫糖浆。

实体、刷怪蛋、模型和配置的内部标识继续使用 `silver_girl`，保证此前召唤的 NPC 和存档可直接沿用。中文显示名为「北小艾」，英文为 Bei Xiaoai，刷怪蛋说明保留性质。

## 生成

- 2026-12-25 实装。原版各类村庄各生成 1 只：区块加载时检查 `StructureTags.VILLAGE` 的村庄起始区块，下一个服务端 tick 在已加载村庄内取出现最多的地面高度、靠近村庄中心的平地生成，并把村庄起始区块记入主世界存档 `data/madoka_magic_silver_villages.dat`，重进不重复。`silver_girl.village_spawn` 可关闭。
- 野外按低概率刷新：每 `wild_spawn_interval`（默认 200）tick 每名玩家按 `wild_spawn_chance`（默认 0.01）掷点，在距玩家 `wild_min_distance`–`wild_max_distance`（默认 24–48 格）内的已加载区块找地面生成；避开村庄；`wild_nearby_radius`（默认 96 格）内达到 `wild_nearby_max`（默认 1）只后暂停。受 `doMobSpawning` 影响。
- 配置均在 `serverconfig/madoka_magic-npc.toml` 的 `silver_girl.*`；实现见 `event/SilverGirlSpawnEvents.java`。

## 行为

- 平时缓慢游走、看向附近玩家，不注册近战攻击或受伤反击目标。普通人、魔法少女、半魔女化玩家均不会被主动攻击。
- 签约且没有走魔女路线的玩家，在北小艾平静时右键打开原版商人界面。默认 1 颗绿宝石换 1 瓶枫糖浆，价格可在存档的 `serverconfig/madoka_magic-npc.toml` 中调整 `silver_girl.maple_syrup_price`（1–64）。旧存档会补全空的交易清单。
- 购买枫糖浆解锁「憧憬成为魔法少女，结果……」。拾取物品、只打开交易页均不触发。枫糖浆可堆叠 16 瓶，饮用恢复 3 点饥饿值，生存模式返还玻璃瓶。
- 发现视线内的非创造、非旁观魔女玩家时变身，播放紫水晶音效，爆发拒否符印，显示银白/淡紫色专属脚下法阵、反向旋转的小型头顶断环，以及环绕身体的三种拒否符印。使用同一个人物模型，未另造服装。尝试保持约 12 格距离，靠近时后退，太远时接近。
- 每 4 秒在目标玩家**施法瞬间的位置**留下一个直径 4 格的固定雨云法阵。预警 1 秒后下雨 5 秒，每秒造成 4 点魔法伤害。移出雨柱即可躲避，雨云不追踪玩家。
- 成功受伤且存活时，立即停止移动、追击和交易，以鸭子坐（W 坐姿）捂脸哭泣 20 秒：膝盖向前分开，小腿向身体两侧折回；再次成功受伤会重置时长。哭泣期间周围半径 12 格下粒子雨，每秒造成 2 点魔法伤害。雨幕影响范围内的生物和玩家，排除她自己、其他同类 NPC、创造和旁观玩家。
- 哭泣优先于对魔女的战斗。哭泣结束后重新判断是否仍有可见魔女；失去目标后短暂保留变身状态，再恢复普通状态。
- 各雨云是独立实体，支持同场多云与多人同步。NPC 死亡/被移除、雨幕超时、哭泣停止后清理对应效果；哭泣、形态、施法冷却和雨幕状态保存到实体 NBT。

## 召唤与配置

创造物品栏可找「北小艾刷怪蛋」，也可以使用：

```mcfunction
/summon madoka_magic:silver_girl ~ ~ ~
```

可调参数位于世界的 `serverconfig/madoka_magic-npc.toml`，包括生命、移动速度、视距、保持距离、两种雨幕的半径与伤害、云高、哭泣时长、预警、持续时间、施法间隔与伤害脉冲间隔。不改传送门、武器限制或铭刻代码。

## 资源

- 几何：`assets/madoka_magic/geo/silver_girl.geo.json`。
- 原图：`assets/madoka_magic/textures/entity/silver_girl.png`，1024×1024。
- 动画：`assets/madoka_magic/animations/silver_girl.animation.json`。保留原八个动画，追加 `animation.silver_oc.sit_cry`：上身沿用捂脸哭泣循环，下身改为双腿镜像的鸭子坐，并补偿脚掌旋转以贴地。第三轮按 GeckoLib 的横向镜像修正外展方向，让膝盖朝两侧分开、小腿和脚掌折到臀部外侧，避免向内挤合。
- 导入入口：`tools/install-silver-girl-assets.mjs`，不会修改原始模型和动画。
- 雨云专用法阵：`textures/particle/silver_rain_circle.png`，PixelFX 原创 512×512 透明贴图，替换初版复用的 64×64 粗线法阵。主环 2 像素，其余纹样以 1 像素线条为主，包含外圈刻度、24 个符文、交错几何、雨滴与四芒星。生成脚本为 `tools/render-silver-rain-circle.mjs`，使用本机 `.tmp/pixelfx-upstream`。其他魔法少女/魔女的法阵贴图保持原样。
- 雨滴和云雾继续使用原版粒子；程序控制范围、发射与回收，不增加依赖。
- 发光层为同目录 `silver_rain_circle_glow.png`，由 PixelFX 独立绘制柔光并预乘颜色。运行时用原版叠加混合渲染，保留细线主层，支持上下两面和轻微明灭，不依赖光影包；不改世界的实际光照等级。

## 拒否形态特效

- 专属法阵为 `textures/particle/denial_circle.png`（512×512），不再借用雨云图案。八处开放边界、向外打开的门框、双层刻度与细符文包围中央封闭门扉；配色为银白、淡紫和低饱和蓝色。独立 `denial_circle_glow.png` 提供叠加柔光。
- 脚下法阵半径 1.05 格，头顶小断环半径 0.29 格，分别缓慢正反旋转。头环保持魔法少女的细环形状，不改成魔女的四芒星冠。
- 三枚 32×32 透明符印：断开界环、外展门框、破裂菱形门印，文件为 `denial_sigil_0/1/2.png`。变身瞬间通过注册粒子 `madoka_magic:denial_sigil` 爆发 24 枚，寿命 24 tick，随风向外微升并淡出。
- 持续环绕采用实体局部空间的六枚符印，跟随 NPC 移动、不留脱离主体的尾团；时间取实体 tick 加插值，不依赖帧数。每个 NPC 最多六枚，24 格外减为三枚、48 格外停止；减少粒子设置为三枚，最少粒子设置为两枚。
- 恢复普通形态、死亡或隐形时，形态法阵和环绕立即停止；已发出的变身爆发粒子自然结束。独立雨云遵循原有持续时间，不因停止变身而提前消失。
- 绘制入口：`tools/render-denial-form.mjs`；运行时：`client/renderer/DenialFormRenderer.java`。开发预览与日志仅保存在工作区 `.tmp/beixiaoai-denial-qa`。

## 验证

- 拒否形态独立客户端检查通过：真实可见魔女触发变身与新符印爆发，中文姓名/性质/刷怪蛋说明正确；已检查白天、俯视、夜间、与雨云同屏及恢复普通形态。日志 `.tmp/beixiaoai-denial-qa/client.log`，七张截图在同目录 `client/screenshots`。未安装 Curios、AC 或灾变。
- 接入拒否特效后的独立服务端回归通过（一个 GameTest，覆盖中立/交易资格/魔女索敌/固定雨云/哭泣伤害与边界/存档/清理多个断言）：`.tmp/beixiaoai-denial-qa/server.log`。五张 RGBA 贴图的尺寸、透明边缘、预乘柔光和粒子纹理引用检查通过，见同目录 `assets-check.json`。
- 服务端 GameTest：旧版普通人与魔法少女不触发攻击、原空交易表、可见魔女变身、原有魔女阵营保护不拦截 NPC、固定四格云、真实伤害、十二格哭泣边界、停止追击、存档状态及雨云清理均通过。日志：工作区 `.tmp/silver-npc-qa/server-3.log`。
- 独立客户端实机通过：模型和原始贴图正常加载，待机、坐下捂脸循环（含侧面视角）、变身光环、十二格雨幕与固定小雨云均已检查。未安装 Curios、AC、灾变。日志：`.tmp/silver-npc-qa/client-final.log`；六张截图在同目录的 `client/screenshots`。
- 第二轮外观修订：鸭子坐替换前伸坐姿；PixelFX 重画细线法阵并提高主环的白天对比度。已复查正面近景、侧面、十二格雨幕和小雨云；日志 `.tmp/silver-npc-v2-qa/client-final.log`，截图在 `client/screenshots`，法阵平面预览为 `.tmp/silver-npc-v2-qa/circle-preview.png`。本轮不改 NPC 战斗数值或目标规则。
- 第三轮外观修订：修正腿向内收的问题，补独立叠加柔光。独立客户端已检查正面、侧面、俯视、白天/夜间法阵，以及从下方观察悬空法阵。日志 `.tmp/silver-npc-v3-qa/client.log`；八张实机截图在同目录 `client/screenshots`，发光预览 `circle-glow-preview.png`。
- 资源检查：模型/贴图与原动作版逐字节一致，九个动画中的骨骼引用全部有效；展示环恢复后的转轴首尾、8400 tick 附近和长时间时钟连续性检查通过。仓库版传送门和武器/铭刻代码校验保持一致。

展示环已单独恢复本机的独立转轴整圈计时，移除统一 8400 tick 回绕。仓库版传送门、武器强制伤害限制和铭刻系统保持原样。

2026-12-25 交易回归覆盖旧存档、商人界面、错商人、错物品、预览、真实扣款与取货解锁、饮用及返瓶。客户端与服务端测试保留在工作区 `.tmp/ovation-qa`。
