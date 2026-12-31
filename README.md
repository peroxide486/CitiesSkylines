# CitiesSkylines

_铸币ai啥也不会文档写的也糊涂_

## 快速开始

以下玩家操作均要求站在目标位置的可站立方块上（脚所在方块与头部为空、脚下为实心方块）。

1. 在希望作为城市中心的位置执行 `/city create Riverside`，获得中心周围 3×3 区块。
2. 走到相邻区块执行 `/city claim`。斜角相邻或已属于其他城市的区块会被拒绝；`/city info` 查看领地、居民和 POI 数量。
3. 站在住宅落点执行 `/city poi add home home`。
4. 站在农田工作锚点执行 `/city poi add farm farm 4`。锚点本身不要放作物；在半径 4 内的耕地上种小麦等作物。
5. 执行 `/citizen hire Riverside Farmer home farm`。市长或控制台可操作；新居民默认是农夫。
6. 白天居民会寻路到农田，到达后才能工作：每 20 tick 尝试收获一株成熟作物，成熟作物被收获并补种，掉落物留在原地。`/citizen list` 可看活动、位置与收获数。
7. `/citizen fire Farmer` 会先取消路线、移除 FancyNpcs 显示，再删除居民档案。

`config.yml` 可调城市上限、城市是否要求市长在线、传送距离、移动速度、最大并发路线、后台线程、搜索扩展数、走廊采样余量、昼夜与工作节奏、自动保存周期。

## PlaceholderAPI

占位符标识仍是 `citiesskylines`，目前按“作为市长的玩家”查询：

| 占位符 | 含义 |
| --- | --- |
| `%citiesskylines:city_name%` | 城市名；无城市返回空 |
| `%citiesskylines:city_chunks%` | 已认领区块数 |
| `%citiesskylines:city_citizens%` | 居民数 |
| `%citiesskylines:city_working%` | 当前活动为工作中的居民数 |
| `%citiesskylines:city_active%` | 城市是否激活：`yes` / `no` |

## 当前边界

- 仅落地住宅、农田和农夫。上游的规划师、建筑工、商业/工业/物流、分区政府、财政、城市等级、SQLite 迁移与离线区块 ticket 恢复未照搬。
- 寻路只识别整格通行与上下 1 格台阶；不处理门、活板门、半砖/楼梯形状、游泳、攀爬、跳跃物理与实体碰撞。NPC 是 FancyNpcs 的虚拟展示，沿路点平滑移动，不是拥有原生 AI 的实体。
- 工作区与住宅区块未加载时不会强制加载；等区块加载后再调度。默认只有市长在线时城市激活；`city.require-mayor-online: false` 仅用于无人值守展示或自动化测试。
- 农夫没有背包、种子或仓库扣减；掉落物留在世界，补种不消耗物品。这块在加入真实库存/经济前不应视为生产级经济实现。
- 当前实现优先保证正确性和可验证性：没有路径结果缓存、GDC 分层、共享距离场、拥挤让行或每 tick 固定采样预算；并发上限和主线程采样成本是第一批需要按服务器实测扩展的地方。
