# Control-Watch · 腕间日常

面向 ProtoCentral HealthyPi Move 的 Android 手机应用和手表固件扩展，适配 Android 8.0 及以上版本。

**[下载 v0.2.0 预发布版](https://github.com/FAHASDGD/Control-Watch/releases/tag/v0.2.0)** · [安装步骤及开发说明](READ.md)

## 先用原厂固件连接

1. 在手机上安装 `ControlWatch.apk`，打开蓝牙，允许应用访问附近设备。
2. 点“搜索手表”，选择自己的 HealthyPi Move，按系统提示配对。
3. 查看固件版本、电量、心率、皮温和血氧点测结果。实际可用数据取决于手表固件和佩戴情况。

安装 APK 不会改写手表。专注计时依赖定制固件，可设置 1 至 60 分钟，手机断开后手表仍会继续计时。

**固件仅供开发验证。** 固件基于 ProtoCentral 3.1.0，尚未在实体手表上验证升级和恢复流程。请先阅读 [固件产物和刷写边界](READ.md#53-固件产物和刷写边界)，不要直接在日常佩戴的手表上跨版本升级。

## 源码

- [phone](phone) 包含 Android 应用、构建脚本和模拟测试。
- [watch](watch) 包含 Zephyr 扩展、依赖版本、构建及校验脚本。上游源码取自 [ProtoCentral 官方仓库](https://github.com/Protocentral/healthypi-move-fw/tree/582fc5376a4750e1c240f0ac9a189680525b3f45)。
- [READ.md](READ.md) 说明功能、蓝牙协议、隐私、构建方法与测试范围。
