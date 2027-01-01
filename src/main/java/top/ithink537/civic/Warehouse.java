package top.ithink537.civic;

import java.util.*;
import net.milkbowl.vault.economy.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;

public final class Warehouse extends CivicModule {
    private final Map<UUID,Quote> quotes=new HashMap<>();
    private final Set<String> officials=Set.of("admin","serverowner");
    private final Set<String> citizens=Set.of("wei","shu","wu","admin","serverowner");

    private NamespacedKey mark;
    private boolean busy, halted;

    Warehouse(Civic plugin) {
        super(plugin, "TKEWarehouse", "warehouse.yml");
        loadPrices();
        // PersistentDataContainer tags on existing treasury chests must not change.
        mark=Objects.requireNonNull(NamespacedKey.fromString("tkewarehouse:storage"));
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }
    private boolean allowed(Player p,Set<String> groups){
        return plugin.logged(p) && plugin.member(p,groups);
    }
    private String tag(Chest c){return c.getPersistentDataContainer().get(mark,PersistentDataType.STRING);}
    private boolean marked(Block b){return b.getType()==Material.CHEST && b.getState() instanceof Chest c && tag(c)!=null;}
    private boolean locked(Inventory inv){
        var holder=inv.getHolder();
        if(holder instanceof Chest c)return tag(c)!=null;
        if(holder instanceof DoubleChest d)return (d.getLeftSide() instanceof Chest l && tag(l)!=null)
            || (d.getRightSide() instanceof Chest r && tag(r)!=null);
        return false;
    }
    @EventHandler public void open(InventoryOpenEvent e){
        if(e.getInventory().getType()==InventoryType.CHEST && locked(e.getInventory())
            && (!(e.getPlayer() instanceof Player p)||!allowed(p,officials)))e.setCancelled(true);
    }
    @EventHandler(ignoreCancelled=true) public void hopper(InventoryMoveItemEvent e){
        if(locked(e.getSource())||locked(e.getDestination()))e.setCancelled(true);
    }
    @EventHandler public void broken(BlockBreakEvent e){
        if(marked(e.getBlock())){ e.setCancelled(true); e.getPlayer().sendMessage("§c国库箱须先解绑。"); }
    }
    @EventHandler public void place(BlockPlaceEvent e){
        Block b=e.getBlockPlaced();
        if(b.getType()==Material.CHEST)for(BlockFace f:List.of(BlockFace.NORTH,BlockFace.SOUTH,BlockFace.EAST,BlockFace.WEST))
            if(marked(b.getRelative(f)))e.setCancelled(true);
    }
    @EventHandler public void explosion(EntityExplodeEvent e){e.blockList().removeIf(this::marked);}
    @EventHandler public void blast(BlockExplodeEvent e){e.blockList().removeIf(this::marked);}
    @EventHandler public void quit(PlayerQuitEvent e){quotes.remove(e.getPlayer().getUniqueId());}

