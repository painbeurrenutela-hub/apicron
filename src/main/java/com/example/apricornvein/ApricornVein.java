package com.example.apricornvein;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

/**
 * ApricornVein : accroupi + clic droit sur un noigrume mûr = récolte tous les noigrumes
 * mûrs connectés du même type (max 64 blocs).
 */
public class ApricornVein implements ModInitializer {
    private static final int MAX_BLOCKS = 64;

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (!(player instanceof ServerPlayer sp) || !sp.isShiftKeyDown()) return InteractionResult.PASS;

            BlockPos origin = hit.getBlockPos();
            BlockState originState = level.getBlockState(origin);
            if (!isApricorn(originState) || !isMature(originState)) return InteractionResult.PASS;

            ServerLevel sl = (ServerLevel) level;
            Block type = originState.getBlock();

            Set<BlockPos> seen = new HashSet<>();
            Queue<BlockPos> queue = new ArrayDeque<>();
            queue.add(origin);
            seen.add(origin);

            while (!queue.isEmpty() && seen.size() <= MAX_BLOCKS) {
                BlockPos cur = queue.poll();
                for (int dx = -1; dx <= 1; dx++)
                    for (int dy = -1; dy <= 1; dy++)
                        for (int dz = -1; dz <= 1; dz++) {
                            if (dx == 0 && dy == 0 && dz == 0) continue;
                            BlockPos n = cur.offset(dx, dy, dz);
                            if (seen.contains(n) || seen.size() >= MAX_BLOCKS) continue;
                            BlockState s = sl.getBlockState(n);
                            if (s.getBlock() == type && isMature(s)) {
                                seen.add(n.immutable());
                                queue.add(n.immutable());
                            }
                        }
            }

            // Le bloc cliqué est récolté normalement par le jeu (PASS) ; on récolte les autres.
            for (BlockPos pos : seen) {
                if (pos.equals(origin)) continue;
                BlockState s = sl.getBlockState(pos);
                BlockHitResult h = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                s.useWithoutItem(sl, sp, h);
            }

            // Ramène les noigrumes au sol vers le joueur
            AABB box = new AABB(origin).inflate(8);
            for (ItemEntity item : sl.getEntitiesOfClass(ItemEntity.class, box)) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(item.getItem().getItem());
                if (id.getNamespace().equals("cobblemon") && id.getPath().endsWith("_apricorn")) {
                    item.setNoPickUpDelay();
                    item.setPos(sp.getX(), sp.getY(), sp.getZ());
                }
            }
            return InteractionResult.PASS;
        });
    }

    private static boolean isApricorn(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id.getNamespace().equals("cobblemon") && id.getPath().endsWith("_apricorn");
    }

    private static boolean isMature(BlockState state) {
        for (Property<?> p : state.getProperties()) {
            if (p instanceof IntegerProperty ip && ip.getName().equals("age")) {
                return state.getValue(ip) == Collections.max(ip.getPossibleValues());
            }
        }
        return false;
    }
}
