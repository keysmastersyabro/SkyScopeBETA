package dev.skyscope.ui;

import dev.skyscope.flips.*;
import java.util.function.Supplier;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/** The few styled lines and hooks the client entry point needs from this package. */
public final class ChatLines {
    private ChatLines() {}
    public static Component message(String text) { return ChatStyle.message(text); }
    public static Component flip(FlipOpportunity flip, FlipTier tier) {
        return ChatFlipNotifier.renderComponents(flip, tier, ChatFlipSettings.defaults().withMode(ChatFlipSettings.Mode.MINI)).getFirst();
    }
    /** One help line; a click writes the command into the chat box. */
    public static Component command(ClientCommands.Spec spec) {
        String command = "/skyscope" + (spec.path().isEmpty() ? "" : " " + spec.path());
        int argument = command.indexOf('<');
        return Component.empty().append(ChatStyle.edge(ChatStyle.SKY)).append(ChatStyle.text(command, ChatStyle.SKY)).append(ChatStyle.text("  " + spec.description(), ChatStyle.MUTED))
                .withStyle(style -> style.withClickEvent(new ClickEvent.SuggestCommand(argument < 0 ? command : command.substring(0, argument)))
                        .withHoverEvent(new HoverEvent.ShowText(ChatStyle.text("Click to write this command", ChatStyle.WHITE))));
    }
    public static void registerPrices(App app, Supplier<PriceBook> book) { ItemPrices.register(app, book); }
}
