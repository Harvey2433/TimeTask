package me.maple_bamboo_team.timetask;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import me.maple_bamboo_team.timetask.task.TaskManager;
import me.maple_bamboo_team.timetask.task.TimedCommandEntry; // <-- 新增导入
import me.maple_bamboo_team.timetask.time.TimeSyncManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Mod.EventBusSubscriber(modid = Timetask.MODID)
public class TimetaskCommand {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();

        LiteralArgumentBuilder<CommandSourceStack> timetaskCommand = Commands.literal("timetask")
                .requires(source -> source.hasPermission(2));

        timetaskCommand.then(Commands.literal("reload")
                .executes(context -> reloadConfig(context.getSource()))
        );

        timetaskCommand.then(Commands.literal("time")
                .executes(context -> outputCurrentTime(context.getSource()))
        );

        timetaskCommand.then(Commands.literal("tasklist")
                .executes(context -> outputTaskList(context.getSource()))
        );

        dispatcher.register(timetaskCommand);
    }

    private static int reloadConfig(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("§6[TimeTask] §eAttempting to reload configuration and re-initialize..."), false);

        // 1. 触发配置系统的重新加载 (Config.onLoad)
        // 2. 尝试重载并重新初始化 TimeSyncManager
        boolean success = TimeSyncManager.reloadConfigAndInitialize();

        if (success) {
            // 3. 如果时间同步成功，加载任务
            TaskManager.loadTasks();

            source.sendSuccess(() -> Component.literal("§a[TimeTask] Configuration and Tasks reloaded successfully. TimeTask is now functional."), false);
            return 1;
        } else {
            // 4. 如果失败，模块功能状态为 false，但命令仍然可用
            source.sendFailure(Component.literal("§c[TimeTask] Reload FAILED! NTP server is unavailable. Core timing functionality is disabled."));
            return 0;
        }
    }

    private static int outputCurrentTime(CommandSourceStack source) {
        long epochMillis = TimeSyncManager.getCurrentEpochTimeMillis();
        String formattedTime = DATE_TIME_FORMATTER.format(
                Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
        );

        String status = TimeSyncManager.isFunctional() ? "§aFunctional" : "§cDisabled";

        source.sendSuccess(() -> Component.literal("§6[TimeTask] Current Time Reference (Mode: " + Config.timeSourceMode + " | Status: " + status + "§6):"), false);
        source.sendSuccess(() -> Component.literal("§b Epoch (ms): §f" + epochMillis), false);
        source.sendSuccess(() -> Component.literal("§b Formatted:  §f" + formattedTime), false);

        return 1;
    }

    private static int outputTaskList(CommandSourceStack source) {
        // **修改点：直接从 Config 获取新的 TimedCommandEntry 列表**
        List<TimedCommandEntry> entries = Config.timedCommandEntries;

        source.sendSuccess(() -> Component.literal("§6[TimeTask] Loaded Precise Commands (" + entries.size() + ") " + (TimeSyncManager.isFunctional() ? "§a(Functional)" : "§c(Disabled)") + "§6:"), false);

        if (entries.isEmpty()) {
            source.sendSuccess(() -> Component.literal("§7  No precise commands are currently configured."), false);
        } else {
            for (TimedCommandEntry entry : entries) {
                // **修改点：使用新的格式化输出**
                String formattedTime = DATE_TIME_FORMATTER.format(entry.scheduledDateTime());
                String output = String.format("§6[%s] §f@§b%s §f(Delay: %dms) Cmd: %s",
                        entry.name(),
                        formattedTime,
                        entry.delayMs(),
                        entry.command()
                );
                source.sendSuccess(() -> Component.literal(output), false);
            }
        }
        return 1;
    }
}