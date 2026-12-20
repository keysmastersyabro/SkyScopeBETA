package dev.skyscope.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.skyscope.hosted.HostedSellerRowMessage;
import dev.skyscope.flips.FlipOpportunity;
import java.time.Instant;
import java.util.List;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

final class ChatFlipNotifierTest {
    @Test
    void normalAuctionAlertsExposeOnlyTheValidatedViewCommandAsAChatClick() {
        FlipOpportunity flip = new FlipOpportunity(
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "Test Item", "TEST_ITEM", 100_000,
                2_000_000, 1_900_000, 1_700_000, 1_700.0, "backend", "test",
                Instant.now(), 80, 10, 100_000, 20, 4.0, 12.0, "", "EPIC",
                "HISTORY_Q25", 3, 2.0, "", 0);
        List<Component> lines = ChatFlipNotifier.renderComponents(flip, dev.skyscope.flips.FlipTier.GOOD, ChatFlipSettings.defaults());
        assertTrue(lines.size() == 2, "a card is two lines per flip");
        assertTrue(lines.getFirst().getString().startsWith("▌ GOOD Test Item +1.7M"), lines.getFirst().getString());
        assertTrue(ChatFlipNotifier.renderComponents(flip, dev.skyscope.flips.FlipTier.GOOD, ChatFlipSettings.defaults().withMode(ChatFlipSettings.Mode.MINI)).size() == 1);
        assertTrue(lines.getFirst().getString().contains("+1.7M"));
        List<String> commands = new java.util.ArrayList<>();
        for (Component line : lines) line.visit((style, text) -> {
            if (style.getClickEvent() instanceof ClickEvent.RunCommand run && (commands.isEmpty() || !commands.getLast().equals(run.command()))) commands.add(run.command());
            if (style.getClickEvent() instanceof ClickEvent.CopyToClipboard copy) commands.add("copy " + copy.value());
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        String view = "/viewauction " + flip.auctionId();
        assertTrue(commands.equals(List.of(view, "copy " + view, "/skyscope hide " + flip.auctionId())), commands.toString());
    }

    @Test
    void anInvalidAuctionIdNeverBecomesACommandAndALossHasOneSign() {
        FlipOpportunity flip = new FlipOpportunity("abc\nrun me", "Test Item", "TEST", 2_000_000, 1_000_000, 1_000_000, -1_030_020, -51.5,
                "", "", Instant.now(), 80, 10, 30_020, 5, 1, 5, "", "EPIC", "SOLD_EXACT", 3, 2);
        for (Component line : ChatFlipNotifier.renderComponents(flip, dev.skyscope.flips.FlipTier.NORMAL, ChatFlipSettings.defaults().withMode(ChatFlipSettings.Mode.DETAILED)))
            line.visit((style, text) -> { assertTrue(style.getClickEvent() == null); assertFalse(text.contains("+-")); return java.util.Optional.empty(); }, net.minecraft.network.chat.Style.EMPTY);
    }

    @Test
    void myOwnTradesShowProfitAndLoss() {
        var ledger = new dev.skyscope.flips.ProfitLedger(null, 0);
        ledger.bought("Juju Shortbow", 1, 14_500_000, null, 1_000);
        assertTrue(ChatFlipNotifier.bought("Juju Shortbow", 1, 14_500_000, null).getLast().getString().contains("break-even"));
        var sold = ChatFlipNotifier.sold(ledger.sold("Juju Shortbow", 1, 22_300_000, 61_000), ledger.session());
        assertTrue(sold.getFirst().getString().contains("SOLD Juju Shortbow for 22.3M"), sold.toString());
        assertTrue(sold.getLast().getString().contains("held 1m 00s"), sold.getLast().getString());
        assertTrue(ChatFlipNotifier.sold(ledger.sold("Unknown", 1, 5, 70_000), ledger.session()).size() == 1, "no profit is claimed without a known purchase");
    }

    @Test
    void sellerRowsRouteBySellerAndNeverPretendTheItemUuidIsAnAuctionUuid() {
        long now = System.currentTimeMillis();
        String itemUuid = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
        HostedSellerRowMessage row = new HostedSellerRowMessage(
                "12345678-1234-4234-9234-123456789abc",
                "Example_User",
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                itemUuid,
                "TEST_ITEM",
                "Test Item",
                "EPIC",
                99_000,
                2_000_000,
                1_800_000,
                100_000,
                1_818.1,
                80,
                10,
                40,
                5.0,
                12.0,
                2.0,
                "HISTORY_Q25",
                now,
                now + 14_000,
                now + 20_000,
                14,
                true);
        List<String> lines = ChatFlipNotifier.renderSellerRow(row, ChatFlipSettings.defaults());
        assertTrue(lines.stream().anyMatch(line -> line.contains("/ah Example_User")));
        assertFalse(lines.stream().anyMatch(line -> line.contains("/viewauction")));
        assertFalse(lines.stream().anyMatch(line -> line.contains(itemUuid)));

        List<Component> components = ChatFlipNotifier.renderSellerRowComponents(
                row, ChatFlipSettings.defaults());
        assertTrue(components.stream().map(Component::getString)
                .noneMatch(line -> line.contains("/viewauction") || line.contains(itemUuid)));
        assertTrue(components.subList(0, components.size() - 1).stream()
                .allMatch(component -> component.getStyle().getClickEvent() == null));
        ClickEvent click = components.getLast().getStyle().getClickEvent();
        assertTrue(click instanceof ClickEvent.RunCommand);
        assertTrue(((ClickEvent.RunCommand) click).command().equals("/ah Example_User"));
        assertTrue(components.stream().map(Component::getString).toList().equals(lines));
    }
}
