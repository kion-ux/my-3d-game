package dev.kiso.ninkai.item.soubi;

import net.minecraft.core.Holder;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;

/** 一式に属する防具。見た目は nk モデル（{@code client.item.soubi.SoubiClient}）が描き、バニラの平らな絵は使わない */
public class SoubiItem extends ArmorItem {
    public final SoubiSet set;

    public SoubiItem(SoubiSet set, Holder<ArmorMaterial> material, Type type, Properties p) {
        super(material, type, p);
        this.set = set;
    }
}
