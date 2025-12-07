package me.maple_bamboo_team.timetask;

import com.mojang.logging.LogUtils;
import me.maple_bamboo_team.timetask.task.TaskManager;
import me.maple_bamboo_team.timetask.time.TimeSyncManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(Timetask.MODID)
public class Timetask {

    public static final String MODID = "timetask";
    private static final Logger LOGGER = LogUtils.getLogger();

    public Timetask() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        // 注册 commonSetup 方法
        modEventBus.addListener(this::commonSetup);

        // 注册 Forge 主事件总线 (用于 ServerStartingEvent, Tick 事件, Command注册)
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(TimetaskCommand.class);
        MinecraftForge.EVENT_BUS.register(TaskManager.class);

        // 注册配置
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            // CALL: 调用初始化方法，现在它不会抛出异常，而是返回成功状态
            boolean success = TimeSyncManager.initialCheckAndInitialize();

            // CALL: 加载任务
            TaskManager.loadTasks();

            LOGGER.info("TimeTask Mod (Server-Only) commonSetup finished. Functional status: {}", success ? "ENABLED" : "DISABLED");
            LOGGER.info("TimeTask Config Mode: {}", Config.timeSourceMode);
            LOGGER.info("Initial Epoch Time (ms, fallback if disabled): {}", TimeSyncManager.getCurrentEpochTimeMillis());
        });
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        // 确保 TaskManager 在服务器启动时检查错过的任务
        // TaskManager.onServerStarted 负责此逻辑，这里仅保留示例日志
        LOGGER.info("TimeTask: HELLO from server starting");
    }
}