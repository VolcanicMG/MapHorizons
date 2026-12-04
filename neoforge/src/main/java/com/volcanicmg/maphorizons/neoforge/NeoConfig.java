package com.volcanicmg.maphorizons.neoforge;

import com.volcanicmg.maphorizons.Config;
import java.util.List;
import java.util.function.Supplier;
import net.neoforged.neoforge.common.ModConfigSpec;

/** ModConfigSpecs built from {@link Config}'s options, which then read through to the live spec values. */
final class NeoConfig {
    static final ModConfigSpec SERVER_SPEC = build(Config.SERVER);
    static final ModConfigSpec CLIENT_SPEC = build(Config.CLIENT);

    private NeoConfig() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ModConfigSpec build(List<Config.Option<?>> options) {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        for (Config.Option o : options) {
            if (o.comment.length > 0) b.comment(o.comment);
            Supplier value;
            if (o.def instanceof Boolean d) value = b.define(o.key, (boolean) d);
            else if (o.def instanceof Integer d) value = b.defineInRange(o.key, (int) d, (Integer) o.min, (Integer) o.max);
            else if (o.def instanceof Double d) value = b.defineInRange(o.key, (double) d, (Double) o.min, (Double) o.max);
            else value = b.defineEnum(o.key, (Enum) o.def);
            o.bind(value);
        }
        return b.build();
    }
}
