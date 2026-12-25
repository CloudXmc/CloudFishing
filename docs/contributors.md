# 贡献者与资源署名

[CloudFishing](../README.md) 由 [CloudXmc](https://github.com/CloudXmc) 维护。本页根据项目署名、资源包清单和可核对的提交记录整理。历史快照导入前的贡献无法仅凭当前仓库的提交计数还原。

## Contributors

下列两位贡献者也在 [插件署名](https://github.com/CloudXmc/CloudFishing/blob/main/src/main/resources/plugin.yml) 中并列为作者。

| 贡献者 | 主要贡献 | 记录 |
| --- | --- | --- |
| [xiaota888](https://github.com/xiaota888) | 当前版本开发与本次重构，负责玩法、菜单、图鉴、生涯奖励、教程与批量回收的设计和验证 | [图鉴](../resources/cloudx_fishing_atlas/pack.yml) · [隐藏鱼](../resources/cloudx_fishing_hidden/pack.yml) · [教程](../resources/cloudx_fishing_tutorial/pack.yml) |
| [xWtree](https://github.com/xWtree) | 负责早期版本、源码快照导入及仓库文档整理。常规鱼、特殊竿、鱼饵和 HUD 资源沿用其与 CloudXmc 的署名 | [原始快照](https://github.com/CloudXmc/CloudFishing/commit/ce5da07e8bcf2fbc43120f14572cb8cc60170649) · [迁移整理](https://github.com/CloudXmc/CloudFishing/commit/e49868c8547cfd41e37476edb1d8ebca60b63c45) · [鱼类](../resources/cloudx_fishing/pack.yml) · [鱼竿](../resources/cloudx_fishing_rods/pack.yml) · [鱼饵](../resources/cloudx_fishing_baits/pack.yml) · [HUD](../resources/cloudx_fishing_hud/pack.yml) |

本次开发使用 OpenAI Codex 辅助编写代码、制作资源、执行隔离服回归测试和整理文档。完整的公开提交记录见 [GitHub Contributors](https://github.com/CloudXmc/CloudFishing/graphs/contributors)。

## 音效与配乐

- **动作音效**来自 rubberduck 的 [100 CC0 SFX](https://opengameart.org/content/100-cc0-sfx)，采用 [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)。使用的原始片段有 `splash_01`、`plop_02`、`switch_01`、`spring_02` 和 `bell_01`。收线、出线与卸力音效由开关短音重新排列，绷线音效由弹簧声裁切和淡入淡出得到。其他原版声音通过客户端声音事件引用。
- **教程配乐**使用项目现有曲目《星落浅湾》，随 [教程资源包](../resources/cloudx_fishing_tutorial/) 提供。上面的 CC0 授权只适用于 rubberduck 的音效素材。

## 依赖与历史

[编译依赖清单](../lib/DEPENDENCIES.md) 记录依赖版本与校验值。JOML 1.10.9 使用 [MIT 许可](../lib/JOML-LICENSE.txt)。其他依赖保留各自的作者和许可，插件 Jar 不包含这些依赖的实现。

[来源与迁移记录](organization/MIGRATION.md) 保留早期快照和迁移日期。公开仓库不改变原作者或第三方的许可范围。提交改动时请保留原有署名，并附上新增素材的来源和授权信息。

[参与贡献](organization/CONTRIBUTING.zh-CN.md) · [更新日志](../CHANGELOG.md)
