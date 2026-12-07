package amberware.mixin;

import amberware.modules.impl.render.Ambience;
import amberware.modules.impl.render.Rain;
import amberware.modules.impl.render.RealisticSkies;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.WeightedAttributeList;
import net.minecraft.world.attribute.WorldEnvironmentAttributeAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WorldEnvironmentAttributeAccess.class)
public class WorldEnvironmentAttributeAccessMixin {
    @ModifyReturnValue(method = "getAttributeValue(Lnet/minecraft/world/attribute/EnvironmentAttribute;)Ljava/lang/Object;",
            at = @At("RETURN"))
    private Object amberware$ambience(Object original, EnvironmentAttribute<?> attribute) {
        return amberware$filter(attribute, original);
    }

    @ModifyReturnValue(method = "getAttributeValue(Lnet/minecraft/world/attribute/EnvironmentAttribute;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/world/attribute/WeightedAttributeList;)Ljava/lang/Object;",
            at = @At("RETURN"))
    private Object amberware$ambiencePositional(Object original, EnvironmentAttribute<?> attribute, Vec3d pos,
                                                WeightedAttributeList weights) {
        return amberware$filter(attribute, original);
    }

    @Unique
    @SuppressWarnings("unchecked")
    private Object amberware$filter(EnvironmentAttribute<?> attribute, Object original) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || (Object) this != client.world.getEnvironmentAttributes()) return original;
        EnvironmentAttribute<Object> attr = (EnvironmentAttribute<Object>) attribute;
        Object value = original;
        Ambience ambience = Ambience.getInstance();
        if (ambience != null && ambience.isState()) value = ambience.filter(attr, value);
        RealisticSkies skies = RealisticSkies.getInstance();
        if (skies != null && skies.isState()) value = skies.filter(attr, value);
        Rain rain = Rain.getInstance();
        if (rain != null && rain.contributes()) value = rain.filter(attr, value);
        return value;
    }
}
