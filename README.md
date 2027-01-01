# Raven-bS-998

Raven-bS-998 是 Minecraft 1.8.9 的客户端模组，基于 `raven-bS-997.jar` 的反编译源码开发。

## 构建

在项目根目录运行以下命令。将示例路径换成本机的 JDK 8 安装目录。

```sh
export JAVA_HOME=/usr/lib/jvm/java-8-openjdk
gradlew -Dorg.gradle.java.home="$JAVA_HOME" build
```

## 使用

将 `build/libs/raven-bS-997.jar` 复制到 `mods/` 文件夹，建议用 Forge 11.15.1.2318 启动游戏。
