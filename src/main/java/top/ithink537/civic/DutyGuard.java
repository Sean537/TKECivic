package top.ithink537.civic;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.event.extent.EditSessionEvent;
import com.sk89q.worldedit.event.platform.BlockInteractEvent;
import com.sk89q.worldedit.event.platform.CommandEvent;
import com.sk89q.worldedit.event.platform.PlayerInputEvent;
import com.sk89q.worldedit.extent.NullExtent;
import com.sk89q.worldedit.util.HandSide;
import com.sk89q.worldedit.util.eventbus.EventHandler.Priority;
import com.sk89q.worldedit.util.eventbus.Subscribe;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

/** Player-only restrictions. Never grant permission, even while a moderator is present. */
public final class DutyGuard implements Listener {
    static final String MESSAGE = "当前没有已登录的官吏或腐竹在线，暂停 /fill、/setblock 和创世神。普通手动建造不受影响。";
    private final Civic plugin;
    private final WorldEdit we = WorldEdit.getInstance();
    private volatile boolean active;

    DutyGuard(Civic plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this,plugin);
        we.getEventBus().register(this);
        // Off-thread WorldEdit hooks must not query Bukkit or AuthMe asynchronously.
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 1L, 5L);
    }
    void close() {
        we.getEventBus().unregister(this);
        active = false;
    }
    private boolean refresh() {
        if (!plugin.isEnabled()) return active = false;
        for (var p : Bukkit.getOnlinePlayers()) {
            boolean officer = plugin.officer(p);
            if (EditPolicy.onDuty(p.isOnline() && p.isConnected(), officer && plugin.logged(p), officer))
                return active = true;
        }
        return active = false;
    }
    boolean available() { return Bukkit.isPrimaryThread() ? refresh() : active; }

    static boolean worldEditCommand(String label) {
        var command = Bukkit.getCommandMap().getCommand(label);
        return command instanceof PluginIdentifiableCommand owned
                && owned.getPlugin().getName().equalsIgnoreCase("WorldEdit");
    }
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
    public void command(PlayerCommandPreprocessEvent e) {
        if (EditPolicy.restricted(e.getMessage(), DutyGuard::worldEditCommand) && !available()) {
            e.setCancelled(true);
            e.getPlayer().sendMessage("§c"+MESSAGE);
        }
    }
    // Also check the final command after any plugin that rewrites command labels.
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void afterRewrite(PlayerCommandPreprocessEvent e) { command(e); }

    @Subscribe(priority=Priority.VERY_EARLY)
    public void onWorldEditCommand(CommandEvent e) {
        if (e.getActor().isPlayer() && !available()) {
            e.setCancelled(true);
            e.getActor().printError(MESSAGE);
        }
    }
    @Subscribe(priority=Priority.VERY_EARLY)
    public void onBlock(BlockInteractEvent e) {
        if (e.getCause() instanceof Player p && blockedTool(p)) e.setCancelled(true);
    }
    @Subscribe(priority=Priority.VERY_EARLY)
    public void onInput(PlayerInputEvent e) {
        if (blockedTool(e.getPlayer())) e.setCancelled(true);
    }
    private boolean blockedTool(Player p) {
        var type = p.getItemInHand(HandSide.MAIN_HAND).getType();
        if (type == null || type.id().equals("minecraft:air")) return false;
        var session = we.getSessionManager().get(p);
        var tool = session.getTool(type);
        var cfg = we.getConfiguration();
        boolean wand = type.id().equals(cfg.wandItem) && p.hasPermission("worldedit.wand");
        boolean nav = type.id().equals(cfg.navigationWand) && (p.hasPermission("worldedit.navigation.jumpto.tool")
                || p.hasPermission("worldedit.navigation.thru.tool"));
        boolean superPick = session.hasSuperPickAxe() && p.isHoldingPickAxe();
        if (!wand && !nav && !superPick && (tool == null || !tool.canUse(p))) return false;
        if (available()) return false;
        p.printError(MESSAGE);
        return true;
    }
    @Subscribe(priority=Priority.VERY_LATE)
    public void onEdit(EditSessionEvent e) {
        if (e.getStage()==EditSession.Stage.BEFORE_CHANGE && e.getActor()!=null
                && e.getActor().isPlayer() && !available()) e.setExtent(new NullExtent());
    }
}
