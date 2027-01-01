package top.ithink537.civic;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.lang.reflect.Method;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.entity.Player;
import org.bukkit.command.*;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import net.luckperms.api.LuckPerms;
import com.bekvon.bukkit.residence.Residence;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;

public final class Civic extends JavaPlugin implements Listener {
    private final Map<UUID,Set<String>> previous=new HashMap<>();
    private final Map<UUID,Location> positions=new HashMap<>();
    private final Set<String> groups=Set.of("wei","shu","wu","serverowner","admin");
    LuckPerms lp;
    private DutyGuard guard;
    private GameMenu menus;
    boolean ready(Player p){return logged(p)&&member(p,groups);}
    private Method instance,auth;
    private int last=-1;
    @Override public void onEnable(){
        for (String legacy : List.of("TKEGate","TKEWarehouse")) {
            if (Bukkit.getPluginManager().getPlugin(legacy) != null)
                throw new IllegalStateException("Remove the old " + legacy + " JAR before starting TKECivic 2.");
        }
        saveDefaultConfig();
        lp=Objects.requireNonNull(Bukkit.getServicesManager().load(LuckPerms.class));
        try{
            Class<?> api=Class.forName("fr.xephi.authme.api.v3.AuthMeApi",true,Bukkit.getPluginManager().getPlugin("AuthMe").getClass().getClassLoader());
            instance=api.getMethod("getInstance");auth=api.getMethod("isAuthenticated",Player.class);
        }catch(Exception e){throw new IllegalStateException(e);}
        var gate = new TKEGate(this);
        var warehouse = new Warehouse(this);
        for (String name : List.of("tkesethall", "tkejoin"))
            Objects.requireNonNull(getCommand(name)).setExecutor(gate);
        for (String name : List.of("treasury", "supply"))
            Objects.requireNonNull(getCommand(name)).setExecutor(warehouse);
        guard = new DutyGuard(this);
        Bukkit.getPluginManager().registerEvents(this,this);
        if(Bukkit.getPluginManager().isPluginEnabled("ChestShop"))Bukkit.getPluginManager().registerEvents(new ShopFees(),this);
        Bukkit.getScheduler().runTaskTimer(this,()->{for(Player p:Bukkit.getOnlinePlayers())welcome(p);},20L,10L);
        menus=new GameMenu(this);
        Bukkit.getPluginManager().registerEvents(menus,this);
        scheduleTip();
    }
    @Override public void onDisable() {
        if (guard != null) guard.close();
    }
    boolean logged(Player p){
        try{var api=instance.invoke(null);return api!=null&&Boolean.TRUE.equals(auth.invoke(api,p));}catch(Exception ex){return false;}
    }
    boolean member(Player p,Set<String> names){
        var u=lp.getUserManager().getUser(p.getUniqueId());
        return u!=null&&u.getInheritedGroups(u.getQueryOptions()).stream().anyMatch(g->names.contains(g.getName()));
    }
    private static final Set<String> OFFICERS = Set.of("admin","serverowner");
    boolean officer(Player p){return member(p,OFFICERS);}
    private void scheduleTip(){
        int min=Math.clamp(getConfig().getInt("tips-min-minutes",8),1,1440);
        int max=Math.clamp(getConfig().getInt("tips-max-minutes",18),min,1440);
        Bukkit.getScheduler().runTaskLater(this,()->{
            List<String> tips=getConfig().getStringList("tips");
            if(!tips.isEmpty()){
                int n=ThreadLocalRandom.current().nextInt(tips.size());
                if(n==last)n=(n+1)%tips.size();
                last=n;
                for(Player p:Bukkit.getOnlinePlayers())if(logged(p)&&member(p,groups))p.sendMessage("§6§l你知道吗？ §f"+tips.get(n));
            }
            scheduleTip();
        },1200L*ThreadLocalRandom.current().nextInt(min,max+1));
    }
    private void welcome(Player p){
        UUID id=p.getUniqueId();
        if(!logged(p)){positions.remove(id);previous.remove(id);return;}
        Location at=p.getLocation().toBlockLocation();
        Location old=positions.put(id,at);
        if(old!=null&&old.getWorld()==at.getWorld()&&old.distanceSquared(at)==0)return;
        Map<String,String> here=new LinkedHashMap<>();
        var res=Residence.getInstance().getResidenceManager().getByLoc(at);
        if(res!=null)here.put("res:"+res.getName(),res.getName());
        var wg=WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
        for(var r:wg.getApplicableRegions(BukkitAdapter.adapt(at))){
            String name=r.getId();
            if(name.equalsIgnoreCase("__global__")||r.getFlag(Flags.GREET_MESSAGE)!=null)continue;
            here.put("wg:"+name,getConfig().getString("region-names."+name,name));
        }
        Set<String> was=previous.put(id,Set.copyOf(here.keySet()));
        Set<String> fresh=new LinkedHashSet<>();
        here.forEach((k,v)->{if(was==null||old==null||old.getWorld()!=at.getWorld()||!was.contains(k))fresh.add(v);});
        if(!fresh.isEmpty())p.sendMessage("§6欢迎来到§e"+String.join(" · ",fresh));
    }
    @EventHandler public void quit(PlayerQuitEvent e){var id=e.getPlayer().getUniqueId();previous.remove(id);positions.remove(id);}
    private boolean say(Player p,String message){p.sendMessage("§6[三国] §f"+message);return true;}
    private boolean safe(Location l){
        Block b=l.getBlock();
        return b.isPassable()&&b.getRelative(BlockFace.UP).isPassable()&&!b.isLiquid()&&!b.getRelative(BlockFace.UP).isLiquid()
            &&b.getRelative(BlockFace.DOWN).getType().isSolid()&&l.getWorld().getWorldBorder().isInside(l);
    }
    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!(sender instanceof Player p))return true;
        if (Set.of("buildset","buildreplace").contains(command.getName()) && !guard.available())
            return say(p, DutyGuard.MESSAGE);
        if(!logged(p))return say(p,"请先登录。");
        String k=command.getName();
        if(k.equals("guide")){
            p.sendMessage("§6§l三国时代 · 游戏帮助",
            "§e/nation §f选国　§e/menu §f菜单　§e/menuitem §f领取菜单书　§e/capital §f主城",
            "§e/resource §f资源世界传送点",
            "§e/balance §f余额　§e/pay 玩家 金额 §f转账",
            "§e/supply menu §f上缴国库　§e/supply WHEAT §f查价",
            "§e/res select 4 3 4 §f选区，§e/res select size §f核对",
            "§e/res create 名称 §f建领地，每格 1 铜钱，公民上限 5 块。",
            "§e/tp 玩家 §f传送　§e/tpa 玩家 §f请求传送",
            "§e//pos1 //pos2 §f选区，§e//set stone §f或 §e//replace stone glass",
            "§f官吏或腐竹登录在线时可用创世神，每次最多 300 格，消耗背包材料，旧方块不返还。",
            "§fQuickShop 开店 1000、改价 100 铜钱，税率 0.1%。");
            return true;
        }
        if(!member(p,groups))return say(p,"请先用 /nation 选国。");
        if(k.equals("menuitem")||k.equals("menu")&&args.length==1&&args[0].equalsIgnoreCase("item")){menus.give(p,true);return true;}
        if(k.equals("menu")){menus.open(p,false);return true;}
        if(k.equals("resource"))return resources(p,args);
        if(k.equals("publicarea"))return protect(p,args);
        if(k.equals("setcapital")){
            if(!officer(p))return say(p,"仅腐竹或官吏可设主城。");
            Location l=p.getLocation();
            if(!safe(l))return say(p,"请站在安全地面并留出头顶空间。");
            getConfig().set("capital",l);saveConfig();
            return say(p,"已保存主城位置与朝向。用 /capital 返回。");
        }
        if(k.equals("capital")){
            Location l=getConfig().getLocation("capital");
            if(l==null||!l.isWorldLoaded())return say(p,"主城尚未设置或世界未加载。");
            if(!safe(l))return say(p,"主城落脚点被占用，请联系官吏。");
            return say(p,p.teleport(l)?"已传送至主城。":"传送被取消。");
        }
        return build(p,k.equals("buildreplace"),args);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void route(PlayerCommandPreprocessEvent e){
        String[] a=e.getMessage().trim().split("\\s+");
        boolean replace=a[0].equalsIgnoreCase("//replace");
        if(!replace&&!a[0].equalsIgnoreCase("//set"))return;
        Player p=e.getPlayer();
        if (!guard.available()) { e.setCancelled(true); say(p,DutyGuard.MESSAGE); return; }
        if(officer(p))return;
        e.setCancelled(true);
        if(logged(p)&&member(p,groups))build(p,replace,Arrays.copyOfRange(a,1,a.length));
        else say(p,"请先登录并选国。");
    }
    private boolean basic(Material m){
        return m!=null&&(m.isAir()||m.isBlock()&&m.isItem()&&m.isSolid()&&m.isOccluding()&&!m.hasGravity()&&m.getHardness()>=0
            &&!m.name().matches(".*(TNT|PISTON|SPAWNER|COMMAND_BLOCK|STRUCTURE_BLOCK|JIGSAW|BARRIER|TRIAL_SPAWNER|VAULT|BEDROCK|INFESTED|PORTAL|TEST_BLOCK|REINFORCED_DEEPSLATE|SCULK|FROGLIGHT_EGG).*")
            ||m==Material.GLASS||m.name().endsWith("_STAINED_GLASS"));
    }
    private boolean build(Player p,boolean replace,String[] args){
        if(args.length!=(replace?2:1))return say(p,"用法：//set stone 或 //replace stone glass");
        Material from=replace?Material.matchMaterial(args[0]):null,to=Material.matchMaterial(args[args.length-1]);
        if(!basic(to)||replace&&!basic(from))return say(p,"请选择普通实心建筑方块、玻璃或 air。");
        if(to.isAir())to=Material.AIR;
        try{
            var actor=BukkitAdapter.adapt(p);
            var w=BukkitAdapter.adapt(p.getWorld());
            var region=WorldEdit.getInstance().getSessionManager().get(actor).getSelection(w);
            if(!(region instanceof CuboidRegion)||region.getVolume()<1||region.getVolume()>32768)
                return say(p,"请使用体积不超过 32768 格的长方体选区。");
            var points=new Plan();
            var query=WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
            var who=WorldGuardPlugin.inst().wrapPlayer(p);
            for(BlockVector3 v:region){
                if(!p.getWorld().isChunkLoaded(v.x()>>4,v.z()>>4))return say(p,"选区太远，请靠近后重试。");
                Block b=p.getWorld().getBlockAt(v.x(),v.y(),v.z());
                if((replace&&b.getType()!=from)||b.getType()==to)continue;
                if(!points.add(v))return say(p,"超过 300 格，整次取消，未修改方块。");
                if(!basic(b.getType())||b.getState() instanceof TileState)return say(p,"选区含容器或特殊方块，已取消。");
                var res=Residence.getInstance().getResidenceManager().getByLoc(b.getLocation());
                boolean remove=!b.getType().isAir(),place=!to.isAir();
                var loc=BukkitAdapter.adapt(b.getLocation());
                if(!p.getWorld().getWorldBorder().isInside(b.getLocation())||!authorized(res,p,remove,place)
                    ||(remove&&!query.testBuild(loc,who,Flags.BLOCK_BREAK))||(place&&!query.testBuild(loc,who,Flags.BLOCK_PLACE)))
                    return say(p,"选区含无权修改的领地、公共保护区或越界方块，整次取消。");

            }
            if(points.isEmpty())return say(p,"没有需要更改的方块。");
            ItemStack sample=to.isAir()?null:new ItemStack(to);
            var inventory=p.getInventory();
            var slots=inventory.getStorageContents();
            int have=0;
            if(sample!=null)for(ItemStack i:slots)if(i!=null&&i.isSimilar(sample))have+=i.getAmount();
            if(sample!=null&&have<points.size())return say(p,"需自备 "+points.size()+" 个普通 "+to.name()+"，现有 "+have+"。");
            var state=BukkitAdapter.adapt(to.createBlockData());

            try(var edit=WorldEdit.getInstance().newEditSessionBuilder().actor(actor).world(w).maxBlocks(300).build()){
                points.apply(edit,state);
            }finally{
                if(sample!=null&&points.changed>0){
                    int left=points.changed;
                    for(int n=0;n<slots.length&&left>0;n++){
                        var item=slots[n];if(item==null||!item.isSimilar(sample))continue;
                        int pay=Math.min(item.getAmount(),left);
                        item.setAmount(item.getAmount()-pay);left-=pay;
                        inventory.setItem(n,item.getAmount()==0?null:item);
                    }
                }
            }
            return say(p,"已修改 "+points.changed+" 格。");
        }catch(com.sk89q.worldedit.IncompleteRegionException ex){return say(p,"请先用 //pos1 和 //pos2 选区。");}
        catch(Exception ex){getLogger().warning("Edit "+p.getUniqueId()+" "+ex);return say(p,"编辑中断，请检查选区并联系管理员。");}
    }
    List<String> points(){
        var sec=getConfig().getConfigurationSection("resource-points");
        return sec==null?List.of():new ArrayList<>(sec.getKeys(false));
    }
    private World resourceWorld(){return Bukkit.getWorld(getConfig().getString("resource-world","resource"));}
    private boolean validName(String n){return n.matches("[a-zA-Z0-9_一-龥-]{1,18}")&&!Set.of("list","add","remove","rename","move","help","menu").contains(n.toLowerCase(Locale.ROOT));}
    private boolean landing(Location l){
        if(!safe(l))return false;
        var b=l.getBlock();
        return b.isEmpty()&&b.getRelative(BlockFace.UP).isEmpty()&&
            b.getRelative(BlockFace.DOWN).getType().isOccluding()&&
            !Set.of(Material.MAGMA_BLOCK,Material.CACTUS,Material.CAMPFIRE,Material.SOUL_CAMPFIRE).contains(b.getRelative(BlockFace.DOWN).getType());
    }
    Location destination(String name){
        World w=resourceWorld();String path="resource-points."+name;
        if(w==null||!points().contains(name))return null;
        var data=getConfig().getDoubleList(path);
        if(data.size()!=5)return null;
        return new Location(w,data.get(0),data.get(1),data.get(2),data.get(3).floatValue(),data.get(4).floatValue());
    }
    boolean travel(Player p,String name){
        Location l=destination(name);
        if(l==null)return say(p,"找不到该落点或资源世界未加载。请查看 /resource list。");
        if(!landing(l))return say(p,"落点已被占用或地面改变，请联系官吏迁移。");
        return say(p,p.teleport(l)?"已抵达资源世界 · "+name:"传送被取消，请检查区域权限。");
    }
    private boolean resources(Player p,String[] a){
        if(a.length==0||a[0].equals("menu")){menus.open(p,true);return true;}
        if(a[0].equals("list"))return say(p,"资源世界 · "+String.join("、",points()));
        if(a.length==1&&!a[0].equals("help"))return travel(p,a[0]);
        if(!officer(p))return say(p,"/resource 或 /resource 传送点名");
        if(a.length<2||!validName(a[1]))return say(p,"/resource add 名称、move 名称、rename 旧名 新名、remove 名称 confirm。名称用 1 到 18 个汉字、字母、数字、下划线或短横线。");
        String path="resource-points."+a[1];
        boolean exists=points().contains(a[1]);
        if(a.length==2&&(a[0].equals("add")||a[0].equals("move"))){
            if(exists!=a[0].equals("move"))return say(p,exists?"已有同名点，请用 move。":"点不存在，请用 add。");
            if(p.getWorld()!=resourceWorld())return say(p,"请先到资源世界再设置。");
            Location l=p.getLocation();
            l.setX(l.getBlockX()+0.5);l.setZ(l.getBlockZ()+0.5);
            if(!landing(l))return say(p,"请在完整实心方块上站好，脚部和头部需为空气。");
            getConfig().set(path,List.of(l.getX(),l.getY(),l.getZ(),(double)l.getYaw(),(double)l.getPitch()));
        }else if(a.length==3&&exists&&a[0].equals("rename")&&validName(a[2])&&!points().contains(a[2])){
            getConfig().set("resource-points."+a[2],getConfig().getDoubleList(path));getConfig().set(path,null);
        }else if(a.length==3&&exists&&a[0].equals("remove")&&a[2].equals("confirm"))getConfig().set(path,null);
        else return say(p,"请核对名称、是否重名和参数。输入 /resource help 查看用法。");
        saveConfig();getLogger().info(p.getUniqueId()+" resource "+String.join(" ",a));
        return say(p,"传送点已保存。/resource list 查看。");
    }
    private boolean protect(Player p,String[] args){
        if(!officer(p))return say(p,"仅官吏或腐竹可划定公共区域。");
        if(args.length!=1||!args[0].matches("[a-z][a-z0-9_]{0,35}"))return say(p,"先用木斧选择长方体，再输入 /publicarea town_hall");
        var w=BukkitAdapter.adapt(p.getWorld());
        var manager=WorldGuard.getInstance().getPlatform().getRegionContainer().get(w);
        if(manager==null||manager.hasRegion(args[0]))return say(p,"区域系统不可用或名称已存在。");
        try{
            var sel=WorldEdit.getInstance().getSessionManager().get(BukkitAdapter.adapt(p)).getSelection(w);
            if(!(sel instanceof CuboidRegion))return say(p,"请先使用 //sel cuboid 选择长方体。");
            var region=new com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion(args[0],sel.getMinimumPoint(),sel.getMaximumPoint());
            protectFlags(region);
            for(var other:manager.getApplicableRegions(region)){
                if(!other.getId().equals("__global__"))return say(p,"与现有区域 "+other.getId()+" 重叠。请检查边界。");
            }
            manager.addRegion(region);
            try{manager.saveChanges();}catch(Exception ex){manager.removeRegion(args[0]);throw ex;}
            getLogger().info(p.getUniqueId()+" publicarea "+args[0]+" "+w.getName()+" "+sel);
            return say(p,"公共区域已保护："+args[0]+"，请用普通账号检查边界。");
        }catch(com.sk89q.worldedit.IncompleteRegionException ex){return say(p,"请在同一世界选好两角。");}
        catch(Exception ex){getLogger().warning(ex.toString());return say(p,"保护区未能保存，请检查日志。");}
    }
    public static void protectFlags(com.sk89q.worldguard.protection.regions.ProtectedRegion region){
        region.getMembers().addGroup("admin");region.getMembers().addGroup("serverowner");
        for(var f:List.of(Flags.BLOCK_BREAK,Flags.BLOCK_PLACE)){
            region.setFlag(f,com.sk89q.worldguard.protection.flags.StateFlag.State.DENY);
            region.setFlag(f.getRegionGroupFlag(),com.sk89q.worldguard.protection.flags.RegionGroup.NON_MEMBERS);
        }
    }
    public static boolean authorized(com.bekvon.bukkit.residence.protection.ClaimedResidence res,Player p,boolean remove,boolean place){
        if(res==null)return true;
        var perms=res.getPermissions();
        var build=perms.playerHas(p,com.bekvon.bukkit.residence.containers.Flags.build,res.isOwner(p.getUniqueId()));
        return (!remove||perms.playerHas(p,com.bekvon.bukkit.residence.containers.Flags.destroy,build))
            &&(!place||perms.playerHas(p,com.bekvon.bukkit.residence.containers.Flags.place,build));
    }

}
