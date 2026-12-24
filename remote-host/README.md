# 帧迹 USB 远测（开发中）

把帧迹从“本机监测工具”扩展为“主机 + 受测手机”的远程性能采集工具。当前已有两块可运行原型：

1. **Windows 主机 → USB ADB → Android 受测手机（零安装）**  
   受测手机只需开启 USB 调试并允许电脑授权，不安装帧迹、Scene 或 Shizuku。
2. **Windows 主机 → USB `adb forward` → 受测手机帧迹受测端代理**  
   受测手机需安装本测试版帧迹、运行 Shizuku ADB 模式，并在帧迹里启动“USB 远测”受测端代理。

Android 平板/手机主机 UI 已加入测试 APK：可连接另一台运行帧迹代理的设备并显示多图表实时看板。目前 Android 主机只在同一设备回环上完成界面/数据验证，真正的两台 Android 设备 USB 网络共享连接待实测。

这是只读监测功能：主机不安装 APK、不修改系统设置、不写 sysfs、不改温控/调度、不启动或停止受测端应用。

## 当前能力

- 通过 USB ADB 发现设备，显示“已授权 / 等待授权 / 离线”等状态
- 1 秒采样一次，实时显示：
  - 前台应用和当前采集图层
- 平均 FPS、当前窗口 1% Low FPS、平均帧时、当前窗口 P95/P99 帧时、帧间隔抖动 σ、窗口内帧数
  - 整机 CPU 负载
  - GPU 忙周期负载
  - 可用内存
  - HAL 上报的 CPU / GPU 温度
  - 电池温度和电量
  - 当前最高 CPU 核心频率
- 电池端净功率、电量、最高 CPU 频率
- 五张专业实时曲线：FPS/1% Low、平均/P95/P99 帧时、CPU/GPU 负载、CPU/GPU/电池温度、电池端净功率
- 布局：顶部状态条与小指标卡片优先显示，图表开关和趋势图在下方；每张趋势图独占整行、纵向排列并可滚动；可点「图表显示」独立开关五张图并记住偏好
- Windows 图表支持鼠标悬停：十字线定位历史样本，悬浮框显示当时时间、前台应用、FPS/1% Low、帧时、CPU/GPU、温度、电池净功率、应用 RSS、后台进程、电源状态及规则化分析提示
- 当前状态：前台应用 RSS、后台应用进程数与占用前三；电源状态（充电中/电池放电/插电净放电等）随样本更新
- 开始 / 停止采样与本次摘要
- 导出逐样本 CSV（UTF-8 with BOM，便于 Excel）
- 两种受测端模式：
  - Windows 主机点「开始监测」走 USB ADB 直接采集，受测端零安装
  - Windows 主机点「连接受测端代理」输入 6 位一次性配对码，走 `adb forward` 到本机 127.0.0.1:29876
- Android 受测端代理：前台服务、Shizuku 只读采集、随机配对码、V2 协议样本回传（含 1% Low、抖动、电池净功率）
- Android 主机测试界面：连接/断开、地址检测、五张趋势图、12 项指标、CSV 导出；在在线设备的回环地址上已验证实时数据看板

## 快速使用

1. 在受测 Android 手机上打开开发者选项和 **USB 调试**，用支持数据传输的 USB 线接到 Windows 电脑。
2. 解锁手机，在“允许 USB 调试吗”弹窗中确认这台电脑的指纹。
3. 启动主机端：
   - 已生成的自包含目录：`qa-build\remote-host\image\FrameScopeRemoteHost\FrameScopeRemoteHost.exe`
   - 或运行 `FrameScopeRemoteHost.jar`（需要 Java 17）
4. 点“刷新设备”，选择已授权的设备，点“开始监测”。
5. 结束后点“停止”查看摘要，点“导出 CSV”保存原始样本。

主机需要能够执行 `adb`：

- 默认从 `PATH` 中寻找 `adb.exe`
- 或设置环境变量 `ADB=C:\path\to\adb.exe`
- 或给 JAR 传 Java 属性 `-Dframescope.adb=C:\path\to\adb.exe`

自包含目录内含 Java 运行时，但不捆绑 Google Platform Tools；主机仍需安装 ADB。Windows 10/11 x64 是当前目标。

### 受测端代理模式（需要先在手机装帧迹）

