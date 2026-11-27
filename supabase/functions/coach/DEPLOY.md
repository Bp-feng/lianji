# 部署 coach 函数

coach 函数有两个文件，要一起部署：

- `index.ts`：入口
- `lianji-core.js`：网页的共用规则，由 `运动/lianji-web/sync_core.py` 从母版复制过来，不要手改

密钥（`DEEPSEEK_API_KEY` 或 `ANTHROPIC_API_KEY`）存在 Supabase 后台的 Secrets 里，部署不会动它们。

**顺序**：先部署函数，再上传网页（`运动/lianji-web`）。新网页发的是任务格式，旧函数不认识。

## 方法一：后台编辑器

1. 打开 Supabase 后台 → 项目 → Edge Functions → `coach` → Code。
2. 把编辑器里的 `index.ts` 全部替换成本文件夹的 `index.ts`。
3. 在左边的文件列表里新建文件，名字是 `lianji-core.js`，粘贴本文件夹 `lianji-core.js` 的全部内容。也可以把这个文件从资源管理器直接拖进编辑器。
4. 点 Deploy。

编辑器可能在 `npm:@anthropic-ai/sdk` 那一行标红，说找不到模块。这是编辑器自己的类型检查，部署和运行不受影响。

## 方法二：命令行（编辑器加不了第二个文件时）

需要 Node.js（这台电脑已经装了）。在 PowerShell 里：

```powershell
cd <GymLog 所在的文件夹>
npx supabase@latest login
npx supabase@latest functions deploy coach --project-ref <project-ref> --use-api
```

- `login` 会打开浏览器，让你登录 Supabase 账号并授权命令行工具。这一步要你自己操作。
- `--use-api` 让 Supabase 在服务器上打包，不需要装 Docker。

## 部署以后怎么确认

1. 打开练迹网页，登录。
2. 按 F12 打开控制台，输入：

   ```js
   await lianjiCloud.checkTask('review')
   ```

   结果里 `ok: true` 表示函数拼出的提示词和网页一模一样。这一步不调用 AI，不花钱。`chat`、`plan`、`food`、`parse` 也可以同样检查。
3. 在教练页问一个问题，能正常回答就好了。

## 改了规则或提示词以后

1. `python 运动/lianji-web/sync_core.py`
2. `node 健身/GymLog/supabase/functions/coach/test.mjs`（Node 22 以上），应该全部通过。
3. 按上面的方法重新部署函数，再上传网页。
