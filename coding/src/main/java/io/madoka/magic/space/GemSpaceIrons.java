package io.madoka.magic.space;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;

/** 可选的铁魔法兼容层，使用铁魔法自己的菜单和配方。 */
final class GemSpaceIrons {
    private static final String MENU_CLASS = "io.redspace.ironsspellbooks.gui.arcane_anvil.ArcaneAnvilMenu";
    private static final java.lang.reflect.Constructor<? extends AbstractContainerMenu> CONSTRUCTOR = findConstructor();

    private GemSpaceIrons() {}

    private static java.lang.reflect.Constructor<? extends AbstractContainerMenu> findConstructor() {
        try {
            return Class.forName(MENU_CLASS).asSubclass(AbstractContainerMenu.class)
                    .getConstructor(int.class, Inventory.class, ContainerLevelAccess.class);
        } catch (ReflectiveOperationException | LinkageError exception) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not resolve Iron's Spells arcane anvil menu", exception);
            return null;
        }
    }

    static boolean supported() {
        return CONSTRUCTOR != null;
    }

    static AbstractContainerMenu arcaneAnvil(int containerId, Inventory inventory, ContainerLevelAccess access) {
        if (CONSTRUCTOR == null) return null;
        try {
            return CONSTRUCTOR.newInstance(containerId, inventory, access);
        } catch (ReflectiveOperationException | LinkageError exception) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not open Iron's Spells arcane anvil menu", exception);
            return null;
        }
    }
}
