 # Block Health（方块血量）

  Minecraft 1.21.1 NeoForge 前置库模组：为世界中的方块提供血量系统，可作其他模组（如 Blockdustry）的前置。

  ## 功能
  - 每个方块拥有独立血量（默认按硬度推导，可逐方块覆盖）
  - 伤害源：玩家挖掘/攻击、爆炸、远程投射物（箭/三叉戟），药水效果不影响方块
  - 血量归零时破坏方块（可配置掉落），触发可取消的击破事件
  - 受损方块显示裂纹纹理，重进世界后保留
  - 血量随存档持久化

  ## 依赖
  - NeoForge 21.1.235，Minecraft 1.21.1

  ## 配置
  `config/blockhealth-common.toml` 可调：血量公式、掉落开关、各伤害源系数、裂纹显示阈值等。

  ## 开发者 API
  - `BlockHealthApi`：getHp / getMaxHp / damage / heal / setHp / remove，`DamageType` 枚举标识伤害来源
  - 事件：`BlockHealthDamageEvent`（伤害前，可取消/修改伤害值）、`BlockHealthBreakEvent`（击破，可取消）

  ## 许可证
  MIT