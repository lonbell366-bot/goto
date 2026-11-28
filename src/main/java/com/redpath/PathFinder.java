package com.redpath;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

public class PathFinder {

    private static final int MAX_ITERATIONS = 1500;
    private static final int[][] DIRECTIONS = {
        {1, 0}, {-1, 0}, {0, 1}, {0, -1},
        {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };

    private static class Node {
        final BlockPos pos;
        final Node parent;
        final double g;
        final double f;

        Node(BlockPos pos, Node parent, double g, double f) {
            this.pos = pos;
            this.parent = parent;
            this.g = g;
            this.f = f;
        }
    }

    public static List<Vec3d> findPath(ClientWorld world, BlockPos rawStart, int targetX, int targetZ) {
        BlockPos start = snapToGround(world, rawStart);

        PriorityQueue<Node> openSet = new PriorityQueue<>(Comparator.comparingDouble(n -> n.f));
        Map<BlockPos, Double> bestG = new HashMap<>();
        Set<BlockPos> closedSet = new HashSet<>();

        double startH = heuristic(start, targetX, targetZ);
        Node startNode = new Node(start, null, 0.0, startH);
        openSet.add(startNode);
        bestG.put(start, 0.0);

        Node closestNode = startNode;
        double closestDist = startH;

        int iterations = 0;

        while (!openSet.isEmpty() && iterations < MAX_ITERATIONS) {
            iterations++;
            Node current = openSet.poll();

            if (closedSet.contains(current.pos)) continue;
            closedSet.add(current.pos);

            double distToTarget = heuristic(current.pos, targetX, targetZ);
            if (distToTarget < closestDist) {
                closestDist = distToTarget;
                closestNode = current;
            }

            if (Math.abs(current.pos.getX() - targetX) <= 1 && Math.abs(current.pos.getZ() - targetZ) <= 1) {
                return buildVecPath(current);
            }

            for (int[] dir : DIRECTIONS) {
                int dx = dir[0];
                int dz = dir[1];
                boolean isDiagonal = (dx != 0 && dz != 0);

                if (isDiagonal) {
                    BlockPos side1 = current.pos.add(dx, 0, 0);
                    BlockPos side2 = current.pos.add(0, 0, dz);
                    if (!isPassable(world, side1) || !isPassable(world, side2)) {
                        continue;
                    }
                }

                BlockPos next = findValidStep(world, current.pos, dx, dz);
                if (next == null || closedSet.contains(next)) continue;

                double stepCost = isDiagonal ? 1.414 : 1.0;
                if (next.getY() > current.pos.getY()) stepCost += 0.4;
                if (world.getFluidState(next).isIn(FluidTags.WATER)) stepCost += 4.0;

                double tentativeG = current.g + stepCost;
                if (tentativeG < bestG.getOrDefault(next, Double.MAX_VALUE)) {
                    bestG.put(next, tentativeG);
                    double f = tentativeG + heuristic(next, targetX, targetZ) * 1.15;
                    openSet.add(new Node(next, current, tentativeG, f));
                }
            }
        }

        return buildVecPath(closestNode);
    }

    private static BlockPos snapToGround(ClientWorld world, BlockPos pos) {
        BlockPos check = pos;
        for (int i = 0; i < 4; i++) {
            if (isSolidGround(world, check.down())) {
                return check;
            }
            check = check.down();
        }
        return pos;
    }

    private static BlockPos findValidStep(ClientWorld world, BlockPos from, int dx, int dz) {
        int nx = from.getX() + dx;
        int nz = from.getZ() + dz;

        if (!world.getChunkManager().isChunkLoaded(nx >> 4, nz >> 4)) {
            return null;
        }

        BlockPos flat = new BlockPos(nx, from.getY(), nz);
        if (canStandAt(world, flat)) {
            return flat;
        }

        BlockPos stepUp = new BlockPos(nx, from.getY() + 1, nz);
        if (isPassable(world, from.up(2)) && canStandAt(world, stepUp)) {
            return stepUp;
        }

        if (isPassable(world, flat) && isPassable(world, flat.up())) {
            for (int drop = 1; drop <= 3; drop++) {
                BlockPos dropPos = new BlockPos(nx, from.getY() - drop, nz);
                if (!isPassable(world, dropPos)) break;
                if (canStandAt(world, dropPos)) {
                    return dropPos;
                }
            }
        }

        return null;
    }

    private static boolean canStandAt(ClientWorld world, BlockPos pos) {
        if (world.isOutOfHeightLimit(pos)) return false;
        return isPassable(world, pos)
            && isPassable(world, pos.up())
            && isSolidGround(world, pos.down());
    }

    private static boolean isPassable(ClientWorld world, BlockPos pos) {
        if (world.isOutOfHeightLimit(pos)) return false;
        if (world.getFluidState(pos).isIn(FluidTags.LAVA)) return false;

        BlockState state = world.getBlockState(pos);
        if (isHazard(state)) return false;

        return state.getCollisionShape(world, pos).isEmpty();
    }

    private static boolean isSolidGround(ClientWorld world, BlockPos pos) {
        if (world.isOutOfHeightLimit(pos)) return false;
        if (world.getFluidState(pos).isIn(FluidTags.LAVA)) return false;

        BlockState state = world.getBlockState(pos);
        if (isHazard(state)) return false;

        return !state.getCollisionShape(world, pos).isEmpty();
    }

    private static boolean isHazard(BlockState state) {
        return state.isOf(Blocks.LAVA)
            || state.isOf(Blocks.FIRE)
            || state.isOf(Blocks.SOUL_FIRE)
            || state.isOf(Blocks.MAGMA_BLOCK)
            || state.isOf(Blocks.CACTUS)
            || state.isOf(Blocks.SWEET_BERRY_BUSH)
            || state.isOf(Blocks.CAMPFIRE)
            || state.isOf(Blocks.SOUL_CAMPFIRE);
    }

    private static double heuristic(BlockPos pos, int targetX, int targetZ) {
        return Math.hypot(pos.getX() - targetX, pos.getZ() - targetZ);
    }

    private static List<Vec3d> buildVecPath(Node endNode) {
        List<Vec3d> path = new ArrayList<>();
        Node curr = endNode;
        while (curr != null) {
            path.add(new Vec3d(curr.pos.getX() + 0.5, curr.pos.getY() + 0.25, curr.pos.getZ() + 0.5));
            curr = curr.parent;
        }
        Collections.reverse(path);
        return path;
    }
          }
