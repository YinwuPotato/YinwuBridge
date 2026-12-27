package io.yinwu.bridge;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.util.Optional;
import java.util.logging.Logger;

/**
 * YinwuBridge —— 大厅「传送门切服」的 Velocity 侧实现。
 *
 * <p>后端插件（YinwuLobbyPorts）通过自定义通道 {@code yinwu:switch} 发送
 * {@code UTF 玩家名}{@code UTF 子服名}，这里直接调用 Velocity 的
 * {@code createConnectionRequest} 完成切服 —— 不走 bungeecord 老通道，
 * 不依赖 bungee-plugin-message-channel 配置。
 */
@Plugin(id = "yinwubridge", name = "YinwuBridge", version = "1.0.6",
        description = "Lobby portal server switching", authors = {"Yinwu"})
public final class YinwuBridge {

    private static final MinecraftChannelIdentifier CHANNEL =
            MinecraftChannelIdentifier.create("yinwu", "switch");
    /** 切服成功后，通知目标服"这个玩家是被切过来的"，用于进大厅统一传送。 */
    private static final MinecraftChannelIdentifier ARRIVE_CHANNEL =
            MinecraftChannelIdentifier.create("yinwu", "arrive");

    private final ProxyServer server;
    private final Logger logger = Logger.getLogger("YinwuBridge");

    @Inject
    public YinwuBridge(ProxyServer server) {
        this.server = server;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        this.server.getChannelRegistrar().register(CHANNEL);
        this.server.getChannelRegistrar().register(ARRIVE_CHANNEL);
        // 重启后清空旧的到达记录，避免残留记录误触发
        try {
            java.nio.file.Path dir = java.nio.file.Paths.get("plugins", "YinwuBridge", "arrivals");
            java.nio.file.Files.createDirectories(dir);
            try (java.nio.file.DirectoryStream<java.nio.file.Path> stream =
                         java.nio.file.Files.newDirectoryStream(dir, "*.txt")) {
                for (java.nio.file.Path path : stream) {
                    java.nio.file.Files.deleteIfExists(path);
                }
            }
            this.logger.info("已清空到达记录目录");
        } catch (Throwable throwable) {
            this.logger.warning("清空到达记录失败: " + throwable);
        }
        this.logger.info("YinwuBridge 已启用，监听通道 " + CHANNEL.getId());
    }

    /** 玩家完整连上某个子服后触发：连到 lobby 就发到达通知（此时连接已建立，消息不会丢）。 */
    @Subscribe
    public void onServerConnected(com.velocitypowered.api.event.player.ServerConnectedEvent event) {
        String target = event.getServer().getServerInfo().getName();
        if (!target.equalsIgnoreCase("lobby")) {
            return;
        }
        // 只有"从别的服切过来"才算到达；登录/重连时没有上一个服
        if (!event.getPreviousServer().isPresent()) {
            return;
        }
        try {
            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            java.io.DataOutputStream out = new java.io.DataOutputStream(buffer);
            out.writeUTF(event.getPlayer().getUsername());
            out.flush();
            event.getServer().sendPluginMessage(ARRIVE_CHANNEL, buffer.toByteArray());
            this.logger.info("到达通知: " + event.getPlayer().getUsername() + " → " + target);
            writeArrival(event.getPlayer().getUsername(), event.getPlayer().getUniqueId().toString());
        } catch (Throwable throwable) {
            this.logger.warning("到达通知发送失败: " + throwable);
        }
    }
    /** 把"谁刚切进大厅"写进 arrivals/<uuid>.txt（一人一文件，互不影响）。 */
    private void writeArrival(String playerName, String uuid) {
        try {
            java.nio.file.Path dir = java.nio.file.Paths.get("plugins", "YinwuBridge", "arrivals");
            java.nio.file.Files.createDirectories(dir);
            java.nio.file.Files.write(dir.resolve(uuid + ".txt"),
                    String.valueOf(System.currentTimeMillis()).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.TRUNCATE_EXISTING,
                    java.nio.file.StandardOpenOption.WRITE);
        } catch (Throwable throwable) {
            this.logger.warning("写到达记录失败: " + throwable);
        }
    }
    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!CHANNEL.equals(event.getIdentifier())) {
            return;
        }
        if (!(event.getSource() instanceof ServerConnection)) {
            return;
        }
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(event.getData()));
            String playerName = in.readUTF();
            String serverName = in.readUTF();
            Optional<RegisteredServer> target = this.server.getServer(serverName);
            if (!target.isPresent()) {
                this.logger.warning("切服失败：代理里没有服务器 " + serverName);
                return;
            }
            Optional<Player> player = this.server.getPlayer(playerName);
            if (!player.isPresent()) {
                this.logger.warning("切服失败：玩家不在线 " + playerName);
                return;
            }
            this.logger.info("切服：" + playerName + " -> " + serverName);
            player.get().createConnectionRequest(target.get()).fireAndForget();
        } catch (Throwable throwable) {
            this.logger.warning("切服消息解析失败: " + throwable);
        }
    }
}