package me.maple_bamboo_team.timetask;

import com.mojang.logging.LogUtils;
import me.maple_bamboo_team.timetask.task.TimedCommandEntry;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import org.slf4j.Logger;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Mod.EventBusSubscriber(modid = Timetask.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class Config {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    // ======================== 时间同步配置 ========================

    // 定义时间源模式枚举
    public enum TimeSourceMode {
        SYSTEM, // 使用系统时间 (默认)
        NTP     // 使用 NTP 网络时间协议
    }

    private static final ForgeConfigSpec.EnumValue<TimeSourceMode> TIME_SOURCE_MODE = BUILDER
            .comment("Time source mode: SYSTEM (use server's local time) or NTP (sync from an external server).")
            .defineEnum("timeSourceMode", TimeSourceMode.SYSTEM);

    private static final ForgeConfigSpec.ConfigValue<String> NTP_SERVER = BUILDER
            .comment("NTP server address (e.g., pool.ntp.org). Only used if timeSourceMode is NTP.")
            .define("ntpServer", "pool.ntp.org");

    private static final ForgeConfigSpec.IntValue NTP_UPDATE_INTERVAL_TICKS = BUILDER
            .comment("NTP update interval in server ticks (20 ticks = 1 second). Default: 12000 ticks (10 minutes).")
            .defineInRange("ntpUpdateIntervalTicks", 12000, 20, Integer.MAX_VALUE);

    // ======================== 定时任务配置 (新格式: List of Strings) ========================

    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> TASK_ENTRIES_RAW = BUILDER
            .comment("List of precise timed commands. Format: Name|YYYY-MM-DD|HH:MM:SS|Command|DelaySeconds (Delay in seconds).")
            .defineList("taskEntries", Collections.emptyList(), o -> o instanceof String);

    // ======================== SPEC ========================
    public static final ForgeConfigSpec SPEC = BUILDER.build();

    // ======================== 运行时公共字段 (Public Runtime Fields) ========================

    public static TimeSourceMode timeSourceMode;
    public static String ntpServer;
    public static int ntpUpdateIntervalTicks;

    public static List<TimedCommandEntry> timedCommandEntries = List.of();


    /**
     * 任务条目解析器 (新版本，解析 Name|YYYY-MM-DD|HH:MM:SS|Command|DelaySeconds 格式的字符串)
     */
    private static TimedCommandEntry parseEntry(String entryString) {
        // 使用 | 分隔符将字符串分成 5 个部分
        String[] parts = entryString.split("\\|", 5);

        if (parts.length != 5) {
            LOGGER.error("Invalid task entry format (must be 5 parts separated by '|') for: {}", entryString);
            return null;
        }

        String name = parts[0].trim();
        String date = parts[1].trim();
        String time = parts[2].trim();
        String command = parts[3].trim();
        String delayStr = parts[4].trim();

        long delayMs;
        try {
            // 解析延迟时间（秒）并转换为毫秒
            long delaySeconds = Long.parseLong(delayStr);
            if (delaySeconds < 0) throw new NumberFormatException("Negative delay not allowed.");
            delayMs = delaySeconds * 1000L;
        } catch (NumberFormatException e) {
            LOGGER.error("Invalid delay value for task '{}'. Must be a non-negative integer (seconds). Error: {}", name, delayStr);
            return null;
        }

        try {
            String fullDateTime = date + " " + time;
            // 使用 YYYY-MM-DD HH:MM:SS 格式解析时间
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            LocalDateTime localDateTime = LocalDateTime.parse(fullDateTime, formatter);
            ZonedDateTime scheduledDateTime = localDateTime.atZone(ZoneId.systemDefault());

            return new TimedCommandEntry(name, scheduledDateTime, command, delayMs);

        } catch (DateTimeParseException e) {
            LOGGER.error("Failed to parse date/time for task '{}'. Format must be YYYY-MM-DD HH:mm:ss. Error: {}", name, e.getMessage());
            return null;
        } catch (Exception e) {
            LOGGER.error("Failed to parse config entry for task '{}'. Skipping. Error: {}", name, e.getMessage());
            return null;
        }
    }


    @SubscribeEvent
    static void onLoad(final ModConfigEvent event) {
        // --- 加载时间同步配置 ---
        timeSourceMode = TIME_SOURCE_MODE.get();
        ntpServer = NTP_SERVER.get();
        ntpUpdateIntervalTicks = NTP_UPDATE_INTERVAL_TICKS.get();

        // --- 加载和解析定时任务 ---
        List<TimedCommandEntry> parsedTasks = new java.util.ArrayList<>();

        // 遍历 List<String> 并进行解析
        for (String rawEntry : TASK_ENTRIES_RAW.get()) {
            TimedCommandEntry entry = parseEntry(rawEntry);
            if (entry != null) {
                parsedTasks.add(entry);
            }
        }

        timedCommandEntries = List.copyOf(parsedTasks);
        LOGGER.info("TimeTask: Loaded {} valid command entries with YMD HMS precision. Mode: {}", timedCommandEntries.size(), timeSourceMode);
    }
}