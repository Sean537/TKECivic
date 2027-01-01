package top.ithink537.civic;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;
import com.bekvon.bukkit.residence.Residence;
import com.bekvon.bukkit.residence.protection.ClaimedResidence;
import net.milkbowl.vault.economy.Economy;
import static org.bukkit.Material.*;

final class GameMenu implements Listener {
    final Civic c;
    final NamespacedKey key;
    final Set<UUID> pending=new HashSet<>();
    GameMenu(Civic plugin){
        c=plugin; key=new NamespacedKey(c,"game_menu");
        for(Player p:Bukkit.getOnlinePlayers())pending.add(p.getUniqueId());
        Bukkit.getScheduler().runTaskTimer(c,()->pending.removeIf(id->{
            Player p=Bukkit.getPlayer(id);
            if(p==null)return true;
            if(!c.ready(p))return false;
            give(p,false);return true;
        }),40,40);
    }
    @EventHandler public void join(PlayerJoinEvent e){pending.add(e.getPlayer().getUniqueId());}
    @EventHandler public void leave(PlayerQuitEvent e){pending.remove(e.getPlayer().getUniqueId());}
    @EventHandler public void respawn(PlayerRespawnEvent e){pending.add(e.getPlayer().getUniqueId());}
    boolean book(ItemStack i){
        return i!=null&&i.getType()==WRITTEN_BOOK&&i.getPersistentDataContainer().has(key,PersistentDataType.BYTE);
    }
    ItemStack makeBook(){
        var i=new ItemStack(WRITTEN_BOOK);
        var m=(BookMeta)i.getItemMeta();
        m.setTitle("三国时代");m.setAuthor("三国时代");m.addPage("右键打开游戏菜单，或输入 /menu");
        m.setDisplayName("§6§l三国时代 §8· §e游戏菜单");
        m.setLore(List.of("§7手持右键打开 · /menu","§7遗失后输入 /menuitem 补领"));
        m.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);
        i.setItemMeta(m);return i;
    }
    void give(Player p,boolean manual){
        var inv=p.getInventory();
        if(book(p.getItemOnCursor())||Arrays.stream(inv.getContents()).anyMatch(this::book)){
            if(manual)p.sendMessage("§e背包里已有菜单书，右键或输入 /menu 打开。");return;
        }
        int slot=inv.getItem(8)==null?8:inv.firstEmpty();
        if(slot<0){p.sendMessage("§e背包已满，腾出一格后输入 /menuitem 补领菜单书。");return;}
        inv.setItem(slot,makeBook());p.sendMessage("§6已收到游戏菜单，手持右键打开。");
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void use(PlayerInteractEvent e){
        if(!e.getAction().isRightClick()||!book(e.getItem()))return;
        e.setCancelled(true);
        Player p=e.getPlayer();
        Bukkit.getScheduler().runTask(c,()->{if(p.isOnline()&&c.ready(p))open(p,false);});
    }
    @EventHandler public void drop(PlayerDropItemEvent e){if(book(e.getItemDrop().getItemStack()))e.setCancelled(true);}
    @EventHandler public void death(org.bukkit.event.entity.PlayerDeathEvent e){
        if(!e.getKeepInventory())e.getDrops().removeIf(this::book);
    }
    @EventHandler public void drag(InventoryDragEvent e){
        if(e.getView().getTopInventory().getHolder() instanceof Page||book(e.getOldCursor()))e.setCancelled(true);
    }
    @EventHandler public void click(InventoryClickEvent e){
        if(!(e.getWhoClicked() instanceof Player p))return;
        if(!(e.getView().getTopInventory().getHolder() instanceof Page h)){
            boolean marked=book(e.getCurrentItem())||book(e.getCursor())||
                (e.getHotbarButton()>=0&&book(p.getInventory().getItem(e.getHotbarButton())))||
                (e.getClick()==ClickType.SWAP_OFFHAND&&book(p.getInventory().getItemInOffHand()));
            if(marked&&(e.isShiftClick()||e.getClickedInventory()!=p.getInventory()))e.setCancelled(true);
            return;
        }
        e.setCancelled(true);
        if(h.p!=p||h.busy||!(e.getClick()==ClickType.LEFT||e.getClick()==ClickType.RIGHT))return;
        Runnable r=h.actions.get(e.getRawSlot());
        if(r==null)return;
        h.busy=true;
        Bukkit.getScheduler().runTask(c,()->{
            try{
                if(!p.isOnline()||p.getOpenInventory().getTopInventory().getHolder()!=h)return;
                if(!c.ready(p)){p.closeInventory();return;}
                r.run();
            }finally{h.busy=false;}
        });
    }
    void open(Player p,boolean resources){
        Page page=new Page(p);
        if(resources)page.resources(0);else page.home();
        p.openInventory(page.inv);
    }
    static String xyz(Location l){return l.getBlockX()+", "+l.getBlockY()+", "+l.getBlockZ();}
    static String size(com.bekvon.bukkit.residence.protection.CuboidArea a){
        return a.getXSize()+" × "+a.getYSize()+" × "+a.getZSize();
    }
    final class Page implements InventoryHolder {
        final Player p;
        final Inventory inv;
        final Map<Integer,Runnable> actions=new HashMap<>();
        final Residence res=Residence.getInstance();
        boolean busy;
        Page(Player player){p=player;inv=Bukkit.createInventory(this,54,"§6§l三国时代 §8· 游戏菜单");}
        public Inventory getInventory(){return inv;}
        void put(int s,Material type,String title,Runnable r,String... lines){
            var item=new ItemStack(type);var meta=item.getItemMeta();
            meta.setDisplayName(title);meta.setLore(Arrays.stream(lines).map(l->"§7"+l).toList());
            item.setItemMeta(meta);inv.setItem(s,item);actions.remove(s);if(r!=null)actions.put(s,r);
        }
        String balance(){
            Economy eco=Bukkit.getServicesManager().load(Economy.class);
            return eco==null?"余额暂不可用":"余额 "+String.format(Locale.ROOT,"%.2f",eco.getBalance(p))+" 铜钱";
        }
        void base(String title,Runnable back){
            actions.clear();inv.clear();
            for(int j=0;j<9;j++){put(j,GRAY_STAINED_GLASS_PANE," ",null);put(45+j,GRAY_STAINED_GLASS_PANE," ",null);}
            put(4,NETHER_STAR,"§6§l"+title,null,balance());
            if(back!=null)put(45,ARROW,"§e返回上一级",back);
            put(49,COMPASS,"§6游戏首页",this::home);
            put(53,BARRIER,"§c关闭",p::closeInventory);
        }
        void run(String cmd){p.closeInventory();p.performCommand(cmd);}
        void home(){
            base("三国时代 · 首页",null);
            put(11,BEACON,"§6传送至主城",()->run("capital"),"前往公共主城");
            put(13,OAK_SAPLING,"§a资源世界",()->resources(0),"选择传送点 · 共 "+c.points().size()+" 处");
            put(15,ENDER_PEARL,"§b拜访玩家",()->players(0),"向在线玩家发送传送请求");
            put(20,WOODEN_HOE,"§e划定领地",this::claim,"选角点、查看费用、确认创建");
            put(22,WRITABLE_BOOK,"§a我的领地",()->lands(false,0),"传送、挂牌出售、撤回挂牌");
            put(24,EMERALD,"§a领地市场",()->lands(true,0),"查看在售领地与总价");
            put(29,HAY_BLOCK,"§6上缴国库",this::supply,"从快捷栏选择物资");
            put(31,GOLD_INGOT,"§6我的余额",this::home,balance(),"点击刷新");
            put(33,CHEST,"§e开店指南",this::shop,"查看交易流程和费用");
            put(38,MAP,"§b脚下领地",this::local,"查看领主与范围");
            put(40,OAK_FENCE,"§e圈地上限",this::limits,"查看数量、尺寸与费用");
            put(42,BOOK,"§b帮助",this::help,"菜单书、领地和传送");
        }
        void limits(){
            base("圈地上限",this::home);
            put(21,OAK_FENCE,"§e"+(c.officer(p)?"管理组 · 不限数量和尺寸":"公民 · 最多 5 块"),null,
              "公民每块最小 3 × 3 × 3","最大 32 × 64 × 32（X、Y、Z）","每格 1 铜钱，高度计费","购买已有领地也占用名额");
            put(23,WOODEN_HOE,"§a开始圈地",this::claim);
        }
        void shop(){
            base("开店指南",this::home);
            put(20,CHEST,"§61 · 准备空箱",null,"放好自己的空箱，手持商品","左键轻点箱子");
            put(22,GOLD_INGOT,"§62 · 设置单价",null,"按提示输入单价并确认","开店 1000，改价 100 铜钱");
            put(24,EMERALD,"§63 · 补货",null,"放入同款商品，请朋友试买","交易税 0.1%");
        }
        void help(){
            base("游戏帮助",this::home);
            put(20,BOOK,"§e菜单书",null,"手持右键打开 · /menu","补领 /menuitem","石制工具仅首次入服发放");
            put(22,WOODEN_HOE,"§e领地",this::claim,"野外可以直接施工","圈地保护建筑，木锄选择对角","点此打开圈地面板");
            put(24,COMPASS,"§e旅行",()->resources(0),"点此选择资源点，首页可回主城","拜访玩家会请求对方同意");
            put(31,PAPER,"§b更多命令",()->run("guide"),"在聊天栏查看完整命令提示");
        }
        void supply(){
            base("上缴国库 · 选择快捷栏物品",this::home);
            put(13,HAY_BLOCK,"§e将物资放在快捷栏",null,"点击下方物品切换主手并查看报价","下一步选择数量，确认后才上缴");
            for(int i=0;i<9;i++){
                var it=p.getInventory().getItem(i);
                if(it==null||it.getType().isAir()||book(it))continue;
                int index=i;var copy=it.clone();inv.setItem(27+i,copy);
                actions.put(27+i,()->{
                    if(!copy.equals(p.getInventory().getItem(index))){supply();return;}
                    p.getInventory().setHeldItemSlot(index);run("supply menu");
                });
            }
        }
        <T> void list(String title,List<T> rows,int requested,Consumer<Integer> go,java.util.function.BiConsumer<Integer,T> draw,String empty){
            int last=Math.max(0,rows.size()-1)/28, page=Math.clamp(requested,0,last);
            base(title+" · "+(page+1)+"/"+(last+1),this::home);
            if(rows.isEmpty())put(22,PAPER,"§e"+empty,()->go.accept(0),"点击刷新");
            for(int i=0;i<28&&page*28+i<rows.size();i++)draw.accept(10+i/7*9+i%7,rows.get(page*28+i));
            if(page>0)put(47,ARROW,"§e上一页",()->go.accept(page-1));
            if(page<last)put(51,ARROW,"§e下一页",()->go.accept(page+1));
            put(50,CLOCK,"§e刷新",()->go.accept(page));
        }
        void resources(int page){
            list("资源世界",c.points(),page,this::resources,(slot,name)->{
                Location l=c.destination(name);
                put(slot,l==null?GRAY_DYE:COMPASS,"§a"+name,()->{
                    if(!Objects.equals(l,c.destination(name))){resources(page);return;}
                    p.closeInventory();c.travel(p,name);
                },l==null?"世界暂未加载":xyz(l)+" · 点击传送");
            },"暂无资源点，请联系官吏");
        }
        void players(int page){
            var visible=Bukkit.getOnlinePlayers().stream().filter(t->t!=p&&p.canSee(t)&&c.ready(t)).toList();
            list("拜访玩家",visible,page,this::players,(i,t)->put(i,PLAYER_HEAD,"§b"+t.getName(),()->{
                if(t.isOnline()&&p.canSee(t)&&c.ready(t))run("tpa "+t.getName());else players(page);
            },"点击发送传送请求"),"暂无可拜访的玩家");
        }
        boolean own(ClaimedResidence r){return r.isOwner(p.getUniqueId());}
        int price(ClaimedResidence r){
            var tm=res.getTransactionManager();return tm.isForSale(r)?tm.getSaleAmount(r):-1;
        }
        String[] details(ClaimedResidence r){
            var a=r.getMainArea();int v=price(r);
            return new String[]{"领主 "+r.getOwner()+" · "+r.getWorldName(),"主区 "+size(a)+" · 共 "+r.getTotalSize()+" 格",
                xyz(a.getLowLocation())+" 至 "+xyz(a.getHighLocation()),v<0?"未挂牌":"§6总价 "+v+" 铜钱"};
        }
        void local(){
            base("脚下领地",this::home);
            var r=res.getResidenceManager().getByLoc(p.getLocation());
            if(r==null){put(22,GRASS_BLOCK,"§a这里没有领地",this::claim,"仍需遵守公共保护区规则","点击划定领地");return;}
            put(22,MAP,"§e"+r.getName(),()->run("res info"),details(r));
            if(own(r))put(31,WRITABLE_BOOK,"§e管理我的领地",()->lands(false,0));
        }
        void lands(boolean market,int page){
            var rows=res.getResidenceManager().getResidences().values().stream()
                .filter(r->!r.isSubzone()&&r.getMainArea()!=null&&(market?price(r)>=0:own(r)))
                .sorted(Comparator.comparing(ClaimedResidence::getName)).toList();
            list(market?"领地市场":"我的领地",rows,page,n->lands(market,n),(s,r)->
                put(s,own(r)?OAK_SIGN:GRASS_BLOCK,"§e"+r.getName()+(own(r)?" · 我的":""),()->detail(r,market,page),details(r)),
                market?"暂无领地出售":"暂无领地，点击下方木锄圈地");
            put(48,WOODEN_HOE,"§a划定领地",this::claim);
            put(52,EMERALD,market?"§e我的领地":"§a领地市场",()->lands(!market,0));
        }
        String snapshot(ClaimedResidence r){
            return r.getOwnerUUID()+"|"+r.getOwner()+"|"+price(r)+"|"+r.getWorldName()+"|"+
                Arrays.stream(r.getAreaArray()).map(a->xyz(a.getLowLocation())+"~"+xyz(a.getHighLocation())).sorted().toList();
        }
        void detail(ClaimedResidence r,boolean market,int page){
            Runnable back=()->lands(market,page);
            String name=r.getName();
            if(!name.matches("[A-Za-z0-9_-]{1,64}")||res.getResidenceManager().getByName(name)!=r||
                (market?price(r)<0:!own(r))){back.run();return;}
            String state=snapshot(r);
            int v=price(r);
            Runnable again=()->detail(r,market,page);
            base("领地 · "+name,back);
            put(13,MAP,"§e"+name,null,details(r));
            put(20,ENDER_PEARL,"§b传送至领地",()->run("res tp "+name),"遵循领主设置的传送权限");
            Consumer<String> submit=cmd->{
                var now=res.getResidenceManager().getByName(name);
                if(now!=r||!state.equals(snapshot(now))||own(now)==cmd.startsWith("buy ")){
                    back.run();put(4,BARRIER,"§c领地或价格已变化，请重新核对",null);return;
                }
                p.performCommand("res market "+cmd);
                boolean done=cmd.startsWith("buy ")?own(r):cmd.startsWith("unsell ")?price(r)<0:price(r)>=0;
                if(p.getOpenInventory().getTopInventory().getHolder()==this){
                    lands(market,page);
                    put(4,done?LIME_DYE:RED_DYE,done?"§a已更新 · "+name:"§c未完成，请查看领地插件提示",null,balance());
                }
            };
            if(own(r)&&v<0)put(24,GOLD_INGOT,"§6挂牌出售",()->pricePad(name,"",again,amount->
                confirm("挂牌 "+name+" · "+amount+" 铜钱","成交将转移领地，请先搬走私人物品",again,()->submit.accept("sell "+name+" "+amount))),"点击输入总价");
            else if(own(r))put(24,RED_DYE,"§c撤回挂牌",()->confirm("撤回 "+name,"领地归属不变",again,()->submit.accept("unsell "+name)));
            else if(v>=0)put(24,EMERALD,"§a购买 · "+v+" 铜钱",()->confirm("购买 "+name+" · "+v+" 铜钱","卖家 "+r.getOwner()+"，请确认领地范围和名额",again,()->submit.accept("buy "+name)));
        }
        void confirm(String title,String hint,Runnable back,Runnable yes){
            base("请核对操作",back);
            put(13,PAPER,"§e"+title,null,hint,balance());
            put(30,LIME_WOOL,"§a确认",yes,title);
            put(32,RED_WOOL,"§c取消",back);
        }
        void pricePad(String name,String digits,Runnable back,Consumer<String> submit){
            base("挂牌总价 · "+(digits.isEmpty()?"—":digits)+" 铜钱",back);
            for(int i=0;i<=9;i++){
                String next=digits+i;int s=i==0?40:12+(i-1)/3*9+(i-1)%3;
                put(s,PAPER,"§e§l"+i,()->{if(!next.equals("0")&&next.length()<=9)pricePad(name,next,back,submit);});
            }
            put(19,NAME_TAG,"§e"+name,null,"按数字输入 1 至 999999999");
            put(28,RED_DYE,"§c删除末位",()->pricePad(name,digits.isEmpty()?"":digits.substring(0,digits.length()-1),back,submit));
            if(!digits.isEmpty())put(25,LIME_DYE,"§a下一步 · "+digits,()->submit.accept(digits));
        }
        String point(Location l){return l==null?"未选":l.getWorld().getName()+" · "+xyz(l);}
        void claim(){
            var sm=res.getSelectionManager();
            base("划定领地 · 每格 1 铜钱",this::home);
            Location a=sm.getPlayerLoc1(p),b=sm.getPlayerLoc2(p);
            put(10,BLUE_WOOL,"§b角点一 · 记录脚下方块",()->{
                sm.placeLoc1(p,p.getLocation().toBlockLocation().subtract(0,1,0));p.closeInventory();
                p.sendMessage("§e走到另一对角，重新开菜单选角点二。两点要有高度差。");
            },point(a),"也可以用木锄左键选取");
            put(16,ORANGE_WOOL,"§6角点二 · 记录脚下方块",()->{
                sm.placeLoc2(p,p.getLocation().toBlockLocation().subtract(0,1,0));claim();
            },point(b),"也可以用木锄右键选取");
            for(int i=0;i<3;i++){
                int n=i+2;
                put(21+i,GRASS_BLOCK,"§a以我为中心 · "+(2*n+1)+" × 5 × "+(2*n+1),()->{
                    Location l=p.getLocation().toBlockLocation();
                    sm.placeLoc1(p,l.clone().subtract(n,2,n));
                    sm.placeLoc2(p,l.clone().add(n,2,n));claim();
                },"替换现有选区，尚不扣款");
            }
            put(38,RED_DYE,"§c清空选区",()->{sm.clearSelection(p);claim();});
            put(42,OAK_FENCE,"§e查看限制",this::limits);
            if(a==null||b==null||a.getWorld()!=p.getWorld()||b.getWorld()!=p.getWorld()){
                put(31,PAPER,"§e请选择同一世界的两个角点",null,"或点上方草方块快速选择");return;
            }
            var box=sm.getSelectionCuboid(p);
            if(box==null)return;
            String bounds=point(a)+" → "+point(b);
            long cost=box.getSize();
            String label=size(box)+" · 预计 "+cost+" 铜钱";
            put(31,EMERALD,"§a"+label,()->{
                String name="Land_"+UUID.randomUUID().toString().substring(0,8);
                namePad(name,chosen->confirm("创建 "+chosen+" · 预计 "+cost+" 铜钱",size(box)+" · 以 Residence 实际计费为准",this::claim,()->{
                    if(!(point(sm.getPlayerLoc1(p))+" → "+point(sm.getPlayerLoc2(p))).equals(bounds)||a.getWorld()!=p.getWorld()||
                        res.getResidenceManager().getByName(chosen)!=null){
                        claim();put(4,BARRIER,"§c选区变化或名称重复，请重试",null);return;
                    }
                    p.performCommand("res create "+chosen);
                    if(p.getOpenInventory().getTopInventory().getHolder()!=this)return;
                    var created=res.getResidenceManager().getByName(chosen);
                    if(created!=null&&own(created))detail(created,false,0);
                    else{claim();put(4,BARRIER,"§c创建未完成，请查看领地插件提示",null);}
                }));
            },balance(),"点击设置名称，再确认购买");
        }
        void namePad(String name,Consumer<String> accept){
            base("领地名 · "+name,this::claim);
            String chars="ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
            for(int i=0;i<chars.length();i++){
                String ch=chars.substring(i,i+1);
                put(9+i,PAPER,"§e"+ch,()->{if(name.length()<24)namePad(name+ch,accept);});
            }
            put(46,RED_DYE,"§c清空并自定义",()->namePad("",accept));
            put(47,FEATHER,"§e退格",()->namePad(name.isEmpty()?"":name.substring(0,name.length()-1),accept));
            if(!name.isEmpty())put(51,LIME_WOOL,"§a使用 "+name,()->accept.accept(name),"下一步核对费用");
        }
    }
}
