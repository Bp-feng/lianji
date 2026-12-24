# 练迹动作库

练迹内置的常用健身动作：520 个动作，每个都有中文名、动作步骤、要点和示意图。App 里在“动作”页右上角的“动作库”打开。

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

胸部 56、背部 64、肩部 57、手臂 60、腿部 108、臀部 31、核心 58、全身 31、有氧 19、拉伸热身 36。

## 按肌肉找动作

在动作库或训练选择器点「按肌肉」，点选 3D 模型或从 39 个部位的列表选择。可按主要发力、辅助发力、器械和分类组合筛选。「总览」和动作详情的模型也可以点选肌肉，查看关联动作。发力类别取自 `MuscleParts.kt` 中同一个动作部位权重，属于非个体化的估算。训练量和恢复状态沿用各自算法。拉伸热身可检索，不计入训练负荷。

新增的 211 个动作中，108 个使用原图库的独立分帧，13 个使用练迹绘制的示意图，另外 90 个变式各有专属的 3D 渲染示范图。原有 8 个变式也已单独配图。全部 98 个变式共 203 帧，包含 87 组起止姿势、9 组三阶段动作和 2 个静态保持动作。520 个动作均从自己的图片目录加载分帧。

高杠深蹲和低杠深蹲分别有独立 ID。原有 309 个 ID 全部保留，旧的 `squat` 仍对应杠铃深蹲，历史记录不会自动拆分。


2026-11-30 又新增了 44 个：28 个固定器械、龙门架和史密斯机动作（腰带深蹲、钟摆深蹲、单腿腿举、臀腿抬升、史密斯上斜卧推、绳索耸肩、滑雪机等），以及 16 个进阶自重和握力动作（龙旗、双力臂、L 字支撑、西西深蹲、哥本哈根侧桥、单杠悬垂等）。图库里剩下的多是热身拉伸和居家器材（弹力带、悬挂带、瑜伽球）动作。

手机、网页和云端教练各自要认识新动作：

- **手机**：运行时把构建生成的 `library/names.txt` 叠加到 `lianji-names.json` 上，不用更新设备数据库。每行是 `id|肌群|标记|名字|别名…`，标记 `b` 是杠铃动作（重量会换算成配片），`t` 是按时间记录的动作。
- **网页和云端教练**：规则在网页里（网页不在这个仓库里）。改完动作库后依次运行 `网页版/lianji-web/sync_library.py`、`sync_core.py`、`node 网页版/core-tests/golden.mjs`、`build_web.py`，再重新部署 coach 函数、上传网页。漏了的话 `CatalogTest` 会失败。
- **新增有氧动作**：在网页的 `FIT_CARDIO`、`CARDIO_LIST`、`MET` 和 App 的 `CoreRows.FIT_CARDIO`、`EnergyTables.MET` 里各加一项，`CoreRowsTest` 会核对两边。
- **新增主项的变式**（例如另一种杠铃深蹲）：看是否要算进 App 的 `StandardLift`（力量水平），以及网页的 `MAIN`、`BIG_LOWER`。

2026-11 新增了 49 个带图的杠铃、哑铃、壶铃、地雷管动作，以及 8 个进阶变式（暂停卧推、离胸停顿卧推、暂停深蹲、赤字硬拉、坐姿杠铃推举、JM 推、上斜俯卧 Y 字上举、杠铃健腹轮）。

`selection/` 里的扩展写法：

- `子id < 父id | 中文名 | English name` 让变式继承父动作的器械和肌群，步骤和要点单独编写。省略 `@ diagram` 才会共用父动作图片。
- `= 别名1、别名2`：写在动作行下面，是这个动作的其他叫法（例如练迹用过的「卧推」）。App 搜索时会匹配别名；别名不能和任何动作的名字重复。

每个动作的 `kind` 字段：`strength` 按次数记录，`timed` 按时间记录（平板支撑、静蹲、各种拉伸），`cardio` 为有氧活动。

- `@ equipment`、`@ primary`、`@ secondary` 可逐项覆盖元数据，值用空格分开。用 `@ secondary -` 清除辅助肌群，用 `@ kind timed` 等指定记录类型。
- `@ diagram` 使用本动作目录中的 `start` 和 `end`。三帧动作写 `@ diagram start mid end`，静态保持写 `@ diagram hold`。没有父动作时需自行提供英文名、器械和主要肌群。

项目已包含分帧文件。需要重绘时，在安装了 sharp 0.34.3 的 Node 环境中进入 `exercise-library` 目录，运行 `node tools/variants/index.cjs` 重绘这 98 个变式。人物、器械和镜头参数在 `tools/variants/` 中。可以指定输出目录和动作 ID 单独检查，例如 `node tools/variants/index.cjs ./proof paused-bench-press spoto-press`。其余 13 组自绘图使用 `node tools/diagrams.cjs` 生成。

## 来源与许可

- **原图库图片**来自 [hitmanrepo/open-exercise-illustrations](https://github.com/hitmanrepo/open-exercise-illustrations)（固定在提交 `2786aefa`），许可证 **CC0 1.0（公有领域）**，可以自由使用、修改和发布，不要求署名。原作者说明这些图由 AI 生成、经人工目视检查，但**没有经过教练审核**，握法、器械细节可能有小的不准确。
- **中文名、步骤、要点**：为练迹编写，属于本项目。
- **器械、肌群**依据原图库元数据和练迹的变式说明整理。练迹的示意图由本地脚本绘制，未经专业教练审核。可交互的 3D 肌肉模型出处及许可见项目 `NOTICE.md` 和 `assets/licenses/free-muscle.txt`。

内容仅供参考，不构成专业训练或医疗建议。

## 修改后重新生成

需要 Python 3 和 Pillow（`pip install pillow`）。在本目录下运行：

```bash
python -I tools/build.py <缓存目录>
```

脚本会检查每个动作的 id 是否存在、步骤数量是否合理，再下载缺少的图片、压缩成 WebP，然后重新生成 App 资源里的 `exercises.json` 和本目录的 `preview-data.js`，并删掉已不在清单里的动作图片。下载的原图会放进缓存目录，下次运行时直接复用。

动作的 `id` 会存进用户的数据库，用来关联动作指导。为已有动作更新图片时保留原 `id`，新动作使用新 `id`。

## 本地预览

直接双击 `preview.html`，用浏览器打开即可。数据通过 `preview-data.js` 加载，不需要服务器。点「只看独立配图变式」可筛出这 98 个动作，再按分类、器械或名称查找。

如需把全部图片和 3D 模型打包到单个离线 HTML 中，在项目根目录执行以下命令。第一条命令会在构建报告目录写出与 Android 一致的肌肉标签和发力分类。

```powershell
.\gradlew.bat :app:testDebugUnitTest
python exercise-library/tools/standalone.py app/build 练迹-520动作库.html
```

浏览器不支持 WebGL 2 时，可使用列表筛选。预览页只包含内置动作和静态图示，没有个人数据，也不连接账号。
