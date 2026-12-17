package com.suring_fun.attender.entity;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

public enum ModDamageTypes {
    CRINGE("cringe"),
    OVERBREEDING("overbreeding");

    private final String rawName;
    private final ResourceKey<DamageType> soloKey;
    private final ResourceKey<DamageType> attackerKey;

    ModDamageTypes(String rawName) {
        this.rawName = rawName;
        this.soloKey = ResourceKey.create(
                Registries.DAMAGE_TYPE,
                Identifier.fromNamespaceAndPath("sf_attender_mode", rawName)
        );
        this.attackerKey = ResourceKey.create(
                Registries.DAMAGE_TYPE,
                Identifier.fromNamespaceAndPath("sf_attender_mode", rawName + "_player")
        );
    }

    public String rawName() {
        return this.rawName;
    }

    public ResourceKey<DamageType> soloKey() {
        return this.soloKey;
    }

    public ResourceKey<DamageType> attackerKey() {
        return this.attackerKey;
    }

    public DamageSource source(ServerLevel level) {
        return source(level, null);
    }

    public DamageSource source(ServerLevel level, @Nullable Entity attacker) {
        ResourceKey<DamageType> targetKey = (attacker != null) ? this.attackerKey : this.soloKey;
        Holder<DamageType> holder = level.registryAccess()
                .lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(targetKey);
        return new DamageSource(holder, attacker, attacker);
    }

    public static @Nullable ModDamageTypes fromRawName(String rawName) {
        for (ModDamageTypes type : values()) {
            if (type.rawName.equals(rawName)) {
                return type;
            }
        }
        return null;
    }
}
