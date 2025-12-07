package me.maple_bamboo_team.timetask.task;

import com.mojang.logging.LogUtils;
import me.maple_bamboo_team.timetask.Config;
import me.maple_bamboo_team.timetask.Timetask;
import me.maple_bamboo_team.timetask.time.TimeSyncManager; // 依赖于 TimeSyncManager 提供的同步时间
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = Timetask.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.DEDICATED_SERVER)
public class TaskManager {
    private static final Logger LOGGER = LogUtils.getLogger();

    // 存储所有从配置中加载的定时任务
    private static List<TimedCommandEntry> loadedCommands = List.of();

    // 存储已被触发的任务的键 (任务名称 + 预定时间戳)，防止重复触发
    private static final Set<String> triggeredTaskKeys = Collections.synchronizedSet(new java.util.HashSet<>());

    // 存储已被触发并正在等待延迟结束的任务。
    // Key: 任务的唯一键 (name|timestamp)，Value: 任务的计划执行时间戳 (Epoch Millis)
    private static final Map<String, Long> tasksPendingExecution = new ConcurrentHashMap<>();

    private static MinecraftServer serverInstance;

    /**
     * 模组加载或配置重载时调用，从 Config 中加载任务。
     */
    public static void loadTasks() {
        loadedCommands = Config.timedCommandEntries;
        LOGGER.info("TaskManager loaded {} precise command entries.", loadedCommands.size());
    }

    /**
     * 服务器启动后，检查错过的任务 (已过期的应立即触发)。
     */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        serverInstance = event.getServer();

        if (!TimeSyncManager.isFunctional()) {
            LOGGER.warn("TimeTask is not functional (NTP failure). Skipping missed task check on server start.");
            return;
        }

        long currentTimeMillis = TimeSyncManager.getCurrentEpochTimeMillis();

        // 获取当前准确的带时区时间
        ZonedDateTime now = ZonedDateTime.ofInstant(
                Instant.ofEpochMilli(currentTimeMillis),
                ZoneId.systemDefault()
        );

        int missedCount = 0;

        // 检查错过的任务
        for (TimedCommandEntry entry : loadedCommands) {
            String entryKey = entry.name() + "|" + entry.scheduledDateTime().toInstant().toEpochMilli();

            // 检查：1. 预定时间是否已过？ 2. 任务是否尚未被触发？
            if (now.isAfter(entry.scheduledDateTime()) && !triggeredTaskKeys.contains(entryKey)) {

                triggeredTaskKeys.add(entryKey); // 标记任务已触发
                missedCount++;

                LOGGER.warn("Missed scheduled task '{}' detected (Scheduled: {}). Triggering delay now.",
                        entry.name(), entry.scheduledDateTime());

                // 将任务添加到待执行队列。计划执行时间：当前时间 + 延迟时间
                long executionTime = currentTimeMillis + entry.delayMs();
                tasksPendingExecution.put(entryKey, executionTime);
            }
        }

        if (missedCount > 0) {
            LOGGER.info("{} missed task(s) executed immediately upon startup.", missedCount);
        }
    }

    /**
     * 核心逻辑：每 Tick 检查是否有任务需要触发，以及是否有延迟计时结束的任务需要执行。
     */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.side == LogicalSide.SERVER && serverInstance != null) {

            if (!TimeSyncManager.isFunctional()) return;

            long currentTimeMillis = TimeSyncManager.getCurrentEpochTimeMillis();

            // 获取当前准确的带时区时间
            ZonedDateTime now = ZonedDateTime.ofInstant(
                    Instant.ofEpochMilli(currentTimeMillis),
                    ZoneId.systemDefault()
            );

            // --- A. 检查并触发新任务 ---
            for (TimedCommandEntry entry : loadedCommands) {
                String entryKey = entry.name() + "|" + entry.scheduledDateTime().toInstant().toEpochMilli();

                // 检查：1. 预定时间是否已到达或已过？ 2. 任务是否尚未被触发？
                if (now.isAfter(entry.scheduledDateTime()) && !triggeredTaskKeys.contains(entryKey)) {

                    triggeredTaskKeys.add(entryKey); // 标记任务已触发

                    LOGGER.info("Scheduled task '{}' triggered at {}. Delay ({}) starts now.",
                            entry.name(), now, formatDelay(entry.delayMs()));

                    // 将任务添加到待执行队列。计划执行时间：当前时间 + 延迟时间
                    long executionTime = currentTimeMillis + entry.delayMs();
                    tasksPendingExecution.put(entryKey, executionTime);
                }
            }

            // --- B. 执行延迟计时结束的任务 ---
            // 使用迭代器安全地遍历和移除 Map 中的元素 (非阻塞执行)
            tasksPendingExecution.entrySet().removeIf(entry -> {
                String entryKey = entry.getKey();
                Long scheduledExecutionTime = entry.getValue();

                // 检查：延迟计时是否已结束？
                if (currentTimeMillis >= scheduledExecutionTime) {

                    // 找到了需要执行的任务，获取其详细信息
                    TimedCommandEntry entryToExecute = findEntryByKey(entryKey);

                    if (entryToExecute != null) {
                        // 在 Minecraft 主线程上执行命令
                        serverInstance.execute(() -> {
                            LOGGER.info("Executing delayed command for task '{}' (Total Delay: {}): {}",
                                    entryToExecute.name(), formatDelay(entryToExecute.delayMs()), entryToExecute.command());

                            // 执行指令，权限等级 4
                            serverInstance.getCommands().performPrefixedCommand(
                                    serverInstance.createCommandSourceStack().withSuppressedOutput().withPermission(4),
                                    entryToExecute.command()
                            );
                        });
                    } else {
                        LOGGER.error("TaskManager failed to find TimedCommandEntry for key: {}", entryKey);
                    }

                    return true; // 延迟结束，从待执行 Map 中移除
                }

                return false; // 延迟未结束，保留在 Map 中继续等待
            });
        }
    }

    /**
     * 根据任务键 (name|timestamp) 查找对应的 TimedCommandEntry。
     */
    private static TimedCommandEntry findEntryByKey(String key) {
        for (TimedCommandEntry entry : loadedCommands) {
            if (key.equals(entry.name() + "|" + entry.scheduledDateTime().toInstant().toEpochMilli())) {
                return entry;
            }
        }
        return null;
    }

    /**
     * 辅助方法：将毫秒转换为更易读的秒格式。
     */
    private static String formatDelay(long delayMs) {
        return String.format("%.3f seconds", delayMs / 1000.0);
    }

    public static void reloadTasks() {
        loadTasks();
    }
}