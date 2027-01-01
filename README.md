# TKECivic 2.0.0

适用于 Paper 1.21.11 和 Java 21。一个插件负责国籍大厅、游戏菜单、国库、资源传送、领地操作、公共建筑及施工限制。AiPlayerPaper 独立运行。

## 构建

使用 JDK 21 或更高版本和 Gradle 9，在仓库根目录执行以下命令。构建使用 Paper API，以及本地服现有的 LuckPerms、Vault、WorldEdit、WorldGuard、Residence 和 ChestShop JAR。默认在相邻 MCSV/plugins 目录查找，可覆盖目录。

```powershell
gradle clean build
gradle clean build "-PpluginsDir=D:/Paper/plugins"
```

产物为 `build/libs/TKECivic-2.0.0.jar`。构建时自动运行 `policyTest`。测试覆盖施工命令、别名、execute 子命令、非施工命令和在线条件。

## 从旧版升级

1. 正常停服，备份所有世界和插件数据。移出 TKECivic 1.x、TKEGate、TKEWarehouse 三个旧 JAR，保留它们的配置目录。不要热重载。
2. 只放入新版 TKECivic。运行时需要 AuthMe、LuckPerms、WorldEdit、WorldGuard、Residence 及其依赖、Vault。经济服务沿用 EssentialsX。保留 DeluxeMenus 的 nation 菜单、EssentialsXSpawn 礼包、Multiverse 世界、ChestShop 和 QuickShop 配置。
3. 首次启动会复制旧 TKEGate/config.yml 到 TKECivic/gate.yml，旧 TKEWarehouse/config.yml 到 TKECivic/warehouse.yml。已有目标文件不会被覆盖。TKECivic/config.yml 仍保存主城、资源点、提示和区域名。旧目录留作备份，不再写入。
4. 仓库箱继续使用 tkewarehouse:storage 标记，菜单书仍使用 tkecivic:game_menu。基础收购价随 JAR 内 prices.tsv 发布，自定义价格按百分之一铜钱保存在 warehouse.yml。勿重复绑箱。不要把带玩家数据、坐标或调价的实服配置提交到源码库。
5. 检查日志与下方验收项再开放。全新安装需设置大厅、主城、真实资源世界落点和国库。默认资源点只适用于原地图。

如需回退，先停服，移出新版，恢复旧 JAR 与匹配的配置。如果新版启用后有交易、增删库箱或调整大厅，需要将最新 gate.yml 和 warehouse.yml 对应迁回旧目录的 config.yml，并核对同期世界和余额，避免旧快照覆盖新交易。

## 无人值班

只看已通过 AuthMe 登录、保持连接且 LuckPerms 当前继承 admin 或 serverowner 的玩家，跨世界生效。仅有 OP、在登录页或仅有控制台均不计。无人值班时，玩家不能用 /fill、/setblock、WorldEdit 命令与工具、/buildset、/buildreplace。玩家输入包括命名空间、别名和 execute run。有人值班只解除额外限制，不发放任何原始权限。普通公民受限施工仍须自备材料，实际修改至多 300 格。手动施工、Residence 和 WorldGuard 保护照常。

限制针对玩家命令和可识别玩家的 WorldEdit 操作。控制台、命令方块、数据包或其他插件以系统身份发起的操作不在此范围。已开始的任务不会被强行撤销。服务器另行安装代执行命令插件时需独立审核其权限。

## 命令

| 功能 | 入口 |
| --- | --- |
| 选国大厅 | /tkesethall（tkegate.sethall，默认 OP）、/tkejoin wei 或 shu 或 wu。/nation 仍由 DeluxeMenus 注册 |
| 游戏菜单 | /menu、/menu item、/menuitem、/guide |
| 主城 | /setcapital、/capital |
| 资源点 | /resource、/resource menu、/resource list、/resource 名称、/resource help |
| 管理资源点 | /resource add 名称、/resource move 名称、/resource rename 旧名 新名、/resource remove 名称 confirm |
| 施工与保护 | //set、//replace、/buildset、/buildreplace、/publicarea 区域ID |
| 上缴 | /supply、/supply 材料ID、/supply menu、/supply 数量、/supply confirm |
| 国库 | /treasury bind [材料ID]、/treasury list、/treasury unbind、/treasury price [材料ID] 单价 |

## 升级验收

- 新人登录后大厅冻结，选国成功后视野和移动恢复，已有国籍不得重复选国。
- 右键旧菜单书，核对领地、市场、资源列表和主城。用普通玩家检查手动建造与他人保护区。
- 管理组核对 /treasury list 和报价。小额成交后检查箱内物品、玩家余额和同一日志流水。非管理员不可开国库。
- 无管理组在线时模拟普通账号尝试批量施工。官吏登录后复测允许范围、材料和 300 格上限。最后一名管理人员离开后再次检查限制。