1. 在受测 Android 手机安装本次构建的帧迹测试 APK，并让它连接已启动的 Shizuku（ADB 模式）。
2. 打开帧迹 → 功能 → 跨设备远测 → **USB 远测** → **启动代理**。
3. 页面会显示一次性的 6 位配对码。保持手机 USB 线连接电脑，并确认 `adb devices` 已授权。
4. Windows 主机先点“刷新设备”，再点顶部 **连接受测端代理**，输入手机显示的配对码。
5. Windows 主机自动执行 `adb forward tcp:29876 tcp:29876` 并连接 `127.0.0.1:29876`。停止时自动移除端口转发。

不需要同一 Wi-Fi。Windows 主机当前只通过 `adb forward` 连接代理，不直接连接 USB 网络共享 IP。

代理端口 `29876` 在手机所有网络接口上监听，使用本次启动随机生成的 6 位配对码校验；配对码和流量是明文 TCP，仅用于可信 USB/本机 adb 转发场景，不能当作安全的公网服务。不要将端口暴露到不可信网络。

## 构建

```powershell
powershell -ExecutionPolicy Bypass -File remote-host\build-host.ps1
```

脚本只使用 JDK 17（`JAVA_HOME` 或仓库 `deps\jdk`），不依赖 Gradle/Maven。输出：

