# <img src="demo/src/main/resources/static/images/gobang.svg" width="34" height="34" align="center" alt=""> 五子棋 · Gobang

一个用 Java 17 和 Spring Boot 写的五子棋 Web 应用。支持同屏双人、人机对战、保存续下和链接观战。双人模式由两位棋手在同一块屏幕上轮流操作，观众只读。

![五子棋对局界面，棋盘右侧可切换模式、保存和邀请观战](docs/game.png)

## 在本机运行

安装 JDK 17。在仓库根目录执行以下命令。首次构建需要联网下载 Maven 和依赖。

```sh
cd demo
./mvnw clean verify
java -jar target/demo-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

Windows 下将 `./mvnw` 换成 `.\mvnw.cmd`。启动后打开 [本机首页](http://127.0.0.1:8080/)，先注册再登录。注册时只校验手机号格式，不发送短信。本地演示可使用虚构号码。

`local` 配置仅监听本机。账号和手动保存的棋局存放在启动目录下的 `.gobang/` 中，下次请从同一目录启动。演示无需另装 MySQL、RabbitMQ 或 Node.js。端口冲突时可在启动命令后加 `--server.port=8081`。

## 怎么下棋

- **规则**　15 × 15 棋盘，黑棋先手，无禁手。横、竖或斜向连续五颗及以上同色棋子获胜。满盘且无人获胜为和棋。红点标记上一手，红圈标记获胜连线。
- **操作**　点击交叉点落子，也可用 Tab 进入棋盘、方向键移动、空格或回车落子。人机对战时你执黑，电脑会优先取胜、阻挡对方成五，再比较攻防棋形。
- **保存**　同一账号共用一局。刷新会恢复服务端进度。每个账号可保存 100 份棋局，达到上限后需先删除旧存档，已有存档会保留。长时间离开前请点「保存棋局」，未保存的进度只在内存中保留，连续 30 分钟未访问、缓存被淘汰或服务重启后可能丢失。
- **观战**　点「邀请观战」后，持有链接的人无需登录即可看到本局。可在同一弹窗撤销链接并继续下棋，下次邀请会生成新链接。重新开局、切换模式或载入存档也会关闭原链接。观战快照在 30 分钟内未更新会过期。本机演示可用另一个浏览器打开链接，跨设备需使用双方都能访问的站点地址。
- **账号**　点击右上角用户名可修改密码。更改后需要重新登录。管理员可查看和删除所有存档、管理用户，仍有关联存档的账号可禁用。

## 使用 MySQL

不指定 `local` 时使用 MySQL。首次部署用有建库权限的账号执行脚本，应用使用对 `gobang_db` 有读写权限的独立账号。以下命令均在 `demo/` 下执行。

```sh
mysql -u root -p < src/main/resources/db/init-database.sql
```

通过进程环境提供配置，避免将口令写入仓库。随后运行 `java -jar target/demo-0.0.1-SNAPSHOT.jar`。

| 环境变量 | 用途 |
| --- | --- |
| `DB_USER`、`DB_PASSWORD` | MySQL 应用账号和密码，用户名默认 `gobang` |
| `SPRING_DATASOURCE_URL` | 自定义 JDBC 地址，默认连接本机 3306 端口的 `gobang_db` |
| `GOBANG_ADMIN_PASSWORD` | 首次启动时可选。仅当不存在 `admin` 时创建管理员，创建后可移除该变量 |
| `GOBANG_RABBIT_ENABLED` | 设为 `true` 后通过 RabbitMQ 分发已分享的观战快照，默认关闭 |
| `SPRING_RABBITMQ_HOST`、`SPRING_RABBITMQ_PORT`、`SPRING_RABBITMQ_USERNAME`、`SPRING_RABBITMQ_PASSWORD` | RabbitMQ 连接参数 |

### 从旧版升级

1. 先备份数据库。原版初始化脚本会删除存档表，请使用[本版脚本](demo/src/main/resources/db/init-database.sql)。已有完整表结构的数据库可直接沿用。本版只创建缺失的表，不改写旧表或已有账号。新表的手机号有唯一约束，旧表需要先核对空字符串和重复手机号再自行添加约束。多个账号共用同一号码时，请分别用用户名登录。
2. 原来公开的默认账号不会被自动删除或重置。若还在使用，请在对外开放前修改密码，同时轮换曾写入版本库的服务口令。旧 MD5 密码在成功登录后升级为 Spring Security 的 PBKDF2 格式。新库不预置通用密码。
3. 旧档的二维数组可直接载入。没有记录的历史手顺无法还原，按同屏双人继续。新档保留模式和已知手顺。旧版无法识别新密码和新存档格式，回滚时请配合备份。
4. 页面和后端应一起升级。落子、重开、存档和读档使用带 CSRF 令牌及棋局版本的 POST 请求。删除存档使用带 CSRF 令牌的 DELETE 请求。旧版由浏览器上传整个棋盘的写入接口已移除。

### 可选的多实例观战

单进程直接在本机分发已分享的快照。开启 RabbitMQ 后，每个实例使用独立临时队列监听 `gobang.spectators`，本机先更新，跨实例异步广播。消息服务离线时可继续下棋和本机观战。发送失败后，发布端每隔 2 秒重试，每个房间只保留最新快照或关闭通知。待发缓存最多容纳 2,000 个房间，保留 30 分钟。进程重启、缓存淘汰或接收端离线都可能使远端暂时显示旧局面，直至重新同步或过期。

登录会话和活动棋局仍在各自进程中，负载均衡需让同一棋手固定访问其原实例。新上线的实例要等下一次落子或重新邀请后才能收到快照。

## 测试与代码

`./mvnw clean verify` 使用独立的 H2 内存库，覆盖胜负与和棋、电脑落子、旧档转换、并发冲突、权限和观战，不依赖外部数据库或消息服务。

可选的浏览器测试使用 Node.js 20+ 和 Playwright。先完成上面的构建，在 `demo/` 目录下执行以下命令。

```sh
cd e2e
npm ci
npx playwright install chromium
npm test
```

测试自动在随机本机端口启动 JAR，使用独立的内存数据库，结束时关闭服务。已有 Chromium 时可通过 `CHROMIUM_PATH` 指定可执行文件并跳过浏览器安装。

| 位置 | 职责 |
| --- | --- |
| [game](demo/src/main/java/com/example/demo/game) | 连线判断、电脑选点、局面快照和存档校验 |
| [service](demo/src/main/java/com/example/demo/service) | Caffeine 按账号原子更新、存档权限和观战广播 |
| [controller](demo/src/main/java/com/example/demo/controller) | Spring MVC 接口、登录注册及管理功能 |
| [resources](demo/src/main/resources) | Thymeleaf 页面、原生 JavaScript、CSS、SQL 与环境配置 |
| [test](demo/src/test) · [e2e](demo/e2e) | JUnit、MockMvc 与浏览器回归测试 |

作者 [Kody Yu](https://github.com/kody1126) · [贡献指南](demo/.github/CONTRIBUTING.md) · [MIT 许可证](demo/LICENSE)
