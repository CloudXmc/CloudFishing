# CloudFishing

**把鱼竿抛进主世界的 40 片水域，收集 1,004 种鱼。** CloudFishing 是 [CloudXmc](https://github.com/CloudXmc) 的 Minecraft 钓鱼插件。服务端负责抛竿、搏鱼、发奖和交易。玩家接受 CraftEngine 下发的资源包即可游玩，无需安装客户端模组。

**插件作者**　[xiaota888](https://github.com/xiaota888) · [xWtree](https://github.com/xWtree)

**0.1.42** · Java 25 · Minecraft 26.3 · CraftEngine 26.9.2

[更新日志](CHANGELOG.md) · [安装与升级](docs/operations.md) · [验证记录](docs/validation.md) · [贡献者与资源署名](docs/contributors.md)

> **从 0.1.41 升级**　仅需更换插件 Jar，无需更换资源包。
>
> **从 0.1.40 升级**　特殊竿已恢复为主手持竿、副手放饵。请同步替换鱼饵资源并更新教程首页。普通鱼竿继续使用原版规则。已有地面饵罐可以右键收回余量。

## 第一次钓鱼

1. 在游戏里输入 `/cf` 打开钓鱼系统。选择「新手教程」，或输入 `/cf 教程 practice` 直接练习右键。练习不消耗鱼饵和耐久，也不会发鱼或金币。
2. 主手拿特殊竿，副手放一种插件鱼饵，朝主世界的水面右键。鱼钩所在的群系决定鱼池。
3. 鱼咬钩后看横向鱼线。使用路亚、矶钓或飞蝇竿时，等鱼进入绿区再点右键。手竿和海钓竿通过潜行让绿区跟随鱼。途中出现单独提示时先完成提示动作。
4. 金条满后抬头约 25° 提竿。**成功拿到鱼才扣一个副手鱼饵。** 有效抛竿时另外结算鱼竿耐久。提前收竿、脱钩或背包满都不扣饵。

<p align="center">
  <img src="docs/assets/tutorial.png" width="720" alt="教程第四页示意，鱼进入绿色命中区后点一次右键">
</p>

<p align="center"><sub>教程第 4 页的资源预览。右键命中两次后继续第 5 页，按 Esc 可退出。</sub></p>

## 常用指令

主命令 `/cloudfishing` 可简写为 `/cf`。玩家默认拥有 `cloudfishing.use`。

| 想做什么 | 指令 | 操作说明 |
| --- | --- | --- |
| 打开主菜单 | `/cf` 或 `/cf 菜单` | 进入教程、图鉴、卖鱼、生涯和排行 |
| 学习钓鱼 | `/cf 教程` | 默认自动翻页，`/cf tutorial manual 4` 从第 4 页手动阅读 |
| 查看图鉴 | `/cf 图鉴` 或 `/cf atlas` | 按水域、品级或收集状态筛选，查看首次日期、次数、最重和最长纪录 |
| 批量卖鱼 | `/cf sell` | 左键选一条，右键加选同种，或全选。核价后再次确认，**全选包含隐藏鱼** |
| 领取奖励 | `/cf 生涯` 或 `/cf career` | 已达成且尚未领取的奖励会闪光 |
| 查看全服前十 | `/cf 排行榜` 或 `/cf rank` | 比较收集种类、累计钓获和单条最大体重 |
| 查看钓具 | `/cf info` | 显示主手特殊竿的剩余耐久和成功率加成 |
| 提前收竿 | `/cf cancel` | 结束当前特殊钓鱼 |
| 查看帮助 | `/cf help` | 显示指令提示，输入参数时可用 Tab 补全 |

## 这次重构带来了什么

- **抛竿和收线**　竿尖、鱼线和浮漂共用世界坐标。抛竿先后摆再放线，收竿从上一帧的浮漂位置开始回收。
- **搏鱼难度**　品级影响变速、急转和命中范围。默认每次有效咬钩有 0.1% 的机会遇到隐藏鱼，仍要完成搏鱼并通过钓获判定。
- **收集与交易**　图鉴记录每种鱼的个人最好成绩。一次可选择最多 36 个背包格的鱼获，结算前重新核对每条鱼的编号与报价。

| 炫彩彩虹鱼 | 32K黄金鱼 | 云朵鱼 | 哦鲸鲸 |
| :---: | :---: | :---: | :---: |
| <img src="resources/cloudx_fishing_hidden/resourcepack/assets/cloudx_fishing/textures/item/rainbow_fish.png" width="64" alt="炫彩彩虹鱼"> | <img src="resources/cloudx_fishing_hidden/resourcepack/assets/cloudx_fishing/textures/item/golden_fish_32k.png" width="64" alt="32K黄金鱼"> | <img src="resources/cloudx_fishing_hidden/resourcepack/assets/cloudx_fishing/textures/item/cloud_fish.png" width="64" alt="云朵鱼"> | <img src="resources/cloudx_fishing_hidden/resourcepack/assets/cloudx_fishing/textures/item/oh_jing_jing.png" width="64" alt="哦鲸鲸"> |

在更新日志中查看[新增功能](CHANGELOG.md#新增)、[问题修复](CHANGELOG.md#修复)和[重构说明](CHANGELOG.md#重构)。各品级概率、价格和生涯奖励见[服主手册](docs/operations.md)。

## 安装与构建

运行环境需要 Java 25、26.3 服务端和 CraftEngine。卖鱼和领取金币另需 Vault 兼容接口及经济插件。测试使用 Paper 26.3-278 与 CraftEngine 26.9.2。Folia 26.3 已做[静态复核](docs/validation.md)，尚未做真实多区域运行测试。

从仓库根目录执行以下命令。使用本机 Gradle 9.9.3 和 Python 3.10 或更新版本，编译依赖已放在 [lib](lib/DEPENDENCIES.md) 中。

```sh
gradle --offline clean build
python package_release.py
```

构建输出 `build/libs/CloudFishing-0.1.42.jar`。第二步生成 `build/distributions/CloudFishing-0.1.42.zip`，包含插件和七套 CraftEngine 资源。只编译插件时无需 Python。

首次安装将安装包内的 `plugins/` 合并到服务器，启动并等 CraftEngine 初始化完成后执行 `/ce reload all`。升级旧服请先读[备份与迁移步骤](docs/operations.md)，保留原来的签名密钥、图鉴和交易账本。

## Contributors

| 贡献者 | 主要贡献 |
| --- | --- |
| [xiaota888](https://github.com/xiaota888) | 当前版本开发与重构，负责钓鱼玩法、图鉴、生涯奖励、互动教程和批量卖鱼 |
| [xWtree](https://github.com/xWtree) | 早期版本开发、源码迁移与初期文档整理 |

动作音效采用 rubberduck 发布的 CC0 素材。

[完整署名与许可](docs/contributors.md) · [参与贡献](docs/organization/CONTRIBUTING.zh-CN.md) · [仓库迁移记录](docs/organization/MIGRATION.md)
