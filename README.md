<h1 align="center">CloudFishing</h1>

<p align="center">
  <img src="docs/assets/cloudfishing.png" width="680" alt="CloudFishing">
</p>

<p align="center"><strong>Minecraft Java 版钓鱼插件 · 纯服务端 · 客户端免装模组</strong></p>

<p align="center">
  <img src="docs/assets/version.svg" alt="Version 0.1.47">
  <img src="docs/assets/minecraft.svg" alt="Minecraft 26.3">
  <img src="docs/assets/craftengine.svg" alt="CraftEngine 26.9.2">
  <img src="docs/assets/java.svg" alt="Java 25">
  <img src="docs/assets/waters.svg" alt="40 片水域">
  <img src="docs/assets/species.svg" alt="1,004 种鱼">
</p>

<p align="center"><strong>简体中文</strong> · <a href="README.en.md">English</a></p>

**0.1.47** 把五类特殊竿接到玩家手臂的原生持物姿态，分别校准第一人称左右手和第三人称动作，并修正坐姿抛竿的握点与鱼线出线端。

[下载源码](https://github.com/CloudXmc/CloudFishing/archive/refs/heads/main.zip) · [安装与升级](#安装与升级) · [第一次钓鱼](#第一次钓鱼) · [鱼类图鉴](#鱼类图鉴) · [常用指令](#常用指令) · [更新日志](CHANGELOG.md) · [构建](#从源码构建) · [反馈](https://github.com/CloudXmc/CloudFishing/issues)

主手拿起路亚竿，副手放上鱼饵，朝水面按下 <kbd>右键</kbd>。鱼咬钩后，等它游进绿区再点一下。收线进度满时，抬头提竿。打开 `/cf 图鉴`，看看刚上钩的鱼有多重，顺便挑一片还没去过的水域。

<p align="center">
  <img src="docs/assets/tutorial.png" width="680" alt="教程第 4 页，聚光灯照亮鱼和绿色命中区">
</p>

<p align="center"><sub>教程第 4 页预览 · 输入 <code>/cf 教程 practice</code> 练习右键，命中两次后进入下一页。</sub></p>

## 第一次钓鱼

进服后接受 CraftEngine 资源包，输入 `/cf` 打开钓鱼系统。新手教程会自动翻页，也可以暂停、手动翻页或按 <kbd>Esc</kbd> 退出。练习时不消耗鱼饵和耐久，也不发放鱼获、金币或生涯进度。

1. **选竿下饵。** 主手拿特殊竿，副手放插件鱼饵。朝主世界的水面右键抛竿。鱼钩落点的群系决定常规鱼种。
2. **跟着鱼的动作收线。** 路亚、矶钓和飞蝇竿在鱼进入绿区时点右键。手竿和海钓竿用潜行控制绿区跟随鱼。途中出现单独提示时，优先完成提示动作。
3. **抬头提竿。** 金色进度条满后，向上抬头约 25°。**鱼获放进背包后才扣一份饵。** 提前收竿、脱钩或背包满都不扣饵。特殊竿耐久在有效抛竿时单独结算。

普通 Minecraft 鱼竿沿用原版规则，空副手也能钓鱼。[查看五种竿型、十二种鱼饵和成功率](docs/operations.md#抛竿与鱼获)

## 鱼类图鉴

从河流湿地、森林丛林、平原旱地、雪原针林和海洋海岸进入 **40 片水域**。图鉴会为每种鱼记录首钓日期、钓获次数、最大体重和最长体长。选「未收集」可以直接查看还缺哪些鱼。

<p align="center">
  <img src="docs/assets/hidden-fish.png" width="680" alt="四种隐藏鱼，从左到右为炫彩彩虹鱼、32K黄金鱼、云朵鱼和哦鲸鲸">
</p>

<p align="center"><sub>炫彩彩虹鱼　·　32K黄金鱼　·　云朵鱼　·　哦鲸鲸</sub></p>

除了 1,000 种常规鱼，所有水域都可能遇到这 4 种隐藏鱼。默认每次有效咬钩独立抽取 **0.1%**，四种鱼等概率出现。遇见后仍需完成搏鱼并通过钓获判定。传说鱼和隐藏鱼每个单程都会急转。

收集到 **5 种不同的鱼** 就能在生涯菜单领取第一笔 100 金币。可领取的金锭会闪光。[查看全部奖励、排行与广播规则](docs/operations.md#生涯排行与广播)

## 常用指令

`/cloudfishing` 可简写为 `/cf`，支持 <kbd>Tab</kbd> 补全。玩家默认拥有 `cloudfishing.use` 权限。

| 功能 | 指令 | 操作说明 |
| --- | --- | --- |
| 主菜单 | `/cf` 或 `/cf 菜单` | 打开钓鱼系统 |
| 新手教程 | `/cf 教程` | 自动播放，输入 `/cf tutorial manual 4` 从第 4 页手动阅读 |
| 鱼类图鉴 | `/cf 图鉴` 或 `/cf atlas` | 按水域、品级和收集状态筛选 |
| 批量卖鱼 | `/cf sell` | 左键单选，右键加选同种，核价后再次确认 |
| 生涯奖励 | `/cf 生涯` 或 `/cf career` | 领取收集奖励与品级首钓奖励 |
| 全服排行 | `/cf 排行榜` 或 `/cf rank` | 查看收集种类、累计钓获和单条最大体重的前十名 |
| 鱼竿信息 | `/cf info` | 查看主手特殊竿的耐久和成功率加成 |
| 提前收竿 | `/cf cancel` | 结束当前特殊钓鱼 |
| 指令帮助 | `/cf help` | 查看操作提示 |

> **卖鱼时留意隐藏鱼。** 全选会检查主背包和快捷栏的 36 格，也会选中隐藏鱼。点击预览可以移除想保留的鱼。最后一次改选 3 秒后出价，报价保留 30 秒。

## 安装与升级

使用 **Java 25**、**Minecraft 26.3** 服务端和 **CraftEngine**。卖鱼和领取金币还需要 Vault 兼容接口与经济插件。已在 Paper 26.3-278 与 Folia 26.3-31 上使用 CraftEngine 26.9.2 测试抛竿和收竿。Folia 测试覆盖两个区域的并发抛收。[查看验证记录](docs/validation.md)

1. 下载[源码](https://github.com/CloudXmc/CloudFishing/archive/refs/heads/main.zip)并[构建安装包](#从源码构建)。停服后安装前置插件。
2. 把安装包里的 `plugins/` 合并到服务器目录。启动并等待 CraftEngine 初始化完成，在控制台执行 `ce reload all`。
3. 等资源包生成后进服，接受资源包。管理员可将下方的 `Alex` 换成在线玩家名，发放一把水晶路亚竿和一份羽毛飞蝇。

```text
/cf give Alex lure crystal
/cf bait Alex feather_fly
```

**旧服请先备份。** 从 0.1.41～0.1.46 升级时，同时更新插件 Jar 和 `cloudx_fishing_rods` 2.7.9，重启后执行 `ce reload all` 并让玩家接受资源包。旧鱼竿沿用原 ID，插件会给旧版鱼竿补回本插件的物品模型。从 0.1.40 升级还须核对该版本对应的鱼饵和教程文件。已放置的旧饵罐可以右键取回余量。[备份与迁移步骤](docs/operations.md#旧服升级) · [配置与声音](docs/operations.md#配置与声音) · [交易核账](docs/operations.md#回收与核账)

## 从源码构建

在仓库根目录使用 JDK 25 和 Gradle 9.9.3。编译依赖见 [lib](lib/DEPENDENCIES.md)。组装完整安装包还需要 Python 3.10 或更新版本。

```sh
gradle --offline clean build
python package_release.py
```

| 输出 | 内容 |
| --- | --- |
| `build/libs/CloudFishing-0.1.47.jar` | 第一步生成的插件，适合已安装配套资源的服务器 |
| `build/distributions/CloudFishing-0.1.47.zip` | 第二步生成的安装包，含插件、七套 CraftEngine 资源和文档 |

## 抛竿与收竿

<p align="center">
  <img src="docs/assets/rod-motion.webp" width="740" alt="坐在船上的玩家抛海钓竿。上排为第一人称，下排为第三人称侧视。">
</p>

<p align="center"><sub>坐姿玩家的四个抛竿阶段 · 上排第一人称 · 下排第三人称侧视</sub></p>

五种特殊竿从拿起到收回都保持原长。手腕先带竿后摆，竿尖弯曲蓄力，前送时才放线。收竿时先提起竿尖，接着卷回余线，最后让鱼钩垂在末环下。中途收竿会从当前漂位接着走。

按 <kbd>F5</kbd> 切换视角时，鱼竿跟随客户端手臂渲染。动作中的手持模型、玩家握点和世界里的鱼线逐刻同步。坐在船上抛竿也会按坐姿手臂位置校准握把与线头。按玩家手臂模型中值计算时，标准与纤细手臂的线头余差不超过 0.015 格。[查看验证记录与边界](docs/validation.md#0147--手持姿态与坐姿出线)

[本次重构与修复](CHANGELOG.md) · [验证记录](docs/validation.md) · [服主手册](docs/operations.md)

## Contributors

| 插件作者 | 主要贡献 |
| --- | --- |
| [xiaota888](https://github.com/xiaota888) | 当前版本开发与重构，负责钓鱼玩法、图鉴、生涯奖励、互动教程和批量卖鱼 |
| [xWtree](https://github.com/xWtree) | 早期版本开发、源码迁移与初期文档整理 |

[CloudXmc](https://github.com/CloudXmc) 维护本项目。动作音效使用 rubberduck 发布的 CC0 素材。

[完整署名与许可](docs/contributors.md) · [参与贡献](docs/organization/CONTRIBUTING.zh-CN.md) · [仓库迁移记录](docs/organization/MIGRATION.md)
