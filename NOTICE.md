# 版权与第三方声明 / Notices

Fit（练迹安卓 App）的代码按 **GNU AGPL v3.0** 发布，全文见 [LICENSE](LICENSE)。

Fit (the 练迹 Android app) is licensed under the **GNU Affero General Public License v3.0**; see [LICENSE](LICENSE).

## GymLog（MIT）

Fit 由 [GymLog](https://github.com/dcmcand/gymlog)（David McAndrew）改写而来。GymLog 的代码按 MIT 许可证发布，原版权声明如下，按许可证要求保留：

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

openGym 的动作图片和动画（© Gym visual）不在 AGPL 范围内，Fit **没有使用**其中任何一张。

## 其他

- 内置动作库的数据和图片来源见 [exercise-library/README.md](exercise-library/README.md)。
- 图标的来源和许可见 `app/src/main/assets/licenses/`。
