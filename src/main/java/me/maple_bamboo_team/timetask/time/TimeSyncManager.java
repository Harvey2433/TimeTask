// src/main/java/me/maple_bamboo_team/timetask/time/TimeSyncManager.java
package me.maple_bamboo_team.timetask.time;

import com.mojang.logging.LogUtils;
import me.maple_bamboo_team.timetask.Config;
import me.maple_bamboo_team.timetask.Timetask;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.concurrent.CompletableFuture;

@Mod.EventBusSubscriber(modid = Timetask.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.DEDICATED_SERVER)
public class TimeSyncManager {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static volatile long currentEpochTimeMillis = System.currentTimeMillis();

    private static long serverTicks = 0;
    private static long lastNtpUpdateTick = -1;

    // ADDED: 模块功能状态标志
    private static volatile boolean isModuleFunctional = false;

    /**
     * 获取当前时间戳（毫秒级）。如果模块功能禁用，则回退到系统时间。
     */
    public static long getCurrentEpochTimeMillis() {
        // 如果模块未启用，或者在 SYSTEM 模式下，则返回系统时间
        if (!isModuleFunctional || Config.timeSourceMode == Config.TimeSourceMode.SYSTEM) {
            return System.currentTimeMillis();
        }

        // NTP 模式：返回上次 NTP 时间 + 自上次更新以来的流逝时间
        long timeElapsedSinceLastUpdate = System.currentTimeMillis() - currentEpochTimeMillis;
        return currentEpochTimeMillis + timeElapsedSinceLastUpdate;
    }

    /**
     * 检查模块是否处于功能状态（NTP 可用或 SYSTEM 模式）。
     */
    public static boolean isFunctional() {
        return isModuleFunctional;
    }

    /**
     * 执行同步的 NTP 服务器连通性检查。
     */
    private static boolean initialNtpCheck() {
        if (Config.timeSourceMode == Config.TimeSourceMode.SYSTEM) {
            LOGGER.info("TimeSourceMode is SYSTEM. Skipping NTP server availability check. Module will be functional.");
            return true;
        }

        LOGGER.info("Performing synchronous check of NTP server: {}...", Config.ntpServer);

        long ntpTime = NtpClient.getNtpTime(Config.ntpServer);

        if (ntpTime > 0) {
            currentEpochTimeMillis = ntpTime;
            LOGGER.info("NTP server check SUCCESS. Initial time set.");
            return true;
        } else {
            // 使用 ANSI 颜色码输出红色错误信息
            LOGGER.error("\u001B[31m[TimeTask Error] NTP server check FAILED for {}. Core timing functionality is DISABLED until successful reload.\u001B[0m", Config.ntpServer);
            return false;
        }
    }

    /**
     * 模组加载或重载时调用的初始化方法。
     * 不再抛出异常，而是返回成功状态并设置 isModuleFunctional。
     */
    public static boolean initialCheckAndInitialize() {
        LOGGER.info("TimeSyncManager Initializing. Mode: {}", Config.timeSourceMode);

        boolean success = initialNtpCheck();

        isModuleFunctional = success; // 设置模块功能状态

        if (success) {
            // 如果是 SYSTEM 模式，确保基准时间设置为系统时间
            if (Config.timeSourceMode == Config.TimeSourceMode.SYSTEM) {
                currentEpochTimeMillis = System.currentTimeMillis();
            }
            if (Config.timeSourceMode == Config.TimeSourceMode.NTP) {
                LOGGER.info("Initial NTP sync scheduled. Server: {}", Config.ntpServer);
            }
        }

        return success;
    }

    /**
     * 模组重载配置时调用的方法 (由命令触发)。
     */
    public static boolean reloadConfigAndInitialize() {
        // 重新运行关键检查和初始化
        return initialCheckAndInitialize();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.side == LogicalSide.SERVER) {

            // 检查功能状态：如果未启用，跳过 NTP 更新逻辑
            if (!isModuleFunctional) return;

            serverTicks++;

            // 只有在 NTP 模式下，并且达到更新间隔时才触发 NTP 异步更新
            if (Config.timeSourceMode == Config.TimeSourceMode.NTP &&
                    serverTicks >= lastNtpUpdateTick + Config.ntpUpdateIntervalTicks) {

                lastNtpUpdateTick = serverTicks;

                CompletableFuture.supplyAsync(() -> NtpClient.getNtpTime(Config.ntpServer))
                        .thenAccept(ntpTime -> {
                            if (ntpTime > 0) {
                                currentEpochTimeMillis = ntpTime;
                                LOGGER.info("NTP Time updated successfully. Next update in {} ticks.", Config.ntpUpdateIntervalTicks);
                            } else {
                                // 注意：这里失败不会禁用整个模块，只会在下一个周期重试
                                LOGGER.warn("NTP time fetch failed. Will retry in {} ticks.", Config.ntpUpdateIntervalTicks);
                            }
                        });
            }
        }
    }
}