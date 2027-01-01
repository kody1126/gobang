# 五子棋 · Gobang

这里是 Maven 项目目录。使用 JDK 17，可直接启动本机演示。

```sh
./mvnw clean verify
java -jar target/demo-0.0.1-SNAPSHOT.jar --spring.profiles.active=local
```

打开 [本机首页](http://127.0.0.1:8080/)，先注册再登录。本机演示的账号和手动存档保存在启动目录下的 `.gobang/`。

[完整使用说明、MySQL 升级、观战配置与浏览器测试](../README.md) · [MIT 许可证](LICENSE)
