# CloudAircraft · 来源与迁移记录

- 整理日期：2026-12-09
- 维护组织：[CloudXmc](https://github.com/CloudXmc)
- 本次范围：仓库拆分、文档与导航、元信息；未进行功能开发或版本升级。
- 验证范围：Git 对象与目录映射、文档路径、公开状态；没有据此宣称构建通过或通过实服测试。
- 原始迁移仓库：[local-projects-20261208](https://github.com/CloudXmc/local-projects-20261208)
- 固定来源提交：`e08bb5bf0abb7a398c035417bc46e250faf25cc4`
- 默认源码路径：[`sources/codex-d/2026-11-17/l-l/work/CloudAircraft`](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft)

## 快照索引

每个快照分支保留对应目录的原始 Git tree；默认分支在选定快照上增加组织文档，并去掉构建缓存、临时工作目录等。原始全量快照仍可通过下表链接恢复。

| 分支 | 版本标识（来自构建文件） | 原始源码路径 | 原始树 SHA |
| --- | --- | --- | --- |
| [migration/20261208/001](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/001) | 1.0.17 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft) | `4252f8c87f4d7560e15b50b74c79290d9fd51c4d` |
| [migration/20261208/002](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/002) | 1.0.17 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.17-source) | `a955489768e07d72fcbf2e0bc9faf181e15da695` |
| [migration/20261208/003](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/003) | 1.0.16 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.16-source) | `85d4a4d84cffa595ea730feaea0de3835198dbdc` |
| [migration/20261208/004](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/004) | 1.0.15 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.15-source) | `490cfca0437cd1e69a964df6e34c0db18ea09bbb` |
| [migration/20261208/005](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/005) | 1.0.14 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.14-source) | `4b2453ab0dacb1b86813b62c5f36d907a1b482c3` |
| [migration/20261208/006](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/006) | 1.0.13 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.13-source) | `636da399b64269269fc65e0036d049fe3dcb1876` |
| [migration/20261208/007](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/007) | 1.0.12 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.12-source) | `8bf2fbde35959895f75769eb58a3cfc44796bfa8` |
| [migration/20261208/008](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/008) | 1.0.11 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.11-source) | `5b2dd1cedcaad615bc4015f3203c8b193f211cfe` |
| [migration/20261208/009](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/009) | 1.0.10 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.10-source) | `0e1786bbed56cd5f3dd4a9fdad9943d891bec784` |
| [migration/20261208/010](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/010) | 1.0.9 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.9-source) | `b45294ba5926c3cd7b273fde573d94f1a32cf070` |
| [migration/20261208/011](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/011) | 1.0.8 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.8-source) | `926872ff883f69e9419a67b30dcb3fd373a0939c` |
| [migration/20261208/012](https://github.com/CloudXmc/CloudAircraft/tree/migration/20261208/012) | 1.0.7 | [源码](https://github.com/CloudXmc/local-projects-20261208/tree/e08bb5bf0abb7a398c035417bc46e250faf25cc4/sources/codex-d/2026-11-17/l-l/work/CloudAircraft-1.0.7-source) | `2ee0c99acc1429d45088e073540b6e5241ecd741` |

## 原历史与许可证

快照分支是导入起点，不冒充原项目的完整提交历史。原 Git bundle / Git 状态附件仍保留在[迁移发行页](https://github.com/CloudXmc/local-projects-20261208/releases/tag/migration-20261208)，对应关系见原仓库的 `migration/history-manifest.json`。原许可证、作者、NOTICE 与资源署名保持原样；缺少明确授权的部分不因公开而自动获得新的许可证。

## 兼容与构建边界

本次未运行项目构建或 Folia 实服测试，既有文档中的历史验证仅适用于其注明的版本。Folia/Paper 26.3 与 1.21.11 等版本不能相互代替；`folia-supported: true` 只允许加载。原工作流作为源码保留，新建迁移仓库暂未启用 Actions，启用前应核对任务、依赖与发布目标。
