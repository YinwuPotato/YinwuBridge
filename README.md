# YinwuBridge · Velocity 切服桥

[下载最新版本](https://github.com/YinwuPotato/YinwuBridge/releases/latest) · **1.0.7** · Velocity 4.2.0 · Java 25

让 [YinwuLobbyPorts](https://github.com/YinwuPotato/YinwuLobbyPorts) 的 `server <子服名>` 动作通过 Velocity 完成切服。玩家从其他子服回到大厅时，代理会通知大厅插件，让它把玩家送到配置的出生点。

## 1.0.7 更新

- 代理找不到目标子服时，会直接告知发起切服的在线玩家，方便排查菜单或传送门里的服名。
- 到达通知现在区分发送成功、通道未接受和发送异常。即使消息发不出去，代理仍会尝试写入共享到达记录。

## 兼容与冲突

只在代理端安装一份切服桥。若其他代理插件也处理 `yinwu:switch`，请只保留一个处理端，避免重复发起切服。可同时供 [YinwuMenu](https://github.com/YinwuPotato/YinwuMenu/releases/latest) 和 [YinwuLobbyPorts](https://github.com/YinwuPotato/YinwuLobbyPorts/releases/latest) 使用。

## 安装

1. 在 `velocity.toml` 的 `[servers]` 中配置各子服。到达通知只对名称为 `lobby` 的大厅发送，名称忽略大小写。
2. 停止代理，将 `yinwu-bridge-1.0.7.jar` 放进代理的 `plugins/` 目录，移走旧版后重启。确认日志出现「YinwuBridge 已启用」。
3. 如需大厅传送门，在 Paper 大厅安装 YinwuLobbyPorts，编辑 `plugins/YinwuLobbyPorts/lobby.yml`。例如，传送门动作 `server survival` 需要代理中存在 `survival`。
4. 在大厅配置好 `lobby-spawn`，从子服返回大厅，验证玩家落点。首次登录、断线重连到大厅时没有上一站，不触发到达通知。

桥本身没有管理命令和配置文件，无需打开 `bungee-plugin-message-channel`。仅在信任各后端及其插件的代理网络中使用，切服请求由后端提供玩家名与目标子服名。

## 消息格式

| 通道 | 方向 | 载荷 |
| --- | --- | --- |
| `yinwu:switch` | 后端 → 代理 | 用 `DataOutputStream.writeUTF` 依次写入玩家名、目标子服名 |
| `yinwu:arrive` | 代理 → 大厅 | 用 `writeUTF` 写入玩家名 |

代理只处理来自 `ServerConnection` 的切服请求。玩家离线或代理未登记目标服时，日志会写明原因。

## 可选的到达记录

代理还会在 `plugins/YinwuBridge/arrivals/<UUID>.txt` 写入到达时间，单位为毫秒。若代理与大厅能读写同一目录，可将大厅的 `arrivals-dir` 指向它，供消息延迟时补查。没有共享目录时留空即可。

**此目录专供插件使用。** 代理启动时会清除里面的 `*.txt`，大厅处理玩家到达或退出时也会清理对应记录。

## 构建

用 JDK 25 运行 `mvn clean package`，产物为 `target/yinwu-bridge-1.0.7.jar`。编译使用 Velocity API 4.2.0，由代理提供运行时依赖。
