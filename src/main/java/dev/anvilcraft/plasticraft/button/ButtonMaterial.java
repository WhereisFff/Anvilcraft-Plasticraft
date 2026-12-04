package dev.anvilcraft.plasticraft.button;

import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** 保存单件安装物的物品类型和组件改动。 */
public final class ButtonMaterial {
    public static final Codec<ButtonMaterial> CODEC = ItemStack.SINGLE_ITEM_CODEC.xmap(ButtonMaterial::new, ButtonMaterial::create);
    public static final StreamCodec<RegistryFriendlyByteBuf, ButtonMaterial> STREAM_CODEC =
        ItemStack.STREAM_CODEC.map(ButtonMaterial::new, ButtonMaterial::create);

    private final Holder<Item> item;
    private final DataComponentPatch components;
    private final int hash;

    public ButtonMaterial(ItemStack stack) {
        this.item = stack.getItemHolder();
        this.components = stack.getComponentsPatch();
        // 成型组件包含完整网格，多个物品图标交替查找模型时复用快照的散列值。
        this.hash = 31 * this.item.hashCode() + this.components.hashCode();
    }

    public Holder<Item> item() {
        return this.item;
    }

    public DataComponentPatch components() {
        return this.components;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other || other instanceof ButtonMaterial material && this.hash == material.hash
            && this.item.equals(material.item) && this.components.equals(material.components);
    }

    @Override
    public int hashCode() {
        return this.hash;
    }

    public ItemStack create() {
        return new ItemStack(this.item, 1, this.components);
    }
}
