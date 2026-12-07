package com.sene.vitor.npcailab.survival;

import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.SystemGroup;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.RefSystem;
import com.hypixel.hytale.component.system.CancellableEcsEvent;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.ProjectileComponent;
import com.hypixel.hytale.server.core.event.events.ecs.BreakBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.DamageBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.event.events.ecs.UseBlockEvent;
import com.hypixel.hytale.server.core.modules.entity.damage.Damage;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageEventSystem;
import com.hypixel.hytale.server.core.modules.entity.damage.DamageModule;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatMap;
import com.hypixel.hytale.server.core.modules.entitystats.EntityStatValue;
import com.hypixel.hytale.server.core.modules.entitystats.asset.DefaultEntityStatTypes;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.sene.vitor.npcailab.config.SensesConfig;
import org.joml.Vector3d;
import org.joml.Vector3i;

import javax.annotation.Nonnull;
import java.util.UUID;

final class SurvivalSystems {

    private SurvivalSystems() {}

    private static UUID uuid(ArchetypeChunk<EntityStore> chunk, int index) {
        PlayerRef p = chunk.getComponent(index, PlayerRef.getComponentType());
        return p == null ? null : p.getUuid();
    }

    private static boolean inSurvivalWorld(SurvivalMode mode, Store<EntityStore> store) {
        return store.getExternalData().getWorld().getName().equals(mode.config().worldName);
    }

    static final class UsePre extends EntityEventSystem<EntityStore, UseBlockEvent.Pre> {
        private final SurvivalMode mode;

        UsePre(SurvivalMode mode) {
            super(UseBlockEvent.Pre.class);
            this.mode = mode;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(Player.getComponentType(), PlayerRef.getComponentType());
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> buffer, @Nonnull UseBlockEvent.Pre event) {
            UUID uuid = uuid(chunk, index);
            Vector3i at = event.getTargetBlock();
            if (uuid == null || !inSurvivalWorld(mode, store)) return;
            if (mode.isOldDoor(at.x, at.y, at.z)) {
                if (mode.isCreative(store, chunk.getReferenceTo(index))) return;
                boolean playing = mode.playing(uuid);
                if (!playing || !mode.match().doorUnlocked()) event.setCancelled(true);
                if (playing) mode.interact(uuid, "old door");
                return;
            }
            if (SensesConfig.matchesAny(event.getBlockType().getId(), mode.config().doorBlocks)
                    || !mode.claimsBlock(uuid, at.x, at.y, at.z)) return;
            event.setCancelled(true);
            mode.interact(uuid, "use block " + event.getBlockType().getId());
        }
    }

    static final class UsePost extends EntityEventSystem<EntityStore, UseBlockEvent.Post> {
        private final SurvivalMode mode;

        UsePost(SurvivalMode mode) {
            super(UseBlockEvent.Post.class);
            this.mode = mode;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(Player.getComponentType(), PlayerRef.getComponentType());
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> buffer, @Nonnull UseBlockEvent.Post event) {
            String id = event.getBlockType().getId();
            UUID uuid = uuid(chunk, index);
            if (uuid == null || !inSurvivalWorld(mode, store)
                    || !SensesConfig.matchesAny(id, mode.config().doorBlocks)) return;
            Vector3i at = event.getTargetBlock();
            mode.doorUsed(uuid, new Vector3d(at.x + 0.5, at.y + 0.5, at.z + 0.5), id);
        }
    }

    static final class Thrown extends RefSystem<EntityStore> {
        private final SurvivalMode mode;

        Thrown(SurvivalMode mode) {
            this.mode = mode;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return ProjectileComponent.getComponentType();
        }

        @Override
        public void onEntityAdded(@Nonnull Ref<EntityStore> ref, @Nonnull AddReason reason,
                @Nonnull Store<EntityStore> store,
                                  @Nonnull CommandBuffer<EntityStore> buffer) {
            ProjectileComponent p = store.getComponent(ref, ProjectileComponent.getComponentType());
            UUID creator = p == null ? null : p.getCreatorUuid();
            if (creator != null && mode.playing(creator)) mode.trackThrown(ref, p.getProjectileAssetName(), creator);
        }

        @Override
        public void onEntityRemove(@Nonnull Ref<EntityStore> ref, @Nonnull RemoveReason reason,
                @Nonnull Store<EntityStore> store,
                                   @Nonnull CommandBuffer<EntityStore> buffer) {
        }
    }

    static final class HunterDamage extends DamageEventSystem {
        private final SurvivalMode mode;

        HunterDamage(SurvivalMode mode) {
            this.mode = mode;
        }

        @Override
        public SystemGroup<EntityStore> getGroup() {
            return DamageModule.get().getFilterDamageGroup();
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(Player.getComponentType(), PlayerRef.getComponentType());
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> buffer, @Nonnull Damage damage) {
            if (damage.isCancelled()) return;
            UUID uuid = uuid(chunk, index);
            if (uuid == null || !uuid.equals(mode.match().player())
                    || mode.match().state() == Match.State.LOBBY) return;
            if (damage.getSource() instanceof Damage.EntitySource source && mode.hunterHit(uuid, source.getRef())) {
                damage.setCancelled(true);
                return;
            }
            if (mode.hideSpot(uuid) != null || !mode.config().environmentDamage) {
                damage.setCancelled(true);
                return;
            }
            EntityStatMap stats = store.getComponent(chunk.getReferenceTo(index), EntityStatMap.getComponentType());
            EntityStatValue health = stats == null ? null : stats.get(DefaultEntityStatTypes.getHealth());
            if (mode.match().state() != Match.State.RUNNING || (health != null && damage.getAmount() >= health.get())) {
                damage.setCancelled(true);
                if (mode.match().state() == Match.State.RUNNING) mode.caught(uuid,
                        "lethal hit, cause " + damage.getDamageCauseIndex());
            }
        }
    }

    abstract static class Protect<E extends CancellableEcsEvent> extends EntityEventSystem<EntityStore, E> {
        private final SurvivalMode mode;

        Protect(SurvivalMode mode, Class<E> type) {
            super(type);
            this.mode = mode;
        }

        @Override
        public Query<EntityStore> getQuery() {
            return Query.and(Player.getComponentType());
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk, @Nonnull Store<EntityStore> store,
                           @Nonnull CommandBuffer<EntityStore> buffer, @Nonnull E event) {
            if (!mode.config().protectMap || !inSurvivalWorld(mode, store)) return;
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            UUID uuid = uuid(chunk, index);
            if (!mode.isCreative(store, ref)) event.setCancelled(true);
        }
    }

    static final class ProtectBreak extends Protect<BreakBlockEvent> {
        ProtectBreak(SurvivalMode mode) { super(mode, BreakBlockEvent.class); }
    }

    static final class ProtectDamage extends Protect<DamageBlockEvent> {
        ProtectDamage(SurvivalMode mode) { super(mode, DamageBlockEvent.class); }
    }

    static final class ProtectPlace extends Protect<PlaceBlockEvent> {
        ProtectPlace(SurvivalMode mode) { super(mode, PlaceBlockEvent.class); }
    }
}
