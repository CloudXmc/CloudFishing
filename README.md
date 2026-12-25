<h1 align="center">CloudFishing</h1>

<p align="center">
  <img src="docs/assets/cloudfishing.png" width="680" alt="CloudFishing">
</p>

<p align="center"><strong>Minecraft Java 版钓鱼插件 · 纯服务端 · 客户端免装模组</strong></p>

<p align="center">
  <img src="docs/assets/version.svg" alt="Version 0.1.42">
  <img src="docs/assets/minecraft.svg" alt="Minecraft 26.3">
  <img src="docs/assets/craftengine.svg" alt="CraftEngine 26.9.2">
  <img src="docs/assets/java.svg" alt="Java 25">
  <img src="docs/assets/waters.svg" alt="40 片水域">
  <img src="docs/assets/species.svg" alt="1,004 种鱼">
</p>

<p align="center"><strong>简体中文</strong> · <a href="README.en.md">English</a></p>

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

使用 **Java 25**、**Minecraft 26.3** 服务端和 **CraftEngine**。卖鱼和领取金币还需要 Vault 兼容接口与经济插件。隔离服使用 Paper 26.3-278 和 CraftEngine 26.9.2。Folia 26.3 已做静态复核，真实多区域运行仍待验证。[查看验证记录](docs/validation.md)

1. 下载[源码](https://github.com/CloudXmc/CloudFishing/archive/refs/heads/main.zip)并[构建安装包](#从源码构建)。停服后安装前置插件。
2. 把安装包里的 `plugins/` 合并到服务器目录。启动并等待 CraftEngine 初始化完成，在控制台执行 `ce reload all`。
3. 等资源包生成后进服，接受资源包。管理员可将下方的 `Alex` 换成在线玩家名，发放一把水晶路亚竿和一份羽毛飞蝇。

```text
/cf give Alex lure crystal
/cf bait Alex feather_fly
```

**旧服请先备份。** 从 0.1.41 升级只需替换 Jar。从 0.1.40 升级还要完整替换鱼饵资源目录和更新教程首页。已放置的旧饵罐可以右键取回余量。[备份与迁移步骤](docs/operations.md#旧服升级) · [配置与声音](docs/operations.md#配置与声音) · [交易核账](docs/operations.md#回收与核账)

## 从源码构建

在仓库根目录使用 JDK 25 和 Gradle 9.9.3。编译依赖见 [lib](lib/DEPENDENCIES.md)。组装完整安装包还需要 Python 3.10 或更新版本。

```sh
gradle --offline clean build
python package_release.py
```

| 输出 | 内容 |
| --- | --- |
| `build/libs/CloudFishing-0.1.42.jar` | 第一步生成的插件，适合已安装配套资源的服务器 |
| `build/distributions/CloudFishing-0.1.42.zip` | 第二步生成的安装包，含插件、七套 CraftEngine 资源和文档 |

## 本次重构

竿尖、鱼线和浮漂共用世界坐标。抛竿时先后摆，再前甩放线。收竿时从最后可见的漂位开始回收。鱼的品级决定变速幅度、急转频率和命中范围。批量卖鱼会在付款前复核每条鱼的编号和报价。

[新增功能](CHANGELOG.md#新增) · [问题修复](CHANGELOG.md#修复) · [重构说明](CHANGELOG.md#重构) · [服主手册](docs/operations.md)

## Contributors

| 插件作者 | 主要贡献 |
| --- | --- |
| [xiaota888](https://github.com/xiaota888) | 当前版本开发与重构，负责钓鱼玩法、图鉴、生涯奖励、互动教程和批量卖鱼 |
| [xWtree](https://github.com/xWtree) | 早期版本开发、源码迁移与初期文档整理 |

[CloudXmc](https://github.com/CloudXmc) 维护本项目。动作音效使用 rubberduck 发布的 CC0 素材。

[完整署名与许可](docs/contributors.md) · [参与贡献](docs/organization/CONTRIBUTING.zh-CN.md) · [仓库迁移记录](docs/organization/MIGRATION.md)
