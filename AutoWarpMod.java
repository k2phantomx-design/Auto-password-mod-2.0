package dox.autowarp;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;

import java.util.List;

public class AutoWarpMod implements ClientModInitializer {

    private static final String SERVER = "Play.lalamc.fun";

    // Commands run in this order, without the leading slash
    private static final List<String> COMMANDS = List.of(
            "login WinnerDox7@pro",
            "server lifesteal",
            "warp afk"
    );

    private static final int FIRST_WAIT = 200;      // 10 s after joining: time for the bot check
    private static final int CMD_DELAY = 100;       // 5 s between commands
    private static final int RECONNECT_DELAY = 200; // 10 s after a kick
    private static final int JOIN_TIMEOUT = 400;    // 20 s to join, else retry

    private boolean started = false;
    private int stage = 0;
    private int cmdTicks = -1;
    private int reconnectTicks = -1;
    private int attemptTicks = -1;
    private int retryTicks = -1;

    @Override
    public void onInitializeClient() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            reconnectTicks = -1;
            if (stage < COMMANDS.size()) {
                cmdTicks = (stage == 0) ? FIRST_WAIT : CMD_DELAY;
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> cmdTicks = -1);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        // Run the commands. The timer only counts while no screen is open,
        // so if a check screen is showing, the mod waits until it is closed.
        if (cmdTicks >= 0 && client.player != null && client.getNetworkHandler() != null
                && client.currentScreen == null) {
            if (--cmdTicks < 0) {
                client.getNetworkHandler().sendChatCommand(COMMANDS.get(stage));
                stage++;
                if (stage < COMMANDS.size()) cmdTicks = CMD_DELAY;
            }
        }

        // Watchdog: if not joined in time, leave the connecting screen and retry
        if (attemptTicks >= 0) {
            if (client.world != null) {
                attemptTicks = -1;
            } else if (++attemptTicks >= JOIN_TIMEOUT) {
                attemptTicks = -1;
                if (client.currentScreen instanceof ConnectScreen) {
                    client.setScreen(new TitleScreen());
                }
                retryTicks = 40;
            }
        }
        if (retryTicks >= 0 && --retryTicks < 0 && client.world == null) {
            connect(client);
            return;
        }

        // First connect on game launch
        if (!started && client.currentScreen instanceof TitleScreen) {
            started = true;
            connect(client);
            return;
        }

        // Reconnect after kick / failed connection
        if (started && client.world == null && client.currentScreen instanceof DisconnectedScreen) {
            if (reconnectTicks < 0) reconnectTicks = RECONNECT_DELAY;
            if (--reconnectTicks < 0) {
                reconnectTicks = -1;
                connect(client);
            }
        }
    }

    private void connect(MinecraftClient client) {
        attemptTicks = 0;
        stage = 0;
        cmdTicks = -1;
        ServerAddress addr = ServerAddress.parse(SERVER);
        ServerInfo info = new ServerInfo("AutoWarp", SERVER, ServerInfo.ServerType.OTHER);
        info.setResourcePackPolicy(ServerInfo.ResourcePackPolicy.ENABLED);
        ConnectScreen.connect(new TitleScreen(), client, addr, info, false, null);
    }
}
