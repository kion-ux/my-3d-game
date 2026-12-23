package dev.kiso.ninkai.core;

import dev.kiso.ninkai.Ninkai;
import dev.kiso.ninkai.jutsu.CastSession;
import dev.kiso.ninkai.jutsu.CastState;
import dev.kiso.ninkai.ninja.NinjaData;
import dev.kiso.ninkai.ninja.NinjaStatus;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class NkAttachments {
    public static final DeferredRegister<AttachmentType<?>> TYPES = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Ninkai.MOD_ID);

    public static final Supplier<AttachmentType<CastState>> CAST = TYPES.register("cast", () -> AttachmentType.builder(CastState::new).build());
    public static final Supplier<AttachmentType<NinjaStatus>> STATUS = TYPES.register("status", () -> AttachmentType.builder(NinjaStatus::new).build());
    public static final Supplier<AttachmentType<NinjaData>> NINJA = TYPES.register("ninja", () -> AttachmentType.builder(NinjaData::new).serialize(NinjaData.CODEC).copyOnDeath().build());
    /** 詠唱の作業状態（サーバーだけ。CastManager 専用） */
    public static final Supplier<AttachmentType<CastSession>> SESSION = TYPES.register("cast_session", () -> AttachmentType.builder(CastSession::new).build());

    private NkAttachments() {}
}
