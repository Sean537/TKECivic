package top.ithink537.civic;
import com.Acrobot.ChestShop.Events.PreShopCreationEvent;
import com.Acrobot.ChestShop.Signs.ChestShopSign;
import com.Acrobot.ChestShop.Permission;
import com.Acrobot.ChestShop.Configuration.Properties;
import org.bukkit.Bukkit;
import org.bukkit.event.*;
import net.milkbowl.vault.economy.Economy;
import java.util.Objects;
public final class ShopFees implements Listener {
    public static int fee(boolean old,String[] before,String[] after){
        if(!old||!before[0].equalsIgnoreCase(after[0])||!before[3].equalsIgnoreCase(after[3]))return 1000;
        return Objects.equals(before[2],after[2])&&Objects.equals(before[1],after[1])?0:100;
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void charge(PreShopCreationEvent e){
        if(Properties.SHOP_CREATION_PRICE.signum()!=0)return;
        var player=e.getPlayer();
        String[] after=e.getSignLines();
        if(after.length!=4 || ChestShopSign.isAdminShop(after)||Permission.has(player,Permission.NOFEE))return;
        var sign=e.getSign();
        int amount=fee(ChestShopSign.isValid(sign),sign.getLines(),after);
        if(amount==0)return;
        var eco=Bukkit.getServicesManager().load(Economy.class);
        if(eco==null||!eco.isEnabled()||!eco.has(player,amount)||!eco.withdrawPlayer(player,amount).transactionSuccess()){
            e.setOutcome(PreShopCreationEvent.CreationOutcome.NOT_ENOUGH_MONEY);
            player.sendMessage("§c商店操作未完成，请确认余额至少为 "+amount+" 铜钱。");
            return;
        }
        player.sendMessage("§6商店"+(amount==100?"改价":"开店")+"费用 "+amount+" 铜钱已扣除。");
    }
}
