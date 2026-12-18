# 练迹食材库

练迹内置的食材营养数据：每 100 克的热量、蛋白质、碳水（含纤维）、脂肪、纤维、糖（克）和钠（毫克），以及常用份量。App 里在「饮食 → 食材库」打开。

## 内容

| 文件 | 说明 |
|---|---|
| `tw.txt` | **手写的源文件**：从台湾食药署资料里挑的食材。每行：`资料编号 名称 \| English \| 别名、别名 \| 份量=克、份量=克`。 |
| `usda.txt` | **手写的源文件**：台湾资料里没有的西式、意式食材，以及常按熟重记的肉、饭、面、菜，来自 USDA。格式同上，开头是 FDC 编号。 |
| `dishes.txt` | **手写的源文件**：家常菜和成品，按常见一份的克数换算成每 100 克。是估计值，不是实测。 |
| `italian.txt` | 食材的意大利语名。 |
| `../app/src/main/assets/food-db.json` | 构建生成的数据，App 运行时读取。不要手改。 |
| `tools/build.py` | 构建脚本。 |

名称用大陆的叫法、简体，生熟要紧的写明（生）（熟）（干）。别名用来搜索和一句话记饮食：原来的台湾叫法、俗名、意大利超市的叫法都放这里；一个别名只给一种食材。

## 来源与许可

- **台湾**：卫生福利部食品药物管理署「食品营养成分资料集」（[data.gov.tw 资料集 8543](https://data.gov.tw/dataset/8543)），按[政府资料开放授权条款第 1 版](https://data.gov.tw/license)使用，要注明出处，写法见 [NOTICE.md](../NOTICE.md)。CSV 下载：https://data.fda.gov.tw/data/opendata/export/20/csv （ZIP 压缩）。
- **USDA**：FoodData Central，SR Legacy（2018-04），公共领域（CC0 1.0）。在 https://fdc.nal.usda.gov/download-datasets 下载 SR Legacy 的 CSV：`FoodData_Central_sr_legacy_food_csv_2018-04.zip`。
- **家常菜**：练迹自己估算，属于本项目。

App 里每样食材都注明了来自哪份资料。

## 修改后重新生成

需要 Python 3。先下载上面两个 ZIP（不用解压），放进一个单独的空文件夹，然后在仓库根目录运行：

```bash
python -I food-library/tools/build.py <台湾 ZIP> <USDA ZIP>
```

脚本按编号取出每样食材的数值，连同资料里的原名一起打印，方便看出编号挑错的；名称或别名重复时会停下。然后重新生成 `food-db.json`。

改完要跑 `./gradlew test`：`FoodDbTest` 和 `ItalianTest` 会检查食材库。
