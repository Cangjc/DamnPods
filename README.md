<div align="center">
  <img src="docs/icon.png" width="120" alt="DamnPods icon">
  <h1>DamnPods</h1>
  <p><strong>在澎湃 OS 4 上强兼苹果 AirPods，帮你逃离小米耳机。</strong></p>
  <p>Brutally forcing AirPods onto HyperOS 4 — so you can ditch Xiaomi earbuds.</p>
  <p>
    <a href="./README.md">简体中文</a> ·
    <a href="./README_EN.md">English</a>
  </p>
  <p>
    <img src="https://img.shields.io/badge/version-0.2.5--beta-FF6B2C?style=flat-square" alt="Version">
    <a href="https://github.com/Cangjc/DamnPods/stargazers"><img src="https://img.shields.io/github/stars/Cangjc/DamnPods?style=flat-square" alt="Stars"></a>
    <a href="https://github.com/Cangjc/DamnPods/issues"><img src="https://img.shields.io/github/issues/Cangjc/DamnPods?style=flat-square" alt="Issues"></a>
    <img src="https://img.shields.io/badge/Android-15%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 15+">
    <img src="https://img.shields.io/badge/libxposed-API%20102-5C6BC0?style=flat-square" alt="libxposed API 102">
    <a href="./LICENSE"><img src="https://img.shields.io/github/license/Cangjc/DamnPods?style=flat-square" alt="AGPL-3.0"></a>
  </p>
  <hr>
</div>

## 简介

**DamnPods** 是一个面向已 Root Android 设备的 AirPods 控制模块，基于 **libxposed API 102**，主要面向**小米澎湃 OS 4**。它为 AirPods 提供更完整的系统级体验：电量与降噪控制、佩戴检测、固定空间音频，以及控制中心和超级岛集成。

