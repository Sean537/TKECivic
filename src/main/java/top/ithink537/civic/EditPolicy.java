package top.ithink537.civic;

import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/** The first slash belongs to Bukkit. A second slash is part of WorldEdit's command name. */
final class EditPolicy {
    private static final Set<String> RESTRICTED = Set.of("fill", "setblock", "buildset", "buildreplace", "we", "worldedit");

    static boolean restricted(String message, Predicate<String> worldEditCommand) {
        String input = message.strip().toLowerCase(Locale.ROOT);
        if (input.startsWith("/")) input = input.substring(1).stripLeading();
        String[] args = input.split("\\s+");
        for (int i = 0; i < args.length; i++) {
            String label = args[i];
            String name = label.substring(label.lastIndexOf(':') + 1);
            if (name.startsWith("/") || label.startsWith("worldedit:") || RESTRICTED.contains(name)
                    || worldEditCommand.test(label)) return true;
            if (!name.equals("execute")) return false;
            // Only descend into execute ... run <command>, never parse ordinary chat arguments.
            while (++i < args.length && !args[i].equals("run")) {}
        }
        return false;
    }

    static boolean onDuty(boolean connected, boolean authenticated, boolean managementGroup) {
        return connected && authenticated && managementGroup;
    }
}
