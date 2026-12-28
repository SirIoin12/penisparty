package heldgrimoire;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(HeldGrimoire.MODID)
public class HeldGrimoire {
    public static final String MODID = "heldgrimoire";

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredItem<Item> GRIMOIRE =
            ITEMS.registerSimpleItem("grimoire", new Item.Properties().stacksTo(1));

    public HeldGrimoire(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(HeldGrimoire::addToCreativeTab);
    }

    private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(GRIMOIRE.get());
        }
    }
}
