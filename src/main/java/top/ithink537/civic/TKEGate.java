package top.ithink537.civic;

import java.util.*;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.types.InheritanceNode;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.potion.*;
import net.kyori.adventure.text.Component;

public final class TKEGate extends CivicModule {
    private static final Map<String,String> NAMES = Map.of("wei","魏","shu","蜀","wu","吴");
    private final Set<UUID> pending = new HashSet<>(), pinned = new HashSet<>();
    private final Set<String> released = new HashSet<>(NAMES.keySet());

    private volatile Location hall;

    private int pulse;

    TKEGate(Civic plugin) {
        super(plugin, "TKEGate", "gate.yml");
        released.addAll(getConfig().getStringList("released-groups"));
        String world = getConfig().getString("hall.world");
        if (world != null && Bukkit.getWorld(world) != null)
            hall = new Location(Bukkit.getWorld(world), getConfig().getDouble("hall.x"),
                getConfig().getDouble("hall.y"), getConfig().getDouble("hall.z"),
                (float)getConfig().getDouble("hall.yaw"), (float)getConfig().getDouble("hall.pitch"));
        if (hall == null) getLogger().warning("大厅未设置或世界未加载，请在大厅执行 /tkesethall");
        Bukkit.getPluginManager().registerEvents(this,plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            pulse++;
            if (hall != null) for (Player p : Bukkit.getOnlinePlayers()) check(p);
        }, 1L, 10L);
    }

    // Set the initial position when LP has already loaded the player.
    // AuthMe can subsequently override it, so recheck after authentication.
    @EventHandler(priority=EventPriority.HIGHEST)
    public void initial(io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent e) {
        Location spawn = hall;
        UUID id = e.getConnection().getProfile().getId();
        if (spawn == null || id == null) return;
        User u = plugin.lp.getUserManager().getUser(id);
        if (u != null && !free(u)) e.setSpawnLocation(spawn.clone());
    }
    private boolean free(User u) {
        return u != null && u.getInheritedGroups(u.getQueryOptions()).stream()
            .anyMatch(g -> released.contains(g.getName()));
    }
    private boolean near(Location loc) {
        return loc != null && loc.getWorld() == hall.getWorld() && loc.distanceSquared(hall) < 0.0001;
    }
    private void check(Player p) {
        UUID id = p.getUniqueId();
        if (!plugin.logged(p) || (!pending.contains(id) && free(plugin.lp.getUserManager().getUser(id)))) {
            pinned.remove(id);
            return;
        }
        boolean first = pinned.add(id);
        if (!p.isDead()) {
            if (p.isInsideVehicle()) p.leaveVehicle();
            if (!near(p.getLocation())) {
                p.setFallDistance(0);
                if (!p.teleport(hall.clone()) && (first || pulse % 40 == 0))
                    getLogger().warning("大厅传送被取消 " + id);
            }
            if (getConfig().getBoolean("blindness",true))
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS,50,0,false,false,false));
        }
        if (first || pulse % 20 == 0)
            p.sendMessage("§6欢迎来到三国时代！§e输入 §f/nation §e选择国籍，选定后即可行动。");
        if (first || pulse % 2 == 0)
            p.sendActionBar(Component.text("输入 /nation 选择魏、蜀、吴"));
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void move(PlayerMoveEvent e) {
        if (e instanceof PlayerTeleportEvent || !pinned.contains(e.getPlayer().getUniqueId())) return;
        Location to = e.getTo();
        if (to != null && !near(to)) {
            Location dest = hall.clone();
            dest.setYaw(to.getYaw()); dest.setPitch(to.getPitch());
            e.setTo(dest);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void teleport(PlayerTeleportEvent e) {
        if (pinned.contains(e.getPlayer().getUniqueId()) && !near(e.getTo())) e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void respawn(PlayerRespawnEvent e) {
        if (hall != null && plugin.logged(e.getPlayer()) && !free(plugin.lp.getUserManager().getUser(e.getPlayer().getUniqueId())))
            e.setRespawnLocation(hall.clone());
    }
    @EventHandler
    public void quit(PlayerQuitEvent e) { pinned.remove(e.getPlayer().getUniqueId()); }

    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("请在游戏内使用"); return true; }
        if (!plugin.logged(p)) { p.sendMessage("§c请先登录。"); return true; }
        if (cmd.getName().equals("tkesethall")) {
            hall = p.getLocation();
            getConfig().set("hall.world",hall.getWorld().getName());
            getConfig().set("hall.x",hall.getX()); getConfig().set("hall.y",hall.getY());
            getConfig().set("hall.z",hall.getZ()); getConfig().set("hall.yaw",hall.getYaw());
            getConfig().set("hall.pitch",hall.getPitch()); saveConfig();
            p.sendMessage("§a已设置选国大厅位置。"); return true;
        }
        UUID id = p.getUniqueId();
        User u = plugin.lp.getUserManager().getUser(id);
        if (hall == null || u == null) { p.sendMessage("§c大厅或权限数据未就绪，请联系管理员。"); return true; }
        if (pending.contains(id)) { p.sendMessage("§e正在保存，请稍候。"); return true; }
        if (free(u)) { p.sendMessage("§e已有国籍或属于豁免组，无法再次选择。"); return true; }
        if (args.length != 1 || !NAMES.containsKey(args[0])) { p.sendMessage("§e请使用 /nation"); return true; }
        String group = args[0];
        if (plugin.lp.getGroupManager().getGroup(group) == null) {
            p.sendMessage("§c找不到权限组 " + group + "，请联系管理员。"); return true;
        }
        InheritanceNode node = InheritanceNode.builder(group).build();
        if (!u.data().add(node).wasSuccessful()) { p.sendMessage("§c未添加组，请联系管理员检查 LP。"); return true; }
        pending.add(id);
        plugin.lp.getUserManager().saveUser(u).whenComplete((v,error) ->
            Bukkit.getScheduler().runTask(plugin, () -> {
                pending.remove(id);
                Player online = Bukkit.getPlayer(id);
                if (error != null) {
                    u.data().remove(node);
                    getLogger().severe("LP save failed " + id + " " + group + " " + error);
                    if (online != null) online.sendMessage("§c保存失败，请联系管理员核对国籍。");
                    return;
                }
                if (online == null) return;
                User current = plugin.lp.getUserManager().getUser(id);
                if (current != null && current.getInheritedGroups(current.getQueryOptions()).stream()
                        .anyMatch(g -> group.equals(g.getName()))) {
                    pinned.remove(id);
                    online.sendMessage("§a已加入" + NAMES.get(group) + "国！输入 /menu 打开游戏菜单。");
                } else online.sendMessage("§c未能确认组已生效，请联系管理员。");
            }));
        return true;
    }
}
