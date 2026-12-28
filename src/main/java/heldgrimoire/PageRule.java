package heldgrimoire;

import io.redspace.ironsspellbooks.api.events.SpellPreCastEvent;
import io.redspace.ironsspellbooks.api.magic.SpellSelectionManager;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Spells only cast while the Grimoire is held open to the matching page. */
@EventBusSubscriber(modid = HeldGrimoire.MODID)
public class PageRule {

    @SubscribeEvent
    public static void onPreCast(SpellPreCastEvent event) {
        // Scrolls and commands are left alone
        CastSource source = event.getCastSource();
        if (source != CastSource.SPELLBOOK && source != CastSource.SWORD) return;

        Player player = event.getEntity();
        boolean holdingBook = player.getMainHandItem().is(HeldGrimoire.GRIMOIRE.get())
                || player.getOffhandItem().is(HeldGrimoire.GRIMOIRE.get());
        if (!holdingBook) {
            block(event, player, "text.heldgrimoire.need_book");
            return;
        }

        SpellSelectionManager.SelectionOption page =
                new SpellSelectionManager(player).getSelection();
        if (page == null
                || !page.spellData.getSpell().getSpellId().equals(event.getSpellId())) {
            block(event, player, "text.heldgrimoire.wrong_page");
        }
    }

    private static void block(SpellPreCastEvent event, Player player, String message) {
        event.setCanceled(true);
        player.displayClientMessage(Component.translatable(message), true);
    }
}
