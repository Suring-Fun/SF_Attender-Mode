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

/**
 * Defines custom damage types used within the SF Attender Mode mod.
 * These types are used to categorize damage dealt by Attender entities or specific game events.
 */
public enum ModDamageTypes {
    /**
     * Damage inflicted due to the Attender entity's inherent nature or failure (e.g., "death from cringe").
     */
    CRINGE("cringe"),
    /**
     * Damage inflicted when an Attender entity reproduces or overpopulates.
     */
    OVERBREEDING("overbreeding");

    private final String rawName;
    private final ResourceKey<DamageType> soloKey;
    private final ResourceKey<DamageType> attackerKey;

    /**
     * Constructs a new ModDamageTypes entry, initializing its raw name and generating
     * unique ResourceKeys for both solo and attacker damage contexts.
     *
     * @param rawName The unique string identifier for the damage type.
     */
    ModDamageTypes(String rawName) {
        this.rawName = rawName;
        // Key used when the damage source is the Attender itself (solo damage).
        this.soloKey = ResourceKey.create(
                Registries.DAMAGE_TYPE,
                Identifier.fromNamespaceAndPath("sf_attender_mode", rawName)
        );
        // Key used when the damage source is an Attender acting upon another entity (attacker damage).
        this.attackerKey = ResourceKey.create(
                Registries.DAMAGE_TYPE,
                Identifier.fromNamespaceAndPath("sf_attender_mode", rawName + "_player")
        );
    }

    /**
     * Retrieves the raw string name associated with this damage type.
     *
     * @return The raw name string.
     */
    public String rawName() {
        return this.rawName;
    }

    /**
     * Gets the ResourceKey used for damage when the Attender is the sole source.
     *
     * @return The ResourceKey for solo damage.
     */
    public ResourceKey<DamageType> soloKey() {
        return this.soloKey;
    }

    /**
     * Gets the ResourceKey used for damage when the Attender is attacking another entity.
     *
     * @return The ResourceKey for attacker damage.
     */
    public ResourceKey<DamageType> attackerKey() {
        return this.attackerKey;
    }

    /**
     * Creates a DamageSource object using the solo key, assuming no specific attacker is provided.
     *
     * @param level The server level context.
     * @return A DamageSource instance using the solo damage key.
     */
    public DamageSource source(ServerLevel level) {
        return source(level, null);
    }

    /**
     * Creates a DamageSource object, determining whether to use the solo or attacker key based on the provided entity.
     *
     * @param level The server level context.
     * @param attacker The entity that is delivering the damage, or null if it's a solo event.
     * @return A DamageSource instance configured with the appropriate damage key and attacker.
     */
    public DamageSource source(ServerLevel level, @Nullable Entity attacker) {
        ResourceKey<DamageType> targetKey = (attacker != null) ? this.attackerKey : this.soloKey;
        // Look up the actual DamageType holder from the level's registry.
        Holder<DamageType> holder = level.registryAccess()
                .lookupOrThrow(Registries.DAMAGE_TYPE)
                .getOrThrow(targetKey);
        // Create the DamageSource, passing the determined holder and the attacker entity.
        return new DamageSource(holder, attacker, attacker);
    }

    /**
     * Searches the enum values to find a ModDamageTypes instance matching the given raw name.
     *
     * @param rawName The raw name string to search for.
     * @return The matching ModDamageTypes enum, or null if no match is found.
     */
    public static @Nullable ModDamageTypes fromRawName(String rawName) {
        for (ModDamageTypes type : values()) {
            if (type.rawName.equals(rawName)) {
                return type;
            }
        }
        return null;
    }
}
