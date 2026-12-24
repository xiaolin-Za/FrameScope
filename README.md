# 帧迹 3.5.0

适配荣耀 MagicPad 3 Pro（YLP-W00，Android 17，MagicOS 11），仅管理主用户 0。独立编写，未复用 Scene 代码。无联网权限，不开机自启，不定时强停。仅在主动开启悬浮窗时进行跨应用采样。Shizuku 客户端依赖为 dev.rikka.shizuku 的 api、provider、shared、aidl 13.1.5，随附 MIT 许可。原项目 https://github.com/RikkaApps/Shizuku-API

## 3.5.0：算力测试扩展版与全局功耗校准

顶部导航中间新增橙色「算力测试」入口；「监测」工作台底部的「应用与系统」里也保留同名入口。整个模块仍在同一个帧迹 APK 内，包名仍为 `local.calmpad`，不需要另装应用或申请新权限。详细说明见 [算力测试.md](算力测试.md)。

- **一轮体检**：五项基础测试——FP32 向量乘加、半精度 mediump、FP32 矩阵向量、INT32 整数吞吐、64 MiB 内存拷贝带宽。每项预热后测三轮，取中位数并报告波动与有限值校验。
- **稳定烤机与自定义内核**：可选择 MADD / MUL / ADD / MADD+ADD，vec4 / vec3 / vec2 / 标量，FP32 / mediump，持续 30 / 60 / 180 秒。每 0.5 秒绘制算力曲线，结束后给出平均、峰值、尾段保持率和最高温度。
- **硬件状态**：GPU / CPU 温度、GPU / CPU 负载、CPU 最高频（**MHz**）、可用内存、放电功耗、充电功率、电池电压/电量/温度/供电状态。右侧同时绘制温度曲线和功率曲线。
- **GPU 频率采样**：硬件状态新增「GPU 频率（点按采样）」。点按会先跑约 3 秒 GPU 短负载，同时调用帧迹原有 Shizuku 通道的 Perfetto `power/gpu_frequency` 采样 2.25 秒，显示「最近 / 峰值 MHz」并弹出变频事件数。免 Root 环境下 sysfs `gpuclk` 无读取权限，这是可用的频率来源；它不是连续曲线，空闲时直接采样可能没有事件，因此短负载由本页触发。
- **硬件状态自选**：卡片右上角「自选指标 ›」可多选显示内容，除默认 9 项（含 GPU 频率）外还可显示电池电量、电池温度、电池电压、电池电流、屏幕刷新率；「恢复默认」一键还原，选择保存在本机。
- **曲线图自选**：卡片右上角「自选曲线 ›」提供八种曲线可多选：温度（GPU / CPU，°C）、功率（放电 / 充电，W）、CPU 最高频（MHz）、负载（GPU / CPU，%）、可用内存（GiB）、电池温度（°C）、电池电量（%）、带符号电池电流（mA）。每条曲线保留最近 60 个采样点；可一键恢复默认（温度 + 功率）。
- **刷新间隔可调**：硬件状态卡右上角可选 0.5 / 1 / 2 / 5 秒刷新一次，默认 1 秒；曲线标题会同步显示对应时间窗（30 / 60 / 120 / 300 秒）。这是状态采样频率，不修改系统屏幕刷新率。
- **放电与充电分开**：按电池净电流方向拆分为「放电功耗」和「充电功率」两个互斥读数，不再把净功率取绝对值混在一起。功耗为电池侧净功率，不是充电器总输出或 GPU 独立功耗；测整机负载功耗应拔掉外接电源。
- **分部件功耗限制**：系统虽列出 CPU/GPU/NSP 等 14 个 PowerMonitor 通道，但这台平板所有通道连续读数均为 0、时间戳不前进，无法取得真实的 CPU/GPU/屏幕分项功耗；界面只展示整机电池净功率并明确标注，不用估算值冒充实测。
- **功耗单位校正（全应用统一）**：MagicOS 的 `CURRENT_NOW` 按 mA 上报，而 Android 文档为 µA；`BatteryGauge` 对已知荣耀系统特征并满足电荷计数异常的读数做 ×1000 校准，再算 V×I。3.5.0 已用它覆盖 GPT 原有的功耗路径：概览 `Board`、采样读取 `Sample.Reader`、录制 CSV 的 `battery_W/current_mA` 与工作台的充放电统计；不再只有算力测试页正确。3.5.0 之前已经录下的旧 CSV 仍保留旧单位，不会回写修正。
- **测试内容介绍**：一轮体检标题右侧有可点的「内容介绍」，页面右侧也保留完整说明卡，写清每项测试的用途、运算负载、计数口径与限制；专项烤机里实时显示当前内核及每轮运算量。
- **测试档案**：成绩只保存在本机 `ignite` 偏好中，最多 20 条，界面显示最近 4 条；清空只影响算力测试档案。
- 3.5.0 的功耗统一覆盖了 GPT 原 `Board.java`、`Sample.java` 的电池读取，以及 `Lab.java` 的充电/放电统计入口和文案；原有应用管理、悬浮窗与录制调度逻辑不改。概览的功率行现在显示「放电 x W · 充电 —」。

## 平板横屏布局

顶部为概览、应用、进程、方案。右侧提供详情、悬浮窗和设置。点处理器曲线或电池卡片查看详情，点排行查看进程，点内存进入应用管理，点图形处理器可采集最近的变频事件。概览曲线保留最近 40 次采样。操作记录和打开原版 Scene 的入口都在设置中。应用采用独立实现，无需安装 Scene 即可运行。

