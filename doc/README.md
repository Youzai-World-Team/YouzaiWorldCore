# 悠哉世界 · 小结构图鉴

新增维度「悠哉世界」的[云渡门遗迹](youzai-gates.png)、[云环地貌](youzai-terrain.png)、[六种生物](youzai-fauna.png)、[遗迹与地牢](youzai-expeditions.png)、[四种果树](youzai-fruit.png)、[星粟种植](youzai-millet.png)、[云浮矿与云团](youzai-yunfu.png)、八个群系和 88 种方块另见[旅行手册](youzai-world.md)。

图中展示各结构的造型，配色为示意。尺寸按宽、深、高排列，包含底座。自然生成时，朝向、植被和底座埋入地面的深度会随地形变化。

小结构、村庄广场和地面遗迹会按底层轮廓补齐地基。每列最多补 24 格，遇到深坑或方块实体会停止，避免留下断柱或破坏容器。模板的少量支撑细节与旧图略有不同。云原神遗迹保留原有高空造型与高度，飞船依靠气囊悬在高空。

36 种小结构只在开启结构生成的世界随新区块出现。已有建筑和探索过的区块保持原样。模板只含装饰方块，没有容器、战利品表、实体或刷怪笼。

| 探索区域 | 图中编号 | 在对应维度定位最近的一处 |
| --- | --- | --- |
| 主世界林地、平原等 | 01–09 | `/locate structure youzaiworldcore:landmarks/meadow` |
| 主世界沙漠与恶地 | 10–12 | `/locate structure youzaiworldcore:landmarks/dunes` |
| 下界岩台 | 01–12 | `/locate structure youzaiworldcore:landmarks/nether` |
| 末地高地与内陆 | 01–12 | `/locate structure youzaiworldcore:landmarks/end` |

定位指令查找同组任一结构。要看指定模板，可在测试世界的空地上使用 `/place template youzaiworldcore:landmarks/overworld/moss_mill`。将路径中的 `overworld` 和 `moss_mill` 换为图下方的维度目录与对应条目中的英文名。放置指令会写入世界，可能覆盖原有方块。

## 主世界

![主世界十二种小结构](overworld-landmarks.png)

## 下界

![下界十二种小结构](nether-landmarks.png)

## 末地

![末地十二种小结构](end-landmarks.png)