    private boolean say(Player p,String s){p.sendMessage("§6[国库] §f"+s);return true;}
    private int number(String val){try{return Integer.parseInt(val);}catch(NumberFormatException ex){return -1;}}
    private final Map<String,Integer> rates=new LinkedHashMap<>();
    private final Map<String,String> names=new HashMap<>();
    private void loadPrices(){
        try(var in=new java.io.BufferedReader(new java.io.InputStreamReader(plugin.getResource("prices.tsv"),java.nio.charset.StandardCharsets.UTF_8))){
            String row;
            while((row=in.readLine())!=null){
                var r=row.split("\t");names.put(r[0],r[1]);
                if(Integer.parseInt(r[2])>0)rates.put(r[0],Integer.parseInt(r[2]));
            }
        }catch(Exception ex){throw new IllegalStateException(ex);}
        getLogger().info("Loaded "+rates.size()+" procurement prices");
    }
    private String money(long c){return java.math.BigDecimal.valueOf(c,2).stripTrailingZeros().toPlainString();}
    private int price(String key){
        if(!rates.containsKey(key))return 0;
        return getConfig().getInt("overrides."+key,rates.get(key));
    }
    private Set<String> boxes(){
        var gs=getConfig().getConfigurationSection("goods");
        return gs==null?Set.of():gs.getKeys(false);
    }
    private String path(String key){return "goods."+key+".";}
    private String id(String key){return getConfig().getString(path(key)+"id","");}
    private boolean single(Chest c){return c.getType()==Material.CHEST && c.getInventory().getSize()==27;}
    private Chest chest(String key){
        String base=path(key);
        if(id(key).isEmpty())return null;
        World world=Bukkit.getWorld(getConfig().getString(base+"world",""));
        if(world==null)return null;
        int x=getConfig().getInt(base+"x"),z=getConfig().getInt(base+"z");
        if(!world.isChunkGenerated(x>>4,z>>4))return null;
        Block b=world.getBlockAt(x,getConfig().getInt(base+"y"),z);
        if(b.getState() instanceof Chest c && single(c) && id(key).equals(tag(c)))return c;
        return null;
    }
    private boolean manage(Player p,String[] a){
        if(a.length==1 && a[0].equals("list")){
            say(p,"已绑定 "+boxes().size()+" 个箱子。");
            for(String k:boxes()){
                String b=path(k);
                say(p,k+" "+getConfig().getString(b+"world")+" "+getConfig().getInt(b+"x")+" "+getConfig().getInt(b+"y")+" "+getConfig().getInt(b+"z"));
            }
            return true;
        }
        String key=p.getInventory().getItemInMainHand().getType().name();
        if(a.length>0 && a[0].equals("price") && (a.length==2||a.length==3)){
            if(a.length==3)key=a[1].toUpperCase(Locale.ROOT);
            if(!rates.containsKey(key))return say(p,"不在收购目录。");
            String v=a[a.length-1];
            if(!v.matches("[0-9]{1,6}([.][0-9]{1,2})?"))return say(p,"请输入非负单价，最多两位小数。");
            int cents=new java.math.BigDecimal(v).movePointRight(2).intValueExact();
            if(cents>10000000)return say(p,"单价不能超过 100000。");
            getConfig().set("overrides."+key,cents);
            getLogger().info("PRICE "+p.getUniqueId()+" "+key+" "+money(cents));
            saveConfig();quotes.clear();
            return say(p,names.get(key)+" "+(cents==0?"已停收":money(cents)+" 铜钱/个"));
        }
        if(a.length<1||a.length>2||!(a[0].equals("bind")||a[0].equals("unbind")))
            return say(p,"/treasury bind [材料 ID]、unbind、list、price [材料 ID] 单价。空手或不指定 ID 绑定共用箱。");
        Block target=p.getTargetBlockExact(5);
        if(target==null||!(target.getState() instanceof Chest c)||!single(c)||!c.getBlockInventory().isEmpty()||!c.getBlockInventory().getViewers().isEmpty())
            return say(p,"请对准五格内未打开的空普通单箱。");
        if(a[0].equals("bind")){
            if(tag(c)!=null)return say(p,"此箱已绑定。");
            if(a.length==1){int i=1;while(boxes().contains("shared_"+i))i++;key="shared_"+i;}
            else{key=a[1].toUpperCase(Locale.ROOT);if(!rates.containsKey(key)||boxes().contains(key))return say(p,"材料无效或已有专箱。");}
            String b=path(key),token=UUID.randomUUID().toString();
            c.getPersistentDataContainer().set(mark,PersistentDataType.STRING,token);
            if(!c.update(false,false))return say(p,"绑定失败。");
            getConfig().set(b+"id",token);getConfig().set(b+"world",target.getWorld().getName());
            getConfig().set(b+"x",target.getX());getConfig().set(b+"y",target.getY());getConfig().set(b+"z",target.getZ());
        }else{
            key=boxes().stream().filter(k->id(k).equals(tag(c))).findFirst().orElse(null);
            if(key==null)return say(p,"该箱未绑定。");
            c.getPersistentDataContainer().remove(mark);
            if(!c.update(false,false))return say(p,"解绑失败。");
            getConfig().set("goods."+key,null);
        }
        saveConfig();quotes.clear();
        getLogger().info("ADMIN "+p.getUniqueId()+" "+a[0]+" "+key);
        return say(p,key+(a[0].equals("bind")?" 已绑定。":" 已解绑。"));
    }
    private static final class Screen implements InventoryHolder {
        Inventory inv; Quote quote;
        public Inventory getInventory(){return inv;}
    }
    private void icon(Inventory inv,int slot,Material mat,String text){
        ItemStack i=new ItemStack(mat);var meta=i.getItemMeta();meta.setDisplayName(text);i.setItemMeta(meta);inv.setItem(slot,i);
    }
    private void screen(Player p,ItemStack hand,Quote q){
        Screen h=new Screen();h.quote=q;
        Inventory inv=h.inv=Bukkit.createInventory(h,27,q==null?"国库 · 选择上缴数量":"国库 · 核对后确认");
        String name=names.get(hand.getType().name());
        inv.setItem(4,hand.clone());
        if(q==null){
            icon(inv,10,Material.PAPER,"§e上缴 1 个");
            icon(inv,12,Material.BOOK,"§e上缴 "+Math.min(16,hand.getAmount())+" 个");
            icon(inv,14,Material.HAY_BLOCK,"§e上缴主手全部 "+hand.getAmount()+" 个");
            icon(inv,22,Material.GOLD_INGOT,"§6"+name+" 每个 "+money(price(hand.getType().name()))+" 铜钱");
        }else{
            icon(inv,11,Material.LIME_WOOL,"§a确认 · "+name+" × "+q.count()+" = "+money(q.total())+" 铜钱");
            icon(inv,22,Material.PAPER,"§e30 秒有效 · 附魔及特殊属性不加价");
        }
        icon(inv,16,Material.RED_WOOL,"§c取消");
        p.openInventory(inv);
    }
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Screen)e.setCancelled(true);}
    @EventHandler public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Screen h))return;
        e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p)||!e.isLeftClick()||e.isShiftClick())return;
        int slot=e.getRawSlot();
        if(slot!=16 && (h.quote==null ? !(slot==10||slot==12||slot==14):slot!=11))return;
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!p.isOnline()||p.getOpenInventory().getTopInventory().getHolder()!=h)return;
            if(slot==16){quotes.remove(p.getUniqueId());p.closeInventory();return;}
            if(!p.getInventory().getItemInMainHand().equals(h.inv.getItem(4))){p.closeInventory();say(p,"主手有变化，请重新报价。");return;}
            if(h.quote!=null && quotes.get(p.getUniqueId())!=h.quote){p.closeInventory();say(p,"报价已失效。");return;}
            int amount=h.inv.getItem(4).getAmount();
            p.closeInventory();
            trade(p,h.quote!=null?"confirm":""+(slot==10?1:slot==12?Math.min(16,amount):amount),true);
        });
    }
    public boolean onCommand(CommandSender sender,Command cmd,String label,String[] a){
        if(!(sender instanceof Player p))return true;
        if(cmd.getName().equals("treasury")){
            if(!allowed(p,officials)||busy||halted)return say(p,"只有已登录的官吏和腐竹可以管理正常运行的国库。");
            return manage(p,a);
        }
        if(a.length>1)return say(p,"/supply [数量|menu|confirm|材料 ID]");
        return trade(p,a.length==0?"":a[0],false);
    }
    private boolean trade(Player p,String op,boolean gui){
        if(busy||halted)return say(p,"交易暂停，请联系官吏核账。");
        if(!allowed(p,citizens))return say(p,"请先登录并选国。");
        UUID who=p.getUniqueId();
        ItemStack hand=p.getInventory().getItemInMainHand().clone();
        String key=hand.getType().name();
        if(op.isEmpty() || names.containsKey(op.toUpperCase(Locale.ROOT))&&!op.equalsIgnoreCase("menu")){
            if(!op.isEmpty())key=op.toUpperCase(Locale.ROOT);
            say(p,"手持物品输入 /supply menu 或 /supply 数量，也可以 /supply WHEAT 查价。");
            if(boxes().isEmpty())say(p,"尚未绑箱，暂不收货。");
            return say(p,names.getOrDefault(key,"空手")+" · "+(price(key)>0?money(price(key))+" 铜钱/个":"不收购"));
        }
        Quote q=quotes.remove(who);
        if(p.getGameMode()!=GameMode.SURVIVAL && p.getGameMode()!=GameMode.ADVENTURE)return say(p,"请切换至生存或冒险模式。");
        if(hand.getType().isAir())return say(p,"请先把要上缴的物品拿在主手。");
        int cost=price(key);
        if(cost<=0||cost>10000000)return say(p,"该材料暂不收购。");
        if(boxes().isEmpty())return say(p,"国库尚未绑箱，暂不收货。");
        var meta=hand.getItemMeta();
        if(meta instanceof org.bukkit.inventory.meta.BundleMeta bm && bm.hasItems() ||
           meta instanceof org.bukkit.inventory.meta.BlockStateMeta sm && sm.hasBlockState() && sm.getBlockState() instanceof InventoryHolder ih && !ih.getInventory().isEmpty())
            return say(p,"请先清空容器。");
        if(meta instanceof org.bukkit.inventory.meta.Damageable d && d.hasDamage())return say(p,"请先修复耐久。");
        if(op.equals("menu")){screen(p,hand,null);return true;}
        if(!op.equals("confirm")){
            int n=number(op);
            if(n<1||n>hand.getAmount())return say(p,"请输入主手现有数量以内的正整数。");
            q=new Quote(key,n,cost,hand.clone(),System.currentTimeMillis()+30000);
            quotes.put(who,q);
            if(gui)screen(p,hand,q);
            return say(p,names.get(key)+" × "+n+"，单价 "+money(cost)+"，共 §e"+money(q.total())+" 铜钱§f。特殊属性不加价。30 秒内"+(gui?"点击绿色确认。":"输入 /supply confirm。"));
        }
        if(q==null||!q.valid(hand,cost,System.currentTimeMillis()))return say(p,"报价已失效，请重新询价。");
        busy=true;
        try{return settle(p,q,hand);}finally{busy=false;}
    }
    private Inventory storage(Quote q,ItemStack hand){
        var keys=new ArrayList<String>();keys.add(q.material());
        for(String k:boxes())if(k.startsWith("shared_"))keys.add(k);
        for(String k:keys){
            Chest c=chest(k);if(c==null)continue;
            Inventory box=c.getBlockInventory();
            if(!box.getViewers().isEmpty())continue;
            int room=0;
            for(ItemStack s:box.getStorageContents()){
                if(s==null||s.getType().isAir())room+=hand.getMaxStackSize();
                else if(s.isSimilar(hand))room+=hand.getMaxStackSize()-s.getAmount();
                if(room>=q.count())return box;
            }
        }
        return null;
    }
    private boolean settle(Player p,Quote q,ItemStack hand){
        Economy eco=Bukkit.getServicesManager().load(Economy.class);
        if(eco==null||!eco.isEnabled())return say(p,"经济服务不可用，未收货。");
        Inventory box=storage(q,hand);
        if(box==null)return say(p,"国库已满、整理中或未就绪，未扣货。");
        if(!hand.equals(p.getInventory().getItemInMainHand()))return say(p,"主手变化，请重试。");
        ItemStack[] backup=box.getStorageContents();
        for(int i=0;i<backup.length;i++)if(backup[i]!=null)backup[i]=backup[i].clone();
        String log=UUID.randomUUID()+" "+p.getUniqueId()+" "+q.material()+" x"+q.count()+" total="+money(q.total());
        ItemStack sale=hand.clone();sale.setAmount(q.count());
        ItemStack rest=hand.clone();rest.setAmount(hand.getAmount()-q.count());
        getLogger().info("BEGIN "+log);
        if(!box.addItem(sale).isEmpty()){
            box.setStorageContents(backup);
            getLogger().warning("REJECT "+log);
            return say(p,"入库失败，未收货。");
        }
        p.getInventory().setItemInMainHand(rest.getAmount()==0?null:rest);
        try{
            EconomyResponse r=eco.depositPlayer(p,q.total()/100.0);
            if(!r.transactionSuccess()){
                box.setStorageContents(backup);
                p.getInventory().setItemInMainHand(hand);
                getLogger().warning("ROLLBACK "+log+" "+r.errorMessage);
                return say(p,"付款失败，已退还物资。");
            }
        }catch(RuntimeException ex){
            halted=true;
            getLogger().log(java.util.logging.Level.SEVERE,"CHECK "+log,ex);
            return say(p,"入库后付款状态未知，已暂停交易。请联系管理员核账。");
        }
        getLogger().info("PAID "+log);
        return say(p,"已入库 "+q.material()+" × "+q.count()+"，获得 §e"+money(q.total())+" 铜钱。");
    }
}