- `qa-build\remote-host\jar\FrameScopeRemoteHost.jar`
- `qa-build\remote-host\image\FrameScopeRemoteHost\`：`jpackage` 生成的自包含 Windows app-image

只重新生成 JAR 可加 `-SkipImage`。

## 采集内容与口径

| 指标 | 来源 | 口径 |
|---|---|---|
| FPS / 帧时 | `dumpsys SurfaceFlinger --latency <layer>` 的呈现时间戳 | 每个约 1.1 秒窗口内的平均呈现帧率；主机不依赖与本机 `System.nanoTime` 的关系 |
| P95 / P99 帧时 | 同一窗口内的帧间隔 | 当前短窗口近似值，不是整场逐帧统计；逐样本值写入 CSV |
| 前台应用 | `dumpsys window displays` | 焦点窗口包名 |
| 图层 | `dumpsys SurfaceFlinger --list` | 优先 `SurfaceView[BLAST]`，其次 `SurfaceView`、`VRI-`；缓存 3 秒 |
| CPU% | `/proc/stat` 相邻采样增量 | 整机 0–100%；首个样本没有前值，因此为空 |
| CPU 频率 | `/sys/devices/system/cpu/cpu*/cpufreq/scaling_cur_freq` | 各在线核心快照，显示最大值 |
| GPU% | `/sys/class/kgsl/kgsl-3d0/gpubusy` | `busy/total`，无该节点时为空 |
| 内存 | `/proc/meminfo` | `MemAvailable` |
| CPU/GPU 温度 | `dumpsys thermalservice` 的 `Current temperatures from HAL` | 分别取 CPU / GPU 测点最高值 |
| 电池温度/电量 | `dumpsys battery` | `temperature/10`、`level` |

所有不可得值在界面显示 `—`，在 CSV 中为空字符串；**不会用 0 冒充不可用数据**。

受测端代理模式复用手机本机帧迹已有的 Shizuku 采样（`Bridge.call(14)` + `Sample.Reader`），再通过 `RemoteWire` V3 回传指标。`Bridge` 同时返回当前窗口的 P95/P99、帧数、1% Low 与帧间隔抖动；代理还回传本机 `BatteryGauge` 的电池端净功率 W（带符号，整机电池口径，不是 CPU/GPU 分项）、电源状态、前后台应用 RSS/进程摘要。后台进程按应用 UID 的 `ps` RSS 聚合，排除当前前台包和帧迹自身；RSS 可能重复计算共享页。Windows 直接 ADB 模式当前无法读取电池净功率，`power_W` 为空，界面显示 `—`；`layer` 在代理模式下也为空。

V3 新增 `app_rss_MiB`、`background_processes`、`background_top`、`power_state`。`protocol=V3`，需要主机与受测端同时更新；旧版 V2 会握手版本不匹配。

`1% Low` 当前定义为 `1000 / P99 帧时`，是从当前采样窗口算出的**窗口近似值**；尤其样本较少或偶发一次长卡顿时，1% Low 可能很低（例如有一次 503 ms 帧间隔时窗口 1% Low 约 1.99 FPS）。它是用于发现卡顿尖峰的诊断指标，不应外推为厂商跑分或整场逐帧 1% Low。`帧抖动` 是窗口内帧间隔的标准差 σ，单位为 ms。完整逐帧统计仍需后续累积去重所有呈现时间戳。

### FPS 判新和跨主机时钟

Android 的 SurfaceFlinger 时间戳和 Windows 的 `System.nanoTime()` 没有共同基准，不能把当前 Android 本机实现的 `now - timestamp` 判断照搬到桌面进程。主机端实现：

1. 第一次看到某图层只记录最新呈现时间戳，不立即显示 FPS；
2. 下一次采样确认最新时间戳确实前进，且距上次前进不超过 500 ms；
3. 以最新帧的滚动窗口计算 FPS 和帧间隔；
4. 两次采样都不前进时显示 `—`，不重复报旧值。

所以监测最前面的约 1 秒不会显示 FPS，这是启动预热，不是错误。

## CSV 字段

```text
elapsed_ms,epoch_ms,app,layer,fps,frame_avg_ms,frame_p95_ms,frame_p99_ms,low1_fps,frame_jitter_ms,frames,
cpu_pct,gpu_pct,available_GiB,cpu_C,gpu_C,battery_C,battery_pct,max_cpu_MHz,power_W,
app_rss_MiB,background_processes,background_top,power_state
```

- `elapsed_ms`：相对本次开始采样的主机单调经过时间，便于做时间轴
- `epoch_ms`：主机采样时刻的 Unix 毫秒时间
- `app`、`layer`：前台包名和图层名，可能包含正在使用的应用名称/Activity 名称
- `fps`、`low1_fps`、`frame_jitter_ms` 等：窗口统计；不可用为空
- `power_W`：受测端代理的电池端净功率 W；Windows 无安装直采当前不可用
- 历史 FPS 和温度曲线只在内存中保留最近 240 个样本；CSV 保存本次会话的所有样本

**隐私提醒**：CSV 不含序列号、型号、IMEI、账号、网络信息，但 `app` / `layer` 会暴露监测期间的前台应用。分享 CSV 前请按需删除这两列或做脱敏。设备选择框会显示 `adb devices -l` 提供的设备型号，仅用于主机本机识别，不写入 CSV。

## 只读边界

主机只执行下列 ADB 查询：

- `adb version`、`adb devices -l`
- `dumpsys window displays`
- `dumpsys SurfaceFlinger --list`
- `dumpsys SurfaceFlinger --latency <layer>`
- 一条批量只读 shell 脚本：
  - `head` 读取 `/proc/stat`
  - `cat` 读取 CPU `scaling_cur_freq`
  - `cat` 读取 GPU `gpubusy`
  - `grep` 读取 `/proc/meminfo`
  - `dumpsys thermalservice`
  - `dumpsys battery`

不会调用 `am start/force-stop`、`pm`、`settings put`、`cmd` 写操作、`input` 或向 sysfs 写值。测试只读取在线设备的系统指标，没有改写温控策略。

## 已验证与尚未验证

已验证：

- 桌面核心与 Swing 界面编译通过（JDK 17）
- 核心断言：CSV 引号转义、NaN 导出为空、摘要聚合、ADB shell 转义、主机↔代理协议往返
- Windows 主机进程可启动，主窗口创建后保持响应
- 通过 USB ADB 对在线 Android 设备实采：CPU/GPU/温度/内存等系统指标和 CSV 导出成功
- 目标画面静止/无连续呈现帧时，FPS 保持 `—`，不回退为 0
- 目标有连续动画时，Windows 主机直接 ADB 采集得到非零 FPS（实测约 149.8 / 162.3 FPS、窗口内 60 / 62 个呈现时间戳）以及 P95/P99 帧时
- 受测端代理真实启动、Shizuku 已连接、随机配对码生成成功；Windows 主机通过 `adb forward` + PIN 握手收到 `OK 2` 和连续 `SAMPLE` 行，新字段解析与 CSV 导出成功
- V2 代理在滚动动画期间实际输出非零 FPS、1% Low、P95/P99、抖动和电池净功率；例如收到 `fps=125.8 / low1=18.33 / p95=12.12 / p99=54.55 / jitter≈8.18 ms / power≈-3.27 W` 的样本
- Android 主机端界面在回环连接下完成握手，实时显示 CPU/内存/温度/电量、FPS/帧时/1% Low/抖动/功率及五张趋势图；测试时主机与受测端是同设备，受测端看到的前台是主机自身，因此该次回环的 FPS 只在主机页面刷新时出现间歇样本
- Android 主机“导出 CSV”按钮在收到样本后已启用并能打开系统 `ACTION_CREATE_DOCUMENT` 保存对话框；实际落盘文件未完成验证（设备随后被用于其他前台应用，未继续操作）
- Android 测试 APK 构建、覆盖安装、目标代理界面显示正常；没有崩溃日志
- 最终 V3 Windows 主机 JAR 启动冒烟：窗口正常创建并保持响应，无 stderr 异常；核心断言覆盖 V3 协议往返、CSV 列顺序/空值、进程摘要聚合
- 最终 V3 Windows 主机布局离线渲染冒烟：用合成遥测数据驱动界面，确认状态条与 15 张指标卡在上、整宽图表在下；模拟鼠标悬停到历史样本，十字线、数据点与含时间/应用/帧率/帧时/温度/功耗/后台状态/分析提示的浮框正确绘出（合成截图已删除，不对外展示）
- 最终 V3 Android APK 已安装到在线平板并完成实机回环回归：代理回传应用 RSS 约 242–251 MiB、后台应用进程 63 个、后台占用前列、电源状态“插电净放电”和电池端净功率约 −2.4 到 −6.3 W；Android 主机界面收到并显示这些新状态，新增指标卡和图表布局正常。最终版本号构建（4.6.0）在发布前再次重建，仍需安装确认版本与核心功能。

尚未验证：

- 真实游戏中的数值准确度、多图层/高帧率下与 PerfDog 或 Android 本机帧迹的逐项对比；目前非零 FPS 验证来自系统桌面的连续动画
- 不同厂商、不同 Android 版本上对 `SurfaceFlinger --latency` 输出格式的兼容性
- 两台 Android 设备间的实际 USB 网络共享连接、网关自动检测在真实 OTG 拓扑下的表现
- Android 主机 CSV 最终落盘/回读；Windows + `adb forward` 代理和回环 Android 主机已通
- 多个 Android 设备并行，以及代理模式的多主机并发（当前代理只保留一个主机连接）

## 已知局限

- 仍是开发中原型：Windows 与 Android 主机都可运行，但 Android 主机只做回环验证；单目标设备、只读监测
- 图层选择仍是启发式；多 Surface 的游戏或系统合成可能选错，后续需要手动指定图层
- P95/P99 只是秒级短窗口近似，不能替代 PerfDog 的整场逐帧 P99；要完整逐帧统计需持续累积呈现时间戳并去重
- 每秒约 3 次 ADB shell 进程调用；数值可用，但还不是低开销的常驻流式采集
- 代理每秒一次 Shizuku 采样；1% Low/P95/P99 只是每秒窗口近似，完整逐帧统计需后续扩展；Windows 代理模式依赖 adb forward
- 协议已升为 V2；旧版 Windows 主机/代理不兼容，需要同时更新
- 代理 TCP 未加密、配对码未加密，端口监听所有网卡；仅可信 USB/本机转发环境
- GPU 仅支持 `kgsl-3d0/gpubusy` 路径；其他 GPU 厂商会显示不可用
- 不显示网络、逐进程 GPU、GPU 频点、屏幕内容或系统日志
- 未实现应用启动、脚本自动化、多设备并行、曲线标注和 HTML/PDF 报告

## 后续路线（用户已选：两种主机、两种受测端模式都兼容）

| 阶段 | 主机 | 受测端 | 状态 |
|---|---|---|---|
| 1 | Windows | USB ADB，无安装 | 可运行原型，已实采到非零动态 FPS |
| 2 | Windows | 安装帧迹代理，经 `adb forward` + 随机 PIN 回传 | 可运行原型，真实代理回传已验证 |
| 3 | Android 主机 | 受测端安装帧迹代理，经 USB 网络回传同构指标与报告 | UI/协议已实现，回环验证通过；两台实体设备 OTG 连接待实测 |
| 4 | Android 主机 | 无安装 USB ADB 主机栈（OTG + USB Host API，难度较高） | 未实现，待评估 |

PC 主机与未来的受测端代理应共用同一指标字段、异常语义（空值不填 0）和 CSV 报告格式。代理模式仍需目标机运行帧迹并具备其采集权限；它不会绕过 Android 对普通应用的权限限制。

Android 主机两种路线各有代价：

- **受测端代理**：可复用帧迹的本地采集逻辑，实现风险较低；但需要在受测手机安装并启动帧迹，不是“完全零安装”。
- **Android 直接做 USB ADB Host**：更接近 PerfDog 的零安装体验，但需要在 Android USB Host API 上实现 ADB 传输/认证；不同设备 OTG、供电和数据角色支持不一。

当前 Windows 两种受测端模式和 Android 主机 + 代理的软件链路都已打通；下一阶段重点是两台实体 Android 设备间的 USB 网络共享实测、Android 主机 CSV 落盘验证，以及更精确的整场逐帧统计。不把未实现的部分标成可用。
