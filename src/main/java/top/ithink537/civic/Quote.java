package top.ithink537.civic;
import org.bukkit.inventory.ItemStack;
record Quote(String material, int count, int price, ItemStack sample, long deadline) {
    long total() { return (long)count*price; }
    boolean valid(ItemStack hand,int current,long now) {
        return now < deadline && count > 0 && hand.getAmount()>=count && price>0 && price==current && hand.isSimilar(sample);
    }
}
