// src/main/java/me/maple_bamboo_team/timetask/time/NtpClient.java
package me.maple_bamboo_team.timetask.time;

import com.mojang.logging.LogUtils;
import org.apache.commons.net.ntp.NTPUDPClient;
import org.apache.commons.net.ntp.TimeInfo;
import org.slf4j.Logger;

import java.io.IOException;
import java.net.InetAddress;

/**
 * NTP 客户端模块：封装 Apache Commons Net 库，用于从 NTP 服务器获取时间。
 * 负责实现毫秒级时间精度。
 */
public class NtpClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int TIMEOUT_MILLIS = 5000; // 5 秒超时

    /**
     * 从指定的 NTP 服务器获取当前时间戳（毫秒级）。
     *
     * @param hostName NTP 服务器地址
     * @return 成功获取到的 NTP 时间戳（从 Epoch 开始的毫秒数），失败则返回 -1
     */
    public static long getNtpTime(String hostName) {
        if (hostName == null || hostName.trim().isEmpty()) {
            LOGGER.warn("NTP server host name is empty. Cannot fetch time.");
            return -1;
        }

        NTPUDPClient client = new NTPUDPClient(); // 创建客户端对象
        try {
            client.setDefaultTimeout(TIMEOUT_MILLIS);
            InetAddress hostAddr = InetAddress.getByName(hostName);

            // 获取时间信息
            TimeInfo info = client.getTime(hostAddr);
            info.computeDetails(); // 计算偏移量

            Long offset = info.getOffset();
            if (offset != null) {
                // 计算实际的 NTP 时间戳（毫秒级精度）: 系统时间 + 服务器偏移量
                long ntpTime = System.currentTimeMillis() + offset;
                LOGGER.debug("NTP Time Success | Server: {} | Offset: {} ms | Time: {}",
                        hostName, offset, ntpTime);
                return ntpTime;
            } else {
                LOGGER.warn("Failed to compute time offset from NTP server: {}", hostName);
                return -1;
            }
        } catch (IOException e) {
            LOGGER.error("Error connecting to NTP server {}: {}", hostName, e.getMessage());
            return -1;
        } catch (Exception e) {
            LOGGER.error("An unexpected error occurred during NTP time synchronization:", e);
            return -1;
        } finally {
            // NTPUDPClient 不支持 try-with-resources，必须手动关闭资源
            client.close();
        }
    }
}