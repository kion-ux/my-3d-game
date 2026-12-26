package dev.kiso.ninkai.client.keshin;

import dev.kiso.ninkai.client.fx.FxContext;
import dev.kiso.ninkai.client.fx.FxDraw;
import dev.kiso.ninkai.client.fx.FxEmitter;
import dev.kiso.ninkai.client.fx.FxStyle;
import dev.kiso.ninkai.client.fx.stage.SkyTone;
import dev.kiso.ninkai.keshin.Furi;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 緋扇（火）: 二枚の舞扇。絵は {@link DancerFx} と {@link Byoubu} */
final class Hi extends Hashira {
    private static final SkyTone SKY = SkyTone.of(0x12060C, 0x4A0F18, 0xD8502A).glow(0xFFB060, 0.8F).streak(0xFF7A30, 0.35F).cloud(0.75F, 0x1E080E, 0xE8662E).land(0xFF9A5C, 0.42F, 0.24F);
    private final Honoo.Ato[] ato = {new Honoo.Ato(), new Honoo.Ato()};
    private final FxStyle trail, trailDeep;
    private final Matrix4f m = new Matrix4f();
    private final Vector3f v = new Vector3f(), w = new Vector3f();

    Hi(Odori o) {
        super(o, Honoo.FIRE, Honoo.FIRE_DEEP, "flame");
        trail = paint(false, 2.2F, 1.2F, -0.05F).edge(0.02F, 0.12F).glow(0.10F).bloom(0.5F);
        trailDeep = paint(true, 1.6F, 1, -0.03F).edge(0.02F, 0.10F).glow(0.03F).bloom(0.2F).bias(-0.06F);
    }

    @Override
    SkyTone sky() {
        return SKY;
    }

    @Override
    FxEmitter mote(FxContext c) {
        return c.emit("fire_ember").ramp(ramp).glow(0.9F).bloom(0.9F).size(0.05F, 0.14F).playSpeed();
    }

    @Override
    void props(Nui.Fude f, float partial, float ox, float oy, float oz) {
        for (int s = 0; s < 2; s++) {
            o.now.propMatrix(s, m);
            m.setTranslation(m.m30() + ox, m.m31() + oy, m.m32() + oz);
            new Quaternionf(o.now.prop[s]).conjugate().transform(v.set(0, -1, 0));
            Ougi.draw(f, m, o.now.open[s], v);
        }
    }

    @Override
    void trails(FxDraw d, float age, Vec3 r, Hone now) {
        Furi act = o.swinging();
        for (int s = 0; s < 2; s++) {
            if ((act == Furi.NAGI && s == 0 || act == Furi.KAESHI && s == 1 || act == Furi.OTOSHI) && o.actAge() >= act.hit - 4 && o.actAge() <= act.hit + 3) {
                now.propMatrix(s, m);
                m.transformPosition(0, Ougi.INNER, 0, v);
                m.transformPosition(0, Ougi.LONG + 0.5F, 0, w);
                ato[s].add(r.add(v.x, v.y, v.z), r.add(w.x, w.y, w.z), age, 1);
            }
            ato[s].draw(d, trailDeep, age, 11);
            ato[s].draw(d, trail, age, 8);
        }
    }

    @Override
    void living(int age) {
        DancerFx.living(this, age);
    }

    @Override
    void sweep(int side) {
        DancerFx.gale(this, side);
    }

    @Override
    void slam() {
        DancerFx.slam(this);
    }

    @Override
    void fall() {
        DancerFx.fall(this);
    }

    @Override
    void osame(FxContext c) {
        Byoubu.play(c);
    }
}