项目从 [P.O.D.S.](https://github.com/HXLH50K/PodsOnDroid) 独立延续而来，保留对上游项目的署名和源码声明。DamnPods 不是 Apple 官方软件，也不替代 Android 自身的蓝牙配对与 A2DP/HFP 音频链路。

> [!IMPORTANT]
> 当前版本为 **Beta**。基础功能已在一台小米 **澎湃 OS 4** 设备与 **AirPods 5（无线充电版，固件 1.0.0）** 上测试。**佩戴检测**与**固定空间音频**已通过本地构建和单元测试，但仍需在真机上完成验收；其他设备、系统版本与 AirPods 型号尚未验证。

## 核心能力

| 能力 | 说明 |
| --- | --- |
| AirPods 控制 | 左右耳与充电盒电量、降噪 / 通透 / 自适应、均衡器、按键与手势设置 |
| 佩戴检测 | 单耳摘下 / 双耳摘下两档策略；保留自动切换到扬声器的原有逻辑 |
| 固定空间音频 | 系统级固定空间音频，手动开关，依赖 Root；不是头部追踪空间音频 |
| HyperOS 集成 | 超级岛电量显示、控制中心设备卡片、耳机面板、设备卡片封面 |
| 应用体验 | 英文与简体中文、深浅色主题、模块自检、脱敏诊断导出 |

## 功能

<details>
<summary><b>AirPods 控制</b></summary>

- 左耳、右耳与充电盒电量显示，以及低 / 中电量提醒（测试功能）。
- 降噪、通透、关闭、自适应音频与均衡器控制。
- 对话感知、个性化音量、单耳降噪与睡眠佩戴暂停。
- 长按循环、麦克风选择、提示音、滑动操作与耳机重命名。
- 头部手势（实验性）及按型号、固件提供的其他能力。

> 实际可用项目取决于 AirPods 型号与固件版本。

</details>

<details>
<summary><b>佩戴检测</b></summary>

- 使用原有的“自动入耳检测”开关作为唯一的总开关；“佩戴检测”下拉框只选择策略，不再提供“关闭”选项。
- **单耳摘下（默认）**：两只耳机都在盒外时，只戴一只会暂停，重新戴上后恢复；一只耳机在充电盒内时保留原有的盒内例外逻辑。
- **双耳摘下**：只要任意一只耳机仍戴在耳朵里就继续播放，两只都摘下才暂停。
- “自动切换到扬声器”仍保持原有逻辑，位置和触发条件不变。
- 自动入耳检测关闭时，下拉框仍然可见但不可操作，并保留已选策略。
- 该功能只使用应用内设置，不修改 AACP 协议，不需要额外的 Root 权限或 Xposed 作用域。

</details>

<details>
<summary><b>固定空间音频</b></summary>

- 在“音频”区块的均衡器上方提供一个手动开关，用于切换系统级固定空间音频。
- 依赖 Root：应用通过短生命周期的 Root 辅助进程调用系统隐藏音频接口，并在写入前只读探测设备支持情况。
- 只实现“固定”模式，不包含头部追踪，也不接管 MiLink 或系统空间音频界面。
- 它是全局系统设置，可能影响其他使用空间音频的设备；不会在开机、连接或打开应用时自动修改。
- 开启前需要存在活跃的蓝牙 A2DP 音频输出；关闭不受此限制。

</details>

<details>
<summary><b>HyperOS 系统集成</b></summary>

- 连接时在 **HyperOS 超级岛（Super Island）** 短暂显示耳机电量，不会常驻，也不发送常驻通知。
- 控制中心设备卡片、耳机面板以及设备卡片封面等系统界面 hook。
- 通过 `com.android.bluetooth`、`com.xiaomi.bluetooth` 与 `com.android.systemui` 作用域实现。
- 以上集成仅适用于 HyperOS；其他 ROM 不提供这些界面适配。

</details>

<details>
<summary><b>应用与诊断</b></summary>

- 使用 Jetpack Compose 与 Miuix 构建界面，支持英文和简体中文。
- 模块状态自检，便于确认框架是否加载成功。
- 诊断信息导出，支持在分享前移除敏感字段。
- 不需要账号，不包含广告 SDK，也不会自动上传日志。

</details>

## 兼容性

| 项目 | 支持情况 |
| --- | --- |
| Android | Android 15（API 35）或更高版本 |
| 系统 | 小米澎湃 OS 4（已测试）；其他 ROM / 厂商未验证 |
| 耳机 | AirPods 5 无线充电版，固件 1.0.0（已测试）；其他 AirPods 型号未验证 |
| 框架 | 支持 libxposed API 102 的模块框架 |
| Root | 必需 |
| 新功能 | 佩戴检测、固定空间音频：本地检查通过，等待真机验收 |

<details>
<summary><b>已知限制</b></summary>

- 不支持 Apple ID / iCloud、查找、UWB、充电盒远程发声和固件刷写等 Apple 服务。
- 不支持头部追踪空间音频，也不接管系统空间音频弹窗或 MiLink 界面；固定空间音频是一个全局系统开关。
- 超级岛、控制中心设备卡片与耳机面板仅在 HyperOS 上可用，其他 ROM 不保证兼容。
- 多耳机管理、首次配对弹窗等不在当前范围内；其他 AirPods 型号与设备的支持仍待验证。
- 固定空间音频会改变系统级设置，并对所有兼容的空间音频设备生效，使用前请确认当前音频输出。

</details>

## 安装

1. 准备一台已 Root 的 Android 15+ 设备，并安装支持 libxposed API 102 的模块框架（例如 LSPosed）。
2. 从 [Releases](https://github.com/Cangjc/DamnPods/releases) 下载并安装 APK。若暂时没有 Release，可在 [Actions](https://github.com/Cangjc/DamnPods/actions) 中下载最近一次成功构建的 Artifacts。
3. 在模块框架中启用模块并确认作用域：
   - 正式构建：`com.cangjc.damnpods`
   - Debug 构建：`com.cangjc.damnpods.debug`
   - 目标进程：`com.android.bluetooth`、`com.xiaomi.bluetooth`、`com.android.systemui`
   - 模块已声明静态作用域；如果框架没有自动应用，请手动勾选。
4. 在 Android 蓝牙设置中配对 AirPods；不要同时启用其他 AirPods 控制模块，以免 hook 冲突。
5. 如果从 P.O.D.S. 升级，请先卸载旧模块。两者 applicationId 不同，模块作用域需要重新选择。
6. 首次打开 DamnPods 并确认模块自检状态；使用固定空间音频时请授予 Root 权限。

## 构建

需要 JDK 22、Android SDK Platform 36、Build-Tools 36、NDK 27 与 CMake 3.22.1。首次构建需要联网下载依赖。

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Windows PowerShell 使用 `.\gradlew.bat` 执行同一命令。Debug APK 生成在 `app/build/outputs/apk/debug/`。还可以运行：

```bash
./gradlew :app:lintDebug
bash app/src/test/cpp/run_tests.sh
```

开发与设备测试说明见 [docs](./docs/)。

## 反馈

提交问题前请先搜索已有 [Issues](https://github.com/Cangjc/DamnPods/issues)，并尽量附上：

- 手机型号、系统版本 / ROM、模块框架版本
- AirPods 型号与固件版本
- 复现步骤、预期结果与实际结果
- 相关截图与模块日志（请先隐藏个人信息）

## 技术栈

- Kotlin / Java / C++
- Jetpack Compose + Miuix
- libxposed API 102
- Gradle + Android Gradle Plugin + CMake / NDK
- AACP 协议与 HyperOS 系统 hook

## 许可证

本项目采用 [AGPL-3.0](./LICENSE) 许可证。上游 GPL-3.0 / AGPL-3.0 源码声明保留在对应文件中；分发修改版时请遵守 AGPL-3.0 的对应源码提供要求。

DamnPods 与 Apple Inc. 无关联，AirPods 是 Apple Inc. 的商标。

## 致谢

| 角色 | 成员 / 项目 | 说明 |
| --- | --- | --- |
| 维护者 | [Cangjc](https://github.com/Cangjc) | DamnPods 的开发与维护 |
| 直接上游 | [P.O.D.S.](https://github.com/HXLH50K/PodsOnDroid) · [HXLH50K](https://github.com/HXLH50K) | 独立延续的原始项目 |
| 上游实现 | [HyperPods](https://github.com/Art-Chen/HyperPods) · [Mo-SeTian/HyperPods](https://github.com/Mo-SeTian/HyperPods) | Hook 与均衡器参考；均衡器适配自 [`90064bd`](https://github.com/Mo-SeTian/HyperPods/tree/90064bdc2f18215ecb5e34c5eec791ef14e5e6db) |
| 协议参考 | [LibrePods](https://github.com/librepods-org/librepods) · [OpenPods](https://github.com/adolfintel/OpenPods) | AACP、空间音频等实现参考；已核对 LibrePods [`2e244d3`](https://github.com/librepods-org/librepods/tree/2e244d3fc7a52aa8bf6177480f1efa4f0d3bc415) |

## Star History

[![Star History Chart](https://api.star-history.com/svg?repos=Cangjc/DamnPods&type=Date)](https://star-history.com/#Cangjc/DamnPods&Date)