概览约每 1.5 秒采样，CPU 按 /proc/stat 的增量计算，进程排行按 ps 累计 CPU 时间差计算，单进程可能超过一个核心的 100%。最近有效的 GPU 负载最多保留 6 秒，旧读数标有秒数。概览的「充放功率」由 `BatteryGauge` 校准后的电流与电压计算，分成「放电 / 充电」显示，是电池侧净功率，不表示独立 GPU 功耗。核心区按该平板的 6+2 结构布局。

## 悬浮监测

点右上角「开启悬浮窗」，或在详细监测中点「开启悬浮窗」。首次使用请从系统设置中允许帧迹显示在其他应用上层，返回后即可使用。切到其他应用后拖动悬浮窗调整位置，点一下切换精简模式，点 × 或再次点顶部「关闭悬浮窗」关闭。锁屏期间暂停采样，系统可能在部分页面隐藏悬浮窗。

每秒左右读取前台窗口的呈现时间，估算近一秒的 FPS。多图层应用可能选错图层，数据不足时显示横线。屏幕 Hz 表示当前显示模式。CPU 百分比表示全机负载，频率为各 CPU 集群快照。GPU 温度约每五秒刷新。按需变频采样仍在看板中。采样本身会产生额外开销。

## 平板上使用

1. 用 ADB 模式启动 Shizuku，打开帧迹并允许连接、读取应用列表。设备重启后通常需要重新启动 Shizuku。若列表为空，请检查系统的应用列表权限并刷新。
2. 详细监测在前台每两秒更新 CPU、可用内存等指标，GPU 温度每六秒刷新。GPU 功耗使用 Android PowerMonitor 的能量变化量除以时间，属于通道平均功率，受采样间隔和系统处理影响，不能代替外接功耗仪。此平板当前固件的独立 GPU 能量计连续返回零，界面会显示不可用。GPU 频率点按采样，通过 Perfetto 读取 2.25 秒内的 power/gpu_frequency 事件，仅报告非零样本。采样时可滚动页面，空闲时可能没有事件。显示模式的刷新率不代表游戏帧率。
3. 应用页按 UID 合计 RSS，共享内存可能重复计数。全选仅包含当前筛选范围内未保护的普通第三方应用。检查通知、下载、云同步、支付和录音等应用后再批量操作。切换筛选、刷新会取消勾选。长按查看系统详情。
4. 释放内存仅发出 am kill 请求，系统可保留重要进程。强行停止使用 am force-stop，可能中断通知、丢失未保存内容。清存储缓存只使用 pm clear --cache-only，不会回退到清除数据。缓存不能撤销，可能需要重新下载资源。
5. 限制后台使用 RUN_ANY_IN_BACKGROUND，系统策略可在退出帧迹后继续生效，厂商可能覆盖。不会自动处理新安装的应用。取消全部勾选后按恢复限制，检查名单再确认，即可恢复工具记录的限制。卸载、清除帧迹数据前先恢复。恢复操作无法撤销强停或重建缓存。
6. 进程页可切换第三方或全部进程视图，点击一项查看父子关系和同应用组。系统、未知、共享 UID、受保护应用均不能直接关闭。允许关闭的组以应用包名为单位强停，操作前再次检查 UID 和进程重要性。不同 UID 的子进程不递归结束。进程列表是快照，需要时点刷新快照。
7. 方案只保存包名。在应用页先勾选，到方案保存。载入后回到应用页复核并点具体操作。所有记录只保存在本机。

## 本地构建

Windows PowerShell 7，JDK 17。设置 JAVA_HOME 指向 JDK 根目录。放入 Google Android SDK Platform 35 的 android-35 目录及 Build Tools 35 的 android-15 目录到 deps，确保 deps/android-35/android.jar 和 deps/android-15/aapt2.exe 存在。依赖 JAR 已随源码附带，来源为 Maven Central 对应 AAR 内的 classes.jar。运行 ./test.ps1 执行模拟测试，./build.ps1 编译及签名。AndroidX 注解不参与运行，编译器可能给出缺少注解和弃用提示。

算力测试的离屏自检在 `qa/` 中，不属于主 APK：`qa/src/local/calmpad/bench/GpuBenchInstrumentation.java` 会在后台创建独立 EGL 上下文并调用 `GpuEngine`，不打开界面、不抢前台。先运行 `powershell -NoProfile -ExecutionPolicy Bypass -File .\qa\build-qa.ps1` 生成 `qa-build\ignite-check.apk`，用 `adb install -r .\qa-build\ignite-check.apk` 安装后运行：

```powershell
adb shell am instrument -w -e mode quick local.calmpad.bench/.GpuBenchInstrumentation
adb shell am instrument -w -e mode stress -e stress_ms 3000 local.calmpad.bench/.GpuBenchInstrumentation
adb shell am instrument -w -e mode stress -e stress_ms 1800 -e kernel_op MUL -e kernel_width 4 -e kernel_half true local.calmpad.bench/.GpuBenchInstrumentation
adb shell am instrument -w -e mode battery local.calmpad.bench/.GpuBenchInstrumentation
```

首次构建自动生成本机签名密钥，密码由当前 Windows 用户 DPAPI 保护。源代码压缩包不含签名密钥。在原始工作目录保留 build/local.p12 和 build/key.dpapi 才能以相同签名覆盖更新。更换签名前请先恢复后台策略。
