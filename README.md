# TimeTask - 定时任务

## 📝 项目简介

**TimeTask** 是一个专为 Minecraft Forge 服务器设计的模块，用于实现**精确到秒级**的定时指令执行功能。它提供了灵活的时间同步机制（支持系统时间或 NTP 网络时间），确保任务在预定时间触发。

## ✨ 核心特性

* **精确时间同步:** 支持两种时间源模式，确保任务执行的准确性：
    * **SYSTEM (系统时间):** 使用服务器的本地时钟作为时间参考。
    * **NTP (网络时间协议):** 通过连接外部 NTP 服务器（如 `ntp1.aliyun.com`）异步同步时间，避免本地时间漂移和系统时区问题。
* **高精度定时:** 任务触发时间精确到 **年-月-日 时:分:秒** (`YYYY-MM-DD HH:MM:SS`)。
* **二次延迟执行:** 支持在预定时间触发后，额外设置一个毫秒/秒级的延迟，以精细控制指令执行的间隔。
* **简单配置格式:** 采用可靠的字符串列表配置格式，避免了 TOML 复杂结构导致的配置重置问题。
* **命令支持:** 提供游戏内指令，用于查看当前同步时间、时间模式及已加载任务列表。

## ⚙️ 配置指南

配置文件位于 `/config/timetask-common.toml` (具体文件名可能因版本而异)。

### 1. 时间同步配置

| 配置项 | 默认值 | 描述 |
| :--- | :--- | :--- |
| `timeSourceMode` | `"SYSTEM"` | 时间源模式。可选值：`"SYSTEM"` (使用本地时间) 或 `"NTP"` (使用网络时间)。 |
| `ntpServer` | `"pool.ntp.org"` | 当 `timeSourceMode` 为 `"NTP"` 时，使用的 NTP 服务器地址。 |
| `ntpUpdateIntervalTicks` | `12000` | NTP 更新间隔，单位为服务器刻 (`20 ticks = 1 second`)。默认 10 分钟。 |

### 2. 定时任务配置（推荐格式）

任务使用 `taskEntries` 列表进行配置，这是一个由字符串组成的列表。

每个任务字符串必须包含 **5 个部分**，使用 **竖线 `|`** 进行严格分隔。

**格式：** `Name|YYYY-MM-DD|HH:MM:SS|Command|DelaySeconds`

#### 配置示例：

```toml
# List of precise timed commands. Format: Name|YYYY-MM-DD|HH:MM:SS|Command|DelaySeconds (Delay in seconds).
taskEntries = [
    # 任务 1: 在 2025年12月7日 22:28:05 立即执行指令 say timetasktest
    "ScheduledTest_01|2025-12-07|22:28:05|say timetasktest|0",
    
    # 任务 2: 在 2026年1月1日 00:00:00 触发，等待 5 秒后执行指令 broadcast Happy New Year!
    "NewYear_Event|2026-01-01|00:00:00|broadcast Happy New Year!|5"
]