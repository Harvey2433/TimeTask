package me.maple_bamboo_team.timetask.task;

import java.time.ZonedDateTime;

/**
 * 存储一个完整的定时指令条目，包括精确的触发时间、命令和延迟。
 */
public record TimedCommandEntry(
        String name,
        ZonedDateTime scheduledDateTime, // 精确的触发时间 (含年-月-日和时区)
        String command,
        long delayMs                    // 触发后需要等待的毫秒数
) {}