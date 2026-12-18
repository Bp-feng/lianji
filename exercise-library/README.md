# 练迹动作库

练迹内置的常用健身动作：309 个动作，每个都有中文名、动作步骤、要点和示意图。App 里在“动作”页右上角的“动作库”打开。

## 内容

| 文件 | 说明 |
|---|---|
| `selection/*.txt` | **手写的源文件**：选了哪些动作，以及每个动作的中文名、步骤和要点。要增删或修改动作，改这里。 |
| `../app/src/main/assets/library/exercises.json` | 构建生成的完整数据，App 运行时读取。 |
| `../app/src/main/assets/library/images/<动作id>/*.webp` | 示意图，宽 640 像素。`start`/`end` 分别是起始和结束姿势，少数动作多一张 `mid`；静态保持类动作只有一张 `hold`。 |
| `preview.html` + `preview-data.js` | 本地预览页，可以按分类筛选、搜索，点开看动图和步骤。 |
| `tools/build.py` | 构建脚本。 |

上面两项 App 资源都是生成出来的，不要手改，改完 `selection/` 后重新运行构建脚本。

App 切到英文时用的是：动作名对照表 `EnglishExercises.kt`（也由构建脚本生成），以及手写的英文步骤和要点 `guide-en.txt`（和 `exercises.json` 放在一起）。新增动作时要在 `guide-en.txt` 里补上，行数和中文一样，`LanguageTest` 会检查。

切到意大利语时同理：动作名写在 `italian.txt`（`id | 意大利语名`），构建脚本据此生成 `ItalianExercises.kt`；步骤和要点在 `guide-it.txt`。新增动作时两处都要补，`ItalianTest` 会检查。

分类：胸部 36、背部 40、肩部 33、手臂 37、腿部 66、臀部 17、核心 34、全身 21、有氧 8、拉伸热身 17。

2026-11-30 又新增了 44 个：28 个固定器械、龙门架和史密斯机动作（腰带深蹲、钟摆深蹲、单腿腿举、臀腿抬升、史密斯上斜卧推、绳索耸肩、滑雪机等），以及 16 个进阶自重和握力动作（龙旗、双力臂、L 字支撑、西西深蹲、哥本哈根侧桥、单杠悬垂等）。图库里剩下的多是热身拉伸和居家器材（弹力带、悬挂带、瑜伽球）动作。

动作名单也要同步到练迹网页（网页不在这个仓库里）：运行 `运动/lianji-web/sync_library.py`，然后 `sync_core.py` 和 `node 运动/core-tests/golden.mjs`。有氧动作还要在网页的 `FIT_CARDIO`、`CARDIO_LIST`、`MET` 和 App 的 `CoreRows.FIT_CARDIO`、`EnergyTables.MET`、`CardioEnergy` 里各加一项。

2026-11 新增了 49 个带图的杠铃、哑铃、壶铃、地雷管动作，以及 8 个进阶变式（暂停卧推、离胸停顿卧推、暂停深蹲、赤字硬拉、坐姿杠铃推举、JM 推、上斜俯卧 Y 字上举、杠铃健腹轮）。

`selection/` 里的两种扩展写法：

- `子id < 父id | 中文名 | English name`：图库里没有图的变式，沿用父动作的图、器械和肌群，步骤和要点自己写。
- `= 别名1、别名2`：写在动作行下面，是这个动作的其他叫法（例如练迹用过的「卧推」）。App 搜索时会匹配别名；别名不能和任何动作的名字重复。

每个动作的 `kind` 字段：`strength` 按次数记录，`timed` 按时间记录（平板支撑、静蹲、各种拉伸），`cardio` 是有氧器械。

## 来源与许可

- **图片**：来自 [hitmanrepo/open-exercise-illustrations](https://github.com/hitmanrepo/open-exercise-illustrations)（固定在提交 `2786aefa`），许可证 **CC0 1.0（公有领域）**，可以自由使用、修改和发布，不要求署名。原作者说明这些图由 AI 生成、经人工目视检查，但**没有经过教练审核**，握法、器械细节可能有小的不准确。
- **中文名、步骤、要点**：为练迹编写，属于本项目。
- **器械、肌群**：根据上面图库里的英文元数据翻译而来。

内容仅供参考，不构成专业训练或医疗建议。

## 修改后重新生成

需要 Python 3 和 Pillow（`pip install pillow`）。在本目录下运行：

```bash
python -I tools/build.py <缓存目录>
```

脚本会检查每个动作的 id 是否存在、步骤数量是否合理，再下载缺少的图片、压缩成 WebP，然后重新生成 App 资源里的 `exercises.json` 和本目录的 `preview-data.js`，并删掉已不在清单里的动作图片。下载的原图会放进缓存目录，下次运行时直接复用。

动作的 `id` 会存进用户的数据库（用来关联动作指导），所以**已经发布的动作不要改 id**；要换图就换成另一个 id 的新动作。

## 本地预览

直接双击 `preview.html`，用浏览器打开即可。数据通过 `preview-data.js` 加载，不需要服务器。
