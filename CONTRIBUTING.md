# 参与练迹 / Contributing

欢迎提 issue 和 PR。练迹是从 [GymLog](https://github.com/dcmcand/gymlog) 改出来的独立版本，和原项目已经差得很远：这里的问题和改动请提到这个仓库，不要提给 GymLog。

Issues and pull requests are welcome. Lianji is an independent fork of GymLog and has moved far from it: please send anything about Lianji here, not to GymLog.

## 编译和测试

需要 JDK 21 和安卓 SDK（API 36）。

```bash
./gradlew assembleDebug
./gradlew test
```

不做任何设置编出来的是离线版。同步要自己的 Supabase 项目，见 README 的「自己搭同步服务器」。

## 改动时

- **三种语言**：界面上的每句话都要有中文、英文和意大利语，写成 `tr("中文", "English", "Italiano")`，或放进 `res/values-zh`、`res/values`、`res/values-it` 的 `strings.xml`。`LanguageTest` 和 `ItalianTest` 会检查英文、意大利语里有没有漏掉的中文。英文和意大利语里 App 叫 Lianji。
- **测试**：新功能带测试，提交前 `./gradlew test` 全部通过。测试数据都用虚构的，不要放真实的训练、身体或饮食记录。
- **数据库**：改了 Room 的表就加版本号和迁移，`app/schemas/` 里会多一个新版本的 JSON，一起提交。
- **动作库和食材库**：改 `exercise-library/selection/`、`food-library/*.txt` 这些源文件，再跑构建脚本，不要手改生成的 JSON（见两个文件夹的 README）。已经发布的动作 id 不要改：它们存在用户的数据库里。
- **不要提交**：`local.properties`、签名文件、任何 API key 或密码。`local.properties` 里只放 Supabase 的 publishable key，绝不放 secret key。
- 一个提交只做一件事。

## 报告问题

请写上：本来想要什么、实际发生了什么、怎么重现、手机型号和安卓版本、App 的语言。不要贴出 API key、账号或你自己的健康数据。

## 许可证

提交的代码按 GNU AGPL v3.0 发布，和整个项目一样（见 [LICENSE](LICENSE) 和 [NOTICE.md](NOTICE.md)）。
