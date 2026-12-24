# 版权与第三方声明 / Notices

练迹（Lianji）安卓 App 的代码按 **GNU AGPL v3.0** 发布，全文见 [LICENSE](LICENSE)。

Lianji (练迹), the Android app, is licensed under the **GNU Affero General Public License v3.0**; see [LICENSE](LICENSE).

## GymLog（MIT）

练迹由 [GymLog](https://github.com/dcmcand/gymlog)（David McAndrew）改写而来。GymLog 的代码按 MIT 许可证发布，原版权声明如下，按许可证要求保留：

```
MIT License

Copyright (c) 2026 David McAndrew

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## openGym（AGPL v3.0）

部分训练逻辑移植自 [openGym](https://github.com/DuarteSantos8/openGym)（Copyright (C) 2026 Duarte Santos，GNU AGPL v3.0），按各文件开头的说明改写成 Kotlin：

- 组上的纪录（`app/src/main/java/com/gymlog/app/data/records/SetRecords.kt`），来自 `frontend/src/lib/set-records.js`。
- 线性加重、双重进阶、卡住计数和按 Epley 选减重（`app/src/main/java/com/gymlog/app/data/progression/Progression.kt`），来自 `frontend/src/lib/progression.ts`。
- 热身组的分档和取整（`app/src/main/java/com/gymlog/app/data/warmup/Warmups.kt`），来自 `frontend/src/lib/warmup-ramp.js` 和 `frontend/src/lib/warmup-snap.js`；复合/孤立动作的判断词表也来自 `warmup-ramp.js`。
- 每组和上次同一组比（↑ = ↓）、结束小结里每个动作的今天/上次/下次（`app/src/main/java/com/gymlog/app/data/records/SetTrend.kt`），来自 `frontend/src/lib/set-trend.js` 和 `frontend/src/lib/finish-compare.js`。
- 杠铃每边挂几片（`app/src/main/java/com/gymlog/app/data/plates/Plates.kt`），来自 `frontend/src/lib/plates.ts` 和 `frontend/src/lib/plate-text.js`（只用公斤和常见杠铃片）。
- 忘了结束的训练：很久没动静先问、没人回答按最后一组加一次休息结束（`app/src/main/java/com/gymlog/app/data/ForgottenWorkouts.kt`、`service/ForgottenWorkout.kt`），来自 `frontend/src/lib/forgotten-workout.js`。
- 肌肉恢复：每块肌肉按近期的组数、用力程度和各自的恢复半衰期算疲劳度（`app/src/main/java/com/gymlog/app/data/muscles/Recovery.kt`、`Muscles.kt`、`MuscleLoads.kt`），来自 `frontend/src/lib/recovery.ts`、`frontend/src/lib/recovery-view.js` 和 `frontend/src/lib/muscles.ts`；正反两面的人体图（`ui/common/BodyMap.kt`、`ui/overview/MuscleCards.kt`）参照 `components/BodyMap.jsx` 和 `frontend/src/lib/body-geometry.js` 用 Compose 重画，轮廓数据见下面的 MuscleMap。
- 换动作时先列练同一块肌肉的动作、同器械的在前（`app/src/main/java/com/gymlog/app/data/library/SameMuscle.kt`），来自 `frontend/src/lib/similar-exercises.js`。
- 力量水平：预估 1RM ÷ 当时体重，按性别和年龄分入门到精英（`app/src/main/java/com/gymlog/app/data/records/StrengthLevel.kt`），来自 `frontend/src/lib/strength-level.js` 和 `frontend/src/lib/bodyweight.js`；比例标准是它从 Strength Level 网站公开表格取整的数，年龄系数是 McCulloch 系数。
- 连续训练周数（每练满 4 周攒 1 次可漏练）和本周还差几次（`app/src/main/java/com/gymlog/app/data/core/Streak.kt`），来自 `frontend/src/lib/streak.ts`、`api/coach/core/streak.js` 和 `frontend/src/lib/week-left.js`。
- 周一的上周小结和 1 号的上月小结（`app/src/main/java/com/gymlog/app/data/core/Recap.kt`、`ui/calendar/HomeCards.kt`），来自 `frontend/src/lib/recap.js` 和 `frontend/src/lib/recap-period.ts`。
- 定期减载周、推迟一周/这周不减、成绩下降时建议减载（`app/src/main/java/com/gymlog/app/data/Deload.kt`），来自 `frontend/src/lib/deload-cycle.js`。
- 全 App 的样子照 openGym 用 Compose 重画：浅色/深色两套配色、灰度层次、圆角和字号取自 `frontend/src/index.css` 的设计变量（`app/src/main/java/com/gymlog/app/ui/theme/Look.kt`）；大标题、卡片、分组列表、彩色图标方块、圆形按钮、标签、分段控件（`ui/common/LianjiParts.kt`、`ui/common/LianjiTopBar.kt`），表单的灰底输入框、右侧带数值的设置行和淡色按钮（`ui/common/LianjiFields.kt`）参照 `frontend/src/index.css` 和 `components/ui.jsx`、`CardHead.jsx`；底部栏中间的圆形开始按钮参照 `components/TabBar.jsx`（`ui/navigation/LianjiTabBar.kt`）；日历、计划、总览、饮食、设置各页，以及编辑计划、训练详情、动作库、个人资料、食材库等二级页面的排法，参照它的 Home、Plan、Stats、Settings 页和编辑页。训练中的底部面板和菜单行（`ui/common/LianjiSheet.kt`）参照 `frontend/src/sheets.jsx`；休息条和改休息时间（`ui/workout/RestTimerBottomBar.kt`）参照 `components/RestTimer.jsx`；完成训练的面板、结束后的小结和列表末尾的添加动作、训练备注、完成按钮（`ui/workout/WorkoutFinish.kt`）参照 `views/Workout.jsx` 和 `sheets.jsx`。
- 训练界面（`app/src/main/java/com/gymlog/app/ui/workout/WorkoutTheme.kt`、`CompactExerciseCard.kt`、`RestTimerBottomBar.kt`）照 openGym 的训练页重画：每组一行（重量、次数、勾）、收起不在做的动作、底部休息条的排法参照它的训练页。
- 以上都没有复制它的代码、名字、标志、图标或节日装饰。

openGym 的动作图片和动画（© Gym visual）不在 AGPL 范围内，练迹**没有使用**其中任何一张。

## Free Muscle / Z-Anatomy / BodyParts3D（CC BY-SA 4.0）

3D 人体模型 `app/src/main/assets/body/anatomy.bin` 改编自 tiralonghipol 的 [Free Muscle · anatomy.glb](https://github.com/tiralonghipol/free-muscles/blob/605dd1ca351421ad874a03f673a2a3f915ab254e/public/anatomy.glb)，上游来自 [Z-Anatomy](https://www.z-anatomy.com/) 和 BodyParts3D（© The Database Center for Life Science）。原项目提取骨骼和肌肉，移除结缔组织，精简并标注网格，用 Draco 压缩。练迹用 `tools/pack_anatomy.py` 解码、应用坐标变换、按训练部位分组、量化并重新打包，显示时按本地统计着色。改编后的模型继续按 [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) 发布。模型署名和上游声明随应用保存在 `app/src/main/assets/licenses/free-muscle.txt`。练迹的渲染代码独立实现。

## MuscleMap（MIT）

人体图的肌肉轮廓（`app/src/main/assets/body/body-paths.json`）来自 [MuscleMap](https://github.com/melihcolpan/MuscleMap)（Copyright (c) 2026 Melih Colpan，MIT），经 openGym 的 `frontend/src/lib/body-paths.js` 转成 JSON；背阔肌和前锯肌按 openGym 的 `body-geometry.js` 单独分出，图形本身没有改。许可证全文见 `app/src/main/assets/licenses/musclemap.txt`：

```
MIT License

Copyright (c) 2026 Melih Colpan

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## 食材数据

内置食材库（`app/src/main/assets/food-db.json`）的营养数据来自下面两份资料，App 里每样食材都注明了来源。挑选和换算见 [food-library/README.md](food-library/README.md)。

- 卫生福利部食品药物管理署 2026 年「食品营养成分资料集」（[data.gov.tw 资料集 8543](https://data.gov.tw/dataset/8543)，2026 年 12 月下载）。此开放资料依政府资料开放授权条款（Open Government Data License）进行公众释出，使用者于遵守本条款各项规定之前提下，得利用之。政府资料开放授权条款：https://data.gov.tw/license
  - Taiwan Food and Drug Administration, 2026, Food Nutrient Database (data.gov.tw dataset 8543, downloaded December 2026), released under the Open Government Data License, version 1.0: https://data.gov.tw/license
- U.S. Department of Agriculture, Agricultural Research Service, Beltsville Human Nutrition Research Center. FoodData Central, SR Legacy (April 2018). Available from https://fdc.nal.usda.gov/. 公共领域（CC0 1.0）。
- 家常菜和成品（`food-library/dishes.txt`）是练迹按常见份量估算的，不是实测。

## ChatGPT 的名称和标志

ChatGPT 的名称和标志（`app/src/main/res/drawable/ic_chatgpt.xml`）属于 OpenAI，照 OpenAI 的[界面规范](https://developers.openai.com/siwc/ui-ux-guidelines)用在登录按钮和会员额度的提示上，**不在**本项目的许可证范围内。练迹不是 OpenAI 的产品，和 OpenAI 没有关系，也没有得到它的认可。登录和提问的代码是照 OpenAI 公开的[说明](https://developers.openai.com/siwc/token-sharing-open-source)自己写的，没有用它的示例代码。

The ChatGPT name and logo belong to OpenAI and are **not** covered by this project's licence. Lianji is not made by, affiliated with or endorsed by OpenAI.

## 其他

- 内置动作库的数据和图片来源见 [exercise-library/README.md](exercise-library/README.md)。图库来自 open-exercise-illustrations（CC0 1.0），另有练迹绘制的 111 组动作图示，其中 98 组变式由项目内的 3D 绘制工具生成。
- 组间休息的提示音由 `tools/make_alert_sounds.py` 生成，属于本项目。
- 图标的来源和许可见 `app/src/main/assets/licenses/`。
