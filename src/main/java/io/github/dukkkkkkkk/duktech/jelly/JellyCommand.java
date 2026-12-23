package io.github.dukkkkkkkk.duktech.jelly;

import java.util.List;

import me.hackware.api.command.Command;

/**
 * {@code .jelly}        — shows whether the jelly animation is getting updates.
 * {@code .jelly boing}  — pokes the jelly so you can see the bounce on demand.
 */
public final class JellyCommand extends Command {

    private final JellyThemeModule module;

    public JellyCommand(JellyThemeModule module) {
        super("jelly", "Jelly status and test bounce.", "jelly [boing]");
        this.module = module;
    }

    @Override
    public void execute(String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("boing")) {
            if (!module.isEnabled()) {
                warn("Turn on JellyTheme first (DukTech category in the ClickGUI).");
                return;
            }
            module.boing();
            info("Boing! Open the ClickGUI within a second to see it wobble.");
            return;
        }
        info(module.status());
    }

    @Override
    public List<String> getSuggestions(String[] args) {
        return args.length <= 1 ? List.of("boing") : List.of();
    }
}
