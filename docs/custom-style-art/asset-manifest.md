# 美术资源索引

完整机器清单见 `export/asset-manifest.json`；校验摘要见 `export/sha256.json`。所有 SVG 为可编辑源。

资源名称、尺寸、源文件、运行时路径和事件动画参数以 [机器清单](export/asset-manifest.json) 为准；CI `test_custom_style_asset_manifest.py` 校验文件与尺寸，不再维护重复表格。

## 附加交付

- 4 个 generated item model JSON，只在新增 `models/item/custom_style/` 下，不替换原模型。
- 3 组 sheet，各6帧，共18张原始帧：`export/frames/`。
- 中英文六张界面概念图及资源与动画两张总览，PNG + 可编辑SVG：`mockups/`。
- 34 对（实际以文件为准）中英文文本：`export/ui-strings.json`，待核心合并。
- 原生 Tetra 图纸表现提案：`export/native-scroll-presentation.json`。
- 动态名称/数量/作者不在贴图中；所有条目映射、UV和播放时序见接入契约。

## 原创与外部资源

本任务新增几何、图标、纹理均为原创像素 SVG；只参考仓库风格，没有复制第三方贴图。
Tetra 原生 glyph 与卷轴渲染仅在原生 API 中复用，不打包其纹理。概念图渲染字体由使用者本地提供，不随仓库分发。
