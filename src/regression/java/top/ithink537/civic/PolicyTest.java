package top.ithink537.civic;

import java.util.Set;

public final class PolicyTest {
    public static void main(String[] args) {
        var aliases = Set.of("brush", "undo", "br", "schem", "wand", "thru", "jumpto");
        for (var cmd : new String[]{"/fill ~ ~ ~ ~ ~ ~ stone","/SetBlock 0 0 0 air",
            "/minecraft:fill", "/Minecraft:SetBlock", "//set stone", "//replace stone air", "//wand",
            "/worldedit:/pos1", "/worldedit:brush", "/we", "/worldedit", "/br sphere", "/undo", "/schem list",
            "/TKECivic:buildset air", "/buildreplace stone air", "/buildset stone",
            "/execute as @s at @s run minecraft:fill ~ ~ ~ ~ ~ ~ dirt",
            "/minecraft:execute run execute run setblock ~ ~ ~ air"})
            assert EditPolicy.restricted(cmd, aliases::contains) : cmd;
        for (var cmd : new String[]{"/nation","/tkejoin wu","/supply menu","/treasury list","/resource",
            "/capital","/res select size","/rg info","/menu","/msg Alex run fill","/ai tell //set",
            "/execute as @s run say fill", "/fillbiome","/login","/tp Steve"})
            assert !EditPolicy.restricted(cmd, aliases::contains) : cmd;
        for (int n=0;n<8;n++) assert EditPolicy.onDuty((n&1)>0,(n&2)>0,(n&4)>0)==(n==7);
    }
}
