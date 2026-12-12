# Craft Launcher

![build](https://github.com/Float-dream1/CraftLauncher/actions/workflows/build.yml/badge.svg)
![license](https://img.shields.io/badge/license-MIT-black)

A Minecraft launcher built with **Java 21 + JavaFX 21**, featuring a Material 3 (Android-like) UI
with light and dark themes. See the Chinese documentation below for details.

一个使用 **Java 21 + JavaFX 21** 编写的 Minecraft 启动器。
整体界面参考 Android 的 Material 3 设计语言，走"简洁 + 大面积留白 + 绿色主色"的方向，包含暗色 / 亮色两套主题（默认亮色）。

> 当前阶段：**真实启动游戏**已打通 —— 版本清单、多线程下载、SHA-1 完整性校验、缺损补全、Java 运行时探测与自动下载、
> natives 解压、legacy 资源铺平、命令行拼装与进程启动 / 停止（含运行状态反馈），并已用 **1.21.4 + Java 21** 实测通过；
> **六种模组加载器**（Fabric / Quilt / Forge / NeoForge / OptiFine / LiteLoader）可从「新建实例」向导一键安装；
> **模组管理**支持本地模组扫描 / 启停 / 删除 / 导入，并可直接从 **Modrinth**（公开 API，无需 Key）搜索下载；
> 每个实例都有独立的游戏目录（存档 / 模组 / 设置互不干扰），下载或检查时还能自动补装缺失的模组依赖，也能一键检查并更新已安装模组。
> **启动参数**可自定义窗口分辨率、全屏、JVM 参数与自动内存推荐，游戏异常退出时会把崩溃报告归档到 `crash-reports/`。
> 设置（主题 / 内存 / 游戏目录 / Java 路径 / 下载源 / 线程数 / 启动参数）会持久化到 `~/.craftlauncher/config.json`。
> Microsoft 登录仍是演示实现。

## 预览

| 首页（亮色，默认） | 首页（1.21.4 运行中，可一键停止） |
| --- | --- |
| ![首页亮色](preview/home-light.png) | ![运行中](preview/modern-running.png) |

| 启动准备（校验 / 解压 / 资源） | 真正拉起的 Minecraft 1.21.4 |
| --- | --- |
| ![启动准备](preview/launch-prep.png) | ![Minecraft 1.21.4](preview/minecraft-window.png) |

| 新建实例（版本 + 加载器） | 版本管理（真实安装的实例与加载器标识） |
| --- | --- |
| ![新建实例](preview/create-instance.png) | ![版本管理](preview/versions.png) |

| 加载器实例运行中（可一键停止） | 真正拉起的 Minecraft 1.7.10（LiteLoader 注入） |
| --- | --- |
| ![加载器实例](preview/loader-instance.png) | ![Minecraft 1.7.10](preview/minecraft-1710.png) |

| 首页（暗色，设置里切换即可） | 设置（Java 路径 / 内存 / 下载源） |
| --- | --- |
| ![首页暗色](preview/home-dark.png) | ![设置](preview/settings.png) |

| 下载（来自镜像源的版本清单） | 安装进度 |
| --- | --- |
| ![下载](preview/download.png) | ![安装进度](preview/install.png) |

| 完整性校验 | 账户 |
| --- | --- |
| ![完整性校验](preview/verify.png) | ![账户](preview/accounts.png) |

| 添加账户对话框 | |
| --- | --- |
| ![添加账户](preview/account-dialog.png) | |

| 模组管理（当前实例的模组，仅 Modrinth） | 从 Modrinth 搜索并下载模组 |
| --- | --- |
| ![模组管理](preview/mods.png) | ![Modrinth](preview/mod-search.png) |

| 依赖检查（缺失必需依赖） | 依赖全部满足 |
| --- | --- |
| ![依赖检查](preview/mod-deps.png) | ![依赖满足](preview/mod-deps-ok.png) |

| 模组更新（一键更新） | 启动参数（分辨率 / 全屏 / JVM / 自动内存） |
| --- | --- |
| ![模组更新](preview/mod-updates.png) | ![启动参数](preview/launch-options.png) |

## 运行

需要 **JDK 21**（项目通过 Gradle toolchain 指定 21）：

```bat
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot
gradlew.bat run
```

- 首次运行会由 Gradle Wrapper 下载 Gradle 9.9.1，并从 Maven Central 拉取 JavaFX 21.0.8 与 Gson 依赖。
- 也可以在本机 IDE 中直接运行 `com.craftlauncher.Launcher`。
- 启动游戏需要与版本匹配的 Java：启动器会读取版本的 `javaVersion.majorVersion`（以及 `javaVersion.component`），
  依次检查环境变量 `CRAFT_JAVA`、设置里的 Java 路径、系统已安装的 JDK / JRE（`Program Files\Eclipse Adoptium` 等）、
  已下载到游戏目录的运行时；**都不满足时会按 Mojang 运行时清单自动下载对应组件**（如老版本用 `jre-legacy`，
  1.21 用 `java-runtime-delta`），下载到 `<游戏目录>/runtime/<component>/<platform>/`。
- 无界面自检（会真实联网下载一个很小的远古版本并验证 / 破坏 / 补全）：

```bat
set CRAFT_SELFTEST=1
gradlew.bat run
```

- 无界面启动自检（准备文件后真正拉起游戏，存活 20 秒判定通过）：

```bat
set CRAFT_SELFTEST_LAUNCH=rd-132211
set CRAFT_JAVA=C:\Program Files\Eclipse Adoptium\jre-8.0.514.1-hotspot\bin\java.exe
gradlew.bat run
```

  现代版本同理（需 Java 21，首次会下载约 400 MB 资源）：

```bat
set CRAFT_SELFTEST_LAUNCH=1.21.4
set CRAFT_JAVA=C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot\bin\java.exe
gradlew.bat run
```

  模组加载器实例同理，把值换成版本 id 即可（会自动校验 / 补全，再拉起游戏）：

```bat
set CRAFT_SELFTEST_LAUNCH=fabric-loader-0.20.1-1.21.4
gradlew.bat run
```

  在开发机上实测通过（“启动并存活 20 秒”）的实例：`1.21.4`、`fabric-loader-0.20.1-1.21.4`、
  `quilt-loader-0.20.0-beta.9-1.21.4`、`1.20.1-forge-47.4.28`、`neoforge-21.4.161`、
  `1.20.1-OptiFine_HD_U_I5_pre4`、`1.7.10-LiteLoader1.7.10_04`。

其他常用命令：

```bat
gradlew.bat build        :: 编译 + 打包
gradlew.bat classes      :: 只编译，迭代调试时更快
```

## 下载与校验

### 镜像源

版本清单与游戏文件优先走 **BMCLAPI**，不可用时自动回退到官方源；也可以在设置页手动选择仅官方源。

| 源 | 用途 |
| --- | --- |
| BMCLAPI 优先（默认） | `launchermeta / piston-meta / piston-data / libraries.minecraft.net / resources.download.minecraft.net` 等官方域名自动改写为 `bmclapi2.bangbang93.com` |
| 官方源 | 直接使用 Mojang 官方地址 |

- 版本清单：`https://launchermeta.mojang.com/mc/game/version_manifest_v2.json`（按所选镜像解析）。
- 下载线程数默认 **16**，可在设置页调整（1 ~ 32）。
- 每个文件下载完成后都会校验 **SHA-1**，校验失败会在另一镜像上重试。
- 下载先写入同目录 `.part` 临时文件，成功后再原子重命名，避免留下半截文件。

### 三种任务

| 操作 | 入口 | 行为 |
| --- | --- | --- |
| 安装 | 下载页卡片 → `安装` | 拉取版本 JSON、资源索引，计算所有缺失文件后并行下载，完成后实例出现在版本管理 |
| 校验 | 版本管理行 `⋮` → `验证完整性` | 只读本地文件做 SHA-1 比对，**不产生任何下载**；缺失时列出问题文件 |
| 补全 | 校验结果 → `补全文件`，或版本管理 `⋮` → `补全缺失文件` | 只下载缺失 / 损坏的文件，不重复下载完好的文件 |

任务对话框显示阶段、已完成/总文件数、当前文件、实时速度与百分比，可随时取消；取消后已完成的部分会保留。

### 目录布局

游戏根目录默认 `%USERPROFILE%\.craftlauncher\games`（设置页可改），结构与官方启动器一致：

```
games/
├── versions/<id>/<id>.json          版本元数据
├── versions/<id>/<id>.jar           客户端 jar（OptiFine 等为补丁后的 jar）
├── versions/<id>/natives/           解压出的本地库（每次启动重建）
├── versions/<id>/mods/              该实例的模组（实例隔离，互不影响）
├── versions/<id>/saves/             该实例的存档
├── versions/<id>/options.txt 等     该实例的游戏内设置
├── libraries/<path>                 库文件（含 natives jar、加载器库）
├── assets/
│   ├── indexes/<assetIndexId>.json  资源索引
│   ├── objects/<hash[0..2]>/<hash>  资源对象
│   ├── virtual/<index>/             旧版虚拟资源（按名字铺平）
│   └── log_configs/<file>           日志配置
├── runtime/<component>/<platform>/  自动下载的 Java 运行时
├── installer-cache/                 下载过的 Forge / NeoForge / OptiFine / LiteLoader 安装包
└── logs/<id>-<时间>.log             游戏输出与安装器日志
```

版本管理页在启动时会扫描 `versions/*/`，把本地已安装的实例合并进列表。
每个实例启动时都被赋予自己的游戏目录 `<游戏目录>/versions/<id>/`（作为 `--gameDir`），
所以存档、模组、游戏内设置天然隔离；`libraries` / `assets` / `runtime` 仍然全局共享，避免重复下载。

### 启动游戏

首页大卡片的 `开始游戏`（或版本管理行的 `启动` / 双击）会走完整的启动流水线：

1. **检查文件**：版本未安装则先安装；已安装则做一次 SHA-1 校验，有缺失自动补全。
2. **选择 Java**：读取版本的 `javaVersion.majorVersion`，按 `CRAFT_JAVA` → 设置里的 Java 路径 → 系统 JDK/JRE → `java` 顺序挑选；
   运行时低于要求时直接报错（例如 `需要 Java 21 或更高版本，当前运行时为 Java 8`）。
3. **解压 natives**：清空 `versions/<id>/natives`，从各平台 natives jar 中解压（忽略 `META-INF/`），防路径穿越。
4. **准备资源**：现代版本直接使用 `assets/objects`；`map_to_resources` 的老版本铺到该实例目录下的 `resources/`，
   `virtual` 索引铺到 `assets/virtual/<index>`（`rd-132211` / `1.5.2` 等能正常显示资源）。
5. **拼装参数**：支持现代 `arguments.jvm/game`（含 rules 过滤与 `${...}` 占位符）和旧版 `minecraftArguments`；
   自动补齐 `-Xmx/-Xms`、`-Djava.library.path`、`-cp`、日志配置、离线 UUID 等。
6. **启动进程**：`ProcessBuilder` 在该实例目录下拉起（`--gameDir` 也指向它），输出写入 `logs/<id>-<时间>.log`；
   首页变为 `停止游戏`，退出后提示退出码并刷新界面。

启动过程中会弹出可取消的任务对话框，显示当前阶段、文件进度、当前文件与速度；取消不会留下未完成进程。
游戏日志位于 `%USERPROFILE%\.craftlauncher\games\logs\`；游戏异常退出时会自动把最新的崩溃报告归档到
`<游戏目录>/crash-reports/`，并在提示里给出文件名。

### 启动参数

`设置 → 启动` 卡片提供以下选项，全部会随 `config.json` 持久化：

| 选项 | 行为 |
| --- | --- |
| **窗口分辨率** | 拼装命令行时追加 `--width` / `--height`（默认 854×480），只影响游戏窗口大小 |
| **全屏启动** | 追加 `--fullscreen`，进入游戏即全屏 |
| **自动内存** | 覆盖「游戏」卡片里的手动内存分配，按物理内存的 1/4 推荐堆大小（2–8 GB，向上取 512 MB 整数倍），设置里会显示推荐值 |
| **JVM 参数** | 追加到每次启动的 JVM 参数里，支持引号与空格（如 `-XX:+UseG1GC -Dfoo="bar baz"`），自动做参数切分 |

`-Xmx` 在自动内存开启时来自推荐值，否则使用手动分配；`-Xms` 取 `min(堆大小, 1024MB)`。
无界面自检会打印实际拼出的命令行（含 `--width/--height/--fullscreen` 与自定义 JVM 参数）：

```bat
set CRAFT_SELFTEST_OPTIONS=1
set CRAFT_OPTIONS_INSTANCE=1.21.4
gradlew.bat run
```

### 设置持久化

主题、内存分配、游戏目录、Java 路径、下载源、下载线程数、语言与启动参数都会写入
`%USERPROFILE%\.craftlauncher\config.json`（临时文件 + 原子重命名写入，改动后 400ms 防抖保存，退出时再兜底保存一次）：

```json
{
  "theme": "LIGHT",
  "memoryMb": 4096,
  "gameDirectory": "C:\\Users\\<user>\\.craftlauncher\\games",
  "javaPath": "C:\\Program Files\\Eclipse Adoptium\\jdk-21.0.13.10002-hotspot\\bin\\java.exe",
  "language": "简体中文",
  "mirror": "BMCLAPI",
  "downloadThreads": 16,
  "windowWidth": 854,
  "windowHeight": 480,
  "fullscreen": false,
  "autoMemory": false,
  "jvmArgs": ""
}
```

- 配置文件缺失或字段非法时自动回落到默认值，不会启动失败。
- 设置页 `游戏` 卡片里的 **Java 运行环境** 行可以用文件选择器指定 `java.exe`（也接受 Java 安装目录）；
  启动时若该运行时版本低于版本要求，会自动改挑可用的运行时或给出明确错误。

### Java 运行时

启动一个版本时，启动器会先算出它需要的 Java 主版本号（来自版本 JSON 的 `javaVersion.majorVersion`，缺失时按 8 兜底），
然后按下面的顺序找运行时：

1. 环境变量 `CRAFT_JAVA` 指定的可执行文件（调试用，优先生效）；
2. 设置页里手工选择的 Java 路径；
3. 已下载到 `<游戏目录>/runtime/<component>/<platform>/` 的运行时；
4. 系统 JDK / JRE（扫描 `Program Files\Eclipse Adoptium`、`Program Files\Java`、`Program Files\Zulu`、
   `Program Files\Microsoft`、`Program Files\BellSoft`、`%USERPROFILE%\.jdks` 等目录，逐个跑 `java -version` 解析主版本号）；
5. 仍然没有合适运行时 → 从 Mojang 运行时目录 `all.json` 找到对应组件（`jre-legacy` / `java-runtime-alpha` /
   `beta` / `gamma` / `delta` / `epsilon`）的 manifest，按文件清单并行下载（同一套 16 线程 + SHA-1 校验 + `.part` 原子写入），
   解到 `runtime/<component>/<platform>/` 后直接使用。

启动任务对话框会显示当前阶段（检查文件 / 下载 Java 运行时 / 解压本地库 / 准备资源文件 / 启动游戏），
下载运行时期间同样显示进度、速度和当前文件。`CRAFT_FORCE_RUNTIME=1` 可强制走下载流程（自检用）。

### 模组加载器

版本管理页的 `新建实例` 会打开创建向导：选一个 Minecraft 版本，再选加载器（`原版` 或六种之一），
加载器版本列表会异步从各自的元数据接口拉取，选择后点 `安装` 即开始：

| 加载器 | 安装方式 |
| --- | --- |
| **Fabric** | 从 `meta.fabricmc.net` 取 profile JSON，写入 `versions/fabric-loader-<loader>-<mc>/`，库从 Maven 下载 |
| **Quilt** | 从 `meta.quiltmc.org` 取 profile JSON，同上 |
| **Forge** | 下载官方 installer jar，解出 `version.json`，再用 `java -jar installer.jar --installClient <gameDir>` 无头安装（官方 processors 自己处理） |
| **NeoForge** | 与 Forge 相同，从 `maven.neoforged.net` 取 installer；MC 1.21.4 对应 21.4.x 版本线 |
| **OptiFine** | 从 BMCLAPI 下载 OptiFine jar，用内置 `optifine.Patcher` 生成补丁 jar，并合成 `inheritsFrom` 的启动配置（launchwrapper + `--tweakClass optifine.OptiFineTweaker`） |
| **LiteLoader** | 从 `dl.liteloader.com` 取对应 MC 版本的最新构建，合成 `inheritsFrom` 配置（launchwrapper + `--tweakClass com.mumfrey.liteloader.launch.LiteLoaderTweaker`） |

安装前会自动确认基础版本已安装（缺什么补什么），安装完成后实例直接出现在版本管理里，
并带加载器标签；点击 `启动` 走的是同一套真实启动流水线（会自动带上加载器需要的库和参数）。

启动时针对不同加载器有几个必要处理：

- **Forge / NeoForge**：实例目录缺少 `<版本id>.jar` 时，自动从原版客户端复制一份（即官方安装器的
  client-extra 行为），否则它们的 `-DignoreList=${version_name}.jar` 匹配不到，模块层会冲突；
- **OptiFine**：补丁 jar 只包含改动过的类，启动时会把原版 jar 一并放进 classpath；
- 值为空的参数对（如 `--clientId`、`--xuid`）会被跳过，避免 launchwrapper 系加载器解析参数时丢失 `--accessToken`。

`CRAFT_SELFTEST=1` 时启动器不打开窗口，而是：

1. 通过 BMCLAPI 拉取版本清单，打印版本总数 / 最新版本；
2. 挑选一个体积很小的远古版本（`rd-132211` 等）安装；
3. 校验（应完全通过）→ 删除客户端 jar 模拟损坏 → 校验（应报告缺失）→ 补全 → 再次校验；
4. 输出 `[selftest] PASS` 并以退出码 0 结束，失败时退出码非 0 并打印原因。

运行时与加载器还有各自的无界面自检：

```bat
:: 强制下载 jre-legacy 并打印选中的 java
set CRAFT_FORCE_RUNTIME=1
set CRAFT_SELFTEST_RUNTIME=jre-legacy
gradlew.bat run

:: 安装 Fabric/Quilt/Forge/NeoForge/OptiFine/LiteLoader 某个构建
set CRAFT_SELFTEST_LOADER=FABRIC:1.21.4
gradlew.bat run
```

## 模组管理

导航栏 `模组` 页有两个标签页，顶部先选择「游戏实例」——所有操作都只作用于该实例自己的
`<游戏目录>/versions/<id>/mods/` 目录，不同实例的模组互不影响。

### 已安装

- 扫描当前实例的 `mods/` 下 `*.jar` / `*.jar.disabled`，从 `fabric.mod.json`、`quilt.mod.json`、
  `META-INF/neoforge.mods.toml`、`META-INF/mods.toml` 读取名称、版本与加载器；读不到元数据时退回展示文件名。
- 每行一个开关：关闭会把文件重命名为 `<名字>.jar.disabled`（游戏不会加载），再次打开即恢复。
- 支持删除（带确认对话框）、`导入本地模组`（文件选择器，可多选）、`打开模组文件夹`、刷新。
- 底部显示总数 / 启用数与模组目录路径。

### 下载模组

- 搜索框直接检索 **Modrinth**（公开 API，无需 Key）。
- 结果会按当前实例的 MC 版本与加载器（`fabric` / `quilt` / `forge` / `neoforge`）过滤，显示简介、作者与下载量；
  点 `下载` 取第一个兼容文件写入该实例的 `mods/`，完成后自动刷新已安装列表。
- **自动补依赖**：从 Modrinth 下载后会读取该文件的 `dependencies`，把 `required` 且缺失的依赖一并下载
  （先按固定版本，找不到就用同版本同加载器的最新兼容文件），提示里会给出补装数量。
- 少数作者禁止第三方下载的文件会回退为打开网页手动下载。

### 检查依赖

- 工具栏 `检查依赖`：用每个本地 jar 的 **SHA-1** 去 Modrinth `POST /version_files` 反查对应的项目和版本，
  收集已安装项目集合，再按 `required` 依赖找出缺失项（未知 jar 或查询失败的会单独计数，不影响结论）。
- 结果对话框列出缺失的依赖（项目名 + 版本号）；有缺失时可点 `自动补装`，启动器会逐轮解析并下载依赖直到没有新缺口
  （最多 8 轮，避免循环依赖死循环）。
- 无界面自检（安装 Iris → 应缺 Sodium → 自动补装 → 复查通过）：

```bat
set CRAFT_SELFTEST_MODDEPS=1
gradlew.bat run
```

### 模组更新

- 工具栏 `检查更新`：把当前实例每个 jar 的 SHA-1 批量反查 Modrinth，得到对应项目与已装版本，
  再取该项目在当前 MC 版本 + 加载器下的最新兼容文件，版本号不同即视为可更新。
- 结果对话框列出 `项目名 + 当前版本 → 最新版本`，可点 `一键更新`：下载新文件、把旧文件从 `mods/` 删除
  （如果旧文件原本是禁用状态，新文件也会保持禁用），完成后自动刷新列表。
- 依赖补装与更新是两条独立链路：更新只替换模组本体，不会重复下载依赖。
- 无界面自检（先装旧版 Sodium → 应检测到 1 个更新 → 一键更新 → 复查为 0）：

```bat
set CRAFT_SELFTEST_MODUPDATES=1
gradlew.bat run
```

## 目录结构

```
src/main/java/com/craftlauncher/
├── Launcher.java           入口，调用 Application.launch（并处理 CRAFT_SELFTEST）
├── App.java                应用外壳：无边框窗口、导航、页面切换、主题、弹层、安装/校验/补全编排
├── core/
│   ├── AppState.java       全局状态（账户 / 实例 / 设置 / 下载源 / 线程数）
│   ├── ScreenId.java       页面枚举：首页 / 版本管理 / 模组 / 下载 / 账户 / 设置
│   ├── SettingsStore.java  config.json 读写（Gson，原子写入）
│   └── Theme.java          暗色、亮色主题
├── model/                  Account、GameVersion 数据模型
├── download/
│   ├── MirrorSource.java   镜像源定义与官方地址 → BMCLAPI 地址改写
│   ├── Http.java           共享 HttpClient，字符串 GET 与流式文件下载
│   ├── Sha1.java           SHA-1 计算与比对
│   ├── VersionManifest.java / VersionSummary.java   版本清单
│   ├── VersionDetails.java 版本 JSON（客户端 jar、库、资源索引、日志配置、Java 版本）
│   ├── Artifact.java / LibraryArtifact.java / AssetObject.java / FileTask.java  下载任务模型
│   ├── AssetIndexParser.java  资源索引解析
│   ├── GamePaths.java      本地目录布局
│   ├── Downloader.java     固定线程池并行下载、镜像回退、重试、进度聚合、取消
│   └── DownloadService.java 清单缓存、安装 / 校验 / 补全任务编排
├── launch/
│   ├── JavaRuntime.java    Java 运行时探测（版本号解析）与选择
│   ├── RuntimeInstaller.java Mojang 运行时探测、下载与缓存
│   ├── NativeExtractor.java natives jar 解压（防路径穿越）
│   ├── AssetMaterializer.java 旧版资源铺平（virtual 全局 / map_to_resources 铺到实例目录）
│   ├── LaunchCommand.java  由版本元数据拼装 JVM + 游戏命令行（gameDir / 分辨率 / JVM 参数）
│   ├── MemoryAdvisor.java  按物理内存推荐堆大小
│   ├── CrashArchiver.java  异常退出时归档 crash-reports
│   └── GameProcess.java    游戏进程封装（存活判断、日志尾部、停止）
├── loader/                 模组加载器安装
│   ├── ModLoader.java / LoaderVersion.java   加载器与构建定义
│   ├── LoaderCatalog.java  各加载器的版本列表来源
│   ├── LoaderInstaller.java / Loaders.java   安装接口与公共工具
│   ├── MetaProfileInstaller.java  Fabric / Quilt（meta profile JSON）
│   ├── InstallerJarInstaller.java Forge / NeoForge（官方 installer 无头安装）
│   ├── OptiFineInstaller.java     OptiFine（Patcher + 合成配置）
│   └── LiteLoaderInstaller.java   LiteLoader（合成配置）
├── mod/                    模组管理
│   ├── ModSource.java / ModProject.java / ModFileInfo.java / ModEntry.java  数据模型
│   ├── ModDependency.java / ModVersionInfo.java  依赖与版本信息模型
│   ├── Mods.java           单个实例的模组扫描、元数据解析、启停、删除、导入、SHA-1
│   ├── ModDependencies.java 依赖检查（SHA-1 反查 Modrinth）与自动补装
│   ├── ModUpdates.java     模组更新检测与一键更新
│   └── ModrinthClient.java Modrinth 搜索、版本、哈希反查（无需 Key）
├── screen/                 六个页面 + Screen 基类
├── overlay/                添加账户、任务进度、校验结果、新建实例对话框
├── ui/                     自绘 Material 组件（MButton / MSwitch / MSlider / Segmented / ModalHost / Snackbar / NavRail / TopBar / WindowChrome / CraftCube / Icons / Ui / Ripple）
└── debug/
    ├── SnapshotWriter.java 无额外依赖的 PNG 截图工具（开发辅助）
    ├── Selftest.java       无界面下载链路自检
    ├── LaunchProbe.java    无界面启动链路自检
    ├── RuntimeProbe.java   无界面 Java 运行时下载自检
    ├── LoaderProbe.java    无界面加载器安装自检
    ├── ModProbe.java       无界面模组管理 / Modrinth 下载 / 依赖补装 / 更新检测自检
    ├── OptionsProbe.java   无界面启动参数自检（分辨率 / 全屏 / JVM 参数 / 自动内存）
    └── SettingsProbe.java  无界面设置持久化自检
src/main/resources/com/craftlauncher/styles/
├── base.css                组件样式（不含具体颜色）
├── theme-dark.css          暗色主题令牌
└── theme-light.css         亮色主题令牌
```

## 打包分发

`dist/` 里是可分发产物（由 `package.ps1` 生成，**不是安装版**）：

| 文件 | 说明 |
| --- | --- |
| `CraftLauncher-<版本>-single.exe` | 纯单文件 exe（约 30 MB）：双击即用，自带 Java 21 运行时，**不安装、不写注册表、不建快捷方式**；首次启动会把应用解压到 `%LOCALAPPDATA%\CraftLauncher\app-<版本>`（之后直接复用），所以第一次打开会多等几秒 |
| `CraftLauncher-<版本>-standalone.jar` | 可直接运行的单文件 jar（约 9.9 MB）：`java -jar` 启动，需要本机 JDK 21；首次启动会有 JavaFX 的 `Unsupported JavaFX configuration` 警告，可忽略 |

两个产物内容是同一个应用：exe 内部是 `jpackage` 生成的自带运行时镜像（JavaFX + Gson + 应用模块），
jar 则是把 JavaFX / Gson 一起打进同一个 jar（`java -jar` 从 classpath 加载，因此不走模块路径）。
运行数据（配置 / 游戏目录 / 日志）都在 `%USERPROFILE%\.craftlauncher`，与用哪种方式启动无关。

重新打包：

```bat
powershell -ExecutionPolicy Bypass -File .\package.ps1
```

- 需要 JDK 21（读 `JAVA_HOME`），脚本自动从 Gradle 缓存找 JavaFX / Gson 依赖；
- exe 由 `packaging\LaunchStub.cs` 编译而来：内嵌 zip 负载，首次运行解压到 `%LOCALAPPDATA%\CraftLauncher`，之后直接启动；
- 想验证「首次运行」流程或清缓存：删除 `%LOCALAPPDATA%\CraftLauncher` 目录即可；
- 图标由脚本用 `System.Drawing` 现场生成 256×256 `.ico`（绿色圆角方块 + 白色 C），可替换；
- 产物**未做代码签名**：分发时提醒 SmartScreen 选「更多信息 → 仍要运行」，杀软误报加白名单；
- 仅支持 Windows x64；macOS / Linux 需在对应系统上重新打包 `standalone.jar` 或 jpackage。


## 已实现的交互

- **无边框窗口**：顶部可拖动、双击标题栏最大化，四边 / 四角可缩放，右上角最小化 / 最大化 / 关闭。
- **导航**：左侧 Material 导航栏切换六个页面（首页 / 版本管理 / 模组 / 下载 / 账户 / 设置），页面切换带淡入 + 位移过渡。
- **实例隔离**：每个实例使用自己的游戏目录 `<游戏目录>/versions/<id>/`（`--gameDir`），存档、模组、游戏内设置互不干扰；
  版本管理行显示的是该实例自己的模组数量。
- **首页**：按时段问候、当前实例大卡片（等距草方块主视觉）、`开始游戏` / `停止游戏`、
  最近游玩卡片、公告列表、`查看全部` 跳转版本管理；游戏运行时按钮与提示随状态切换。
- **版本管理**：搜索过滤、`全部 / 正式版 / 带模组` 分段筛选、`新建实例` 向导（选版本 + 加载器并一键安装）、实例选中、
  单击选择 / 双击启动（运行中则停止）、每行 `⋮` 菜单（启动 / 打开所在文件夹 / 验证完整性 / 补全缺失文件 / 删除实例）。
- **模组**：`已安装` 列表（当前实例的名称 / 版本 / 加载器 / 文件大小，开关启停、删除、导入本地模组、打开文件夹）；
  `下载模组` 支持按当前实例的版本与加载器搜索 Modrinth，结果一键下载到实例 `mods/` 并自动补依赖；
  `检查依赖` 用 SHA-1 反查 Modrinth，缺失的必需依赖可一键自动补装；`检查更新` 找出可更新的模组并一键替换旧文件。
- **下载**：`正式版 / 快照` 切换、从镜像源异步加载版本清单（可刷新、失败可重试）、
  一键安装并实时显示阶段 / 文件进度 / 速度 / 百分比，安装完成后实例进入版本管理。
- **账户**：添加账户对话框（离线 / Microsoft 占位）、切换当前账户、删除账户、最多保留一个账户的保护。
- **设置**：主题即时切换、游戏目录（系统目录选择器）、Java 运行环境（文件选择器）、内存分配滑块、
  下载源与下载线程数、启动参数（分辨率 / 全屏 / 自动内存 / JVM 参数）、三个启动器开关、检查更新 / 日志提示位；所有设置自动持久化。
- **启动参数与崩溃归档**：分辨率通过 `--width/--height` 传给游戏、全屏等价于 `--fullscreen`、JVM 参数自动切分追加、
  自动内存按物理内存推荐堆大小；游戏非零退出码时自动归档最新崩溃报告并提示。
- **全局反馈**：底部 Snackbar 提示、对话框遮罩（Esc / 点遮罩关闭）、按钮 Ripple 水波纹。

## 开发辅助环境变量

这些开关只影响启动时的表现，方便截图与调试：

| 变量 | 作用 |
| --- | --- |
| `CRAFT_SCREEN` | 启动后直接打开某个页面，如 `DOWNLOAD`、`SETTINGS` |
| `CRAFT_THEME` | `LIGHT` 时使用亮色主题启动 |
| `CRAFT_LAUNCH` | 启动后自动启动游戏：`1` 表示当前选中实例，也可填版本 id（如 `rd-132211`） |
| `CRAFT_DIALOG` | `1` 时启动后直接打开添加账户对话框 |
| `CRAFT_CREATE` | `1` 时启动后直接打开「新建实例」向导 |
| `CRAFT_CREATE_LOADER` | 配合上一项，预选加载器，如 `FABRIC` |
| `CRAFT_CREATE_MC` | 配合上一项，预选 Minecraft 版本，如 `1.21.4` |
| `CRAFT_INSTALL` | 值作为版本 id，启动后自动开始安装（如 `rd-132211`） |
| `CRAFT_VERIFY` | 值作为版本 id，启动后自动执行完整性校验 |
| `CRAFT_JAVA` | 指定启动游戏使用的 java 可执行文件（优先于设置里的路径） |
| `CRAFT_SELFTEST` | `1` 时先跑无界面下载自检，不打开窗口 |
| `CRAFT_SELFTEST_LAUNCH` | 值作为版本 id，跑无界面启动自检后退出 |
| `CRAFT_SELFTEST_SETTINGS` | `1` 时跑无界面设置持久化自检（会临时改写并还原 config.json） |
| `CRAFT_SELFTEST_RUNTIME` | 值作为 Mojang 运行时组件（如 `jre-legacy`），跑无界面运行时下载自检 |
| `CRAFT_SELFTEST_LOADER` | 值形如 `FABRIC:1.21.4[:版本]`，跑无界面加载器安装自检 |
| `CRAFT_SELFTEST_MODS` | `1` 时跑无界面模组管理自检（Modrinth 搜索 → 下载 → 启停 → 删除） |
| `CRAFT_SELFTEST_MODDEPS` | `1` 时跑无界面依赖自检（安装 Iris → 检查出缺 Sodium → 自动补装 → 复查通过） |
| `CRAFT_SELFTEST_MODUPDATES` | `1` 时跑无界面更新自检（装旧版 Sodium → 检测到 1 个更新 → 一键更新 → 复查为 0） |
| `CRAFT_SELFTEST_OPTIONS` | `1` 时跑无界面启动参数自检；配合 `CRAFT_OPTIONS_INSTANCE` 指定实例 id |
| `CRAFT_MODS_UPDATE` | `1` 时「模组」页打开后自动执行一次更新检查（截图 / 调试用） |
| `CRAFT_SNAPSHOT_TALL` | `1` 时把窗口高度拉高到 1400 再截图，用于截取长页面（截图 / 调试用） |
| `CRAFT_MODS_TAB` | `search` 时「模组」页默认打开下载标签页（截图 / 调试用） |
| `CRAFT_MODS_QUERY` | 配合上一项，预设搜索关键词，如 `sodium` |
| `CRAFT_MODS_INSTANCE` | 预设「模组」页选中的实例，如 `fabric-loader-0.20.1-1.21.4` |
| `CRAFT_MODS_DEPS` | `1` 时「模组」页打开后自动执行一次依赖检查（截图 / 调试用） |
| `CRAFT_MODS_INSTALL` | 值形如 `sodium,lithium`，不打开窗口，直接把兼容模组下载到 `CRAFT_MODS_INSTANCE` 指定的实例（预览数据用） |
| `CRAFT_FORCE_RUNTIME` | `1` 时忽略本机运行时，强制下载对应的 Java 运行时 |
| `CRAFT_NO_PROXY` | `1` 时忽略系统代理，所有下载走直连（排查网络问题时用） |
| `CRAFT_DEBUG` | `1` 时打印导航项屏幕坐标 |
| `CRAFT_SNAPSHOT` | 启动后把窗口渲染为 PNG，值即输出文件路径 |
| `CRAFT_SNAPSHOT_DELAY` | 配合上一项，延迟毫秒数（默认 1500） |

## 开源与贡献

- **协议**：[MIT](LICENSE)；项目仅供学习与自用，与 Mojang / Microsoft 无关，Minecraft 相关资源版权归各自所有者。
- **构建**：`gradlew.bat build standaloneJar`；打包单文件 exe：`powershell -ExecutionPolicy Bypass -File .\package.ps1`。
- **CI**：推送到 `main` 会自动构建并上传 exe / jar 产物；打 `v*` tag 会自动创建 Release（见 `.github/workflows/build.yml`）。
- **反馈**：Bug / 建议请开 Issue；提交代码请开 PR，尽量附带复现步骤与日志（`%USERPROFILE%\.craftlauncher\games\logs`、`crash-reports`）。
- **目录**：源码在 `src/main/java/com/craftlauncher`，界面资源在 `src/main/resources/com/craftlauncher`，打包脚本见 `package.ps1` 与 `packaging/LaunchStub.cs`。

## 后续计划

启动链路、设置持久化、Java 运行时自动下载、六种加载器、实例隔离、模组管理（含依赖自动检查 / 补装）、
模组更新检测与一键更新、启动参数自定义（分辨率 / 全屏 / JVM 参数 / 自动内存 / 崩溃归档）都已经可用，剩下的大致是：

1. **账户**：Microsoft OAuth 设备码流程与令牌缓存；离线账户保留。
2. **模组体验**：模组包（整合包）安装、按实例独立配置镜像与下载参数。
3. **更多启动细节**：按实例覆盖启动参数、Java 参数预设、进程优先级与内存监控。

## 说明

- 图标来自 Google Material Symbols（Rounded），路径数据已内嵌在 `Icons.java` 中，运行时无需网络。
- 界面字体优先使用「Microsoft YaHei UI / Microsoft YaHei / PingFang SC / Noto Sans CJK SC / Segoe UI」。
- 项目使用 Gradle Kotlin DSL；JavaFX 依赖按当前操作系统自动选择 `win / mac / mac-aarch64 / linux / linux-aarch64` classifier。
- JSON 解析使用 Gson；HTTP 使用 JDK 自带 `java.net.http`，没有其他运行时依赖。
