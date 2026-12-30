package com.scpkorku.casefile;

import com.scpkorku.ScpKorku;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StructureBlock;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.block.state.properties.StructureMode;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * GEÇİCİ geliştirme aracı (commit edilmez): {@code /scpfacility build <köşe>} tesisi arazi aramadan, verilen köşeye
 * (tabanı köşenin y'si, yüzü kuzey, derinlik 32) doğrudan kurar. Kullanıcı tesisi düz dünyada elle yeniden yapacak.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class FacilityBuildTool {
    private static final int DEPTH = 2 * FacilityBuilder.TURN;

    private FacilityBuildTool() {}

    @SubscribeEvent
    public static void onRegisterFacilityTool(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("scpfacility").requires(s -> s.hasPermission(2))
                .then(Commands.literal("build").then(Commands.argument("corner", BlockPosArgument.blockPos()).executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    BlockPos c = BlockPosArgument.getLoadedBlockPos(ctx, "corner");
                    BoundingBox all = build(level, c);
                    ctx.getSource().sendSuccess(() -> Component.literal("BBOX " + all.minX() + " " + all.minY() + " " + all.minZ()
                            + " " + all.maxX() + " " + all.maxY() + " " + all.maxZ()), false);
                    return 1;
                })))
                // Yeni küçük tesisin taslağı: kurar, iki şablonun structure block'unu koyar ve kaydeder
                .then(Commands.literal("taslak").then(Commands.argument("corner", BlockPosArgument.blockPos()).executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    BlockPos c = BlockPosArgument.getLoadedBlockPos(ctx, "corner");
                    String out = taslak(level, c);
                    ctx.getSource().sendSuccess(() -> Component.literal(out), false);
                    return 1;
                })))
                // Bir noktanın çevresinde verilen bloğu arar: /scpfacility find <merkez> <yarıçap> <blok>
                .then(Commands.literal("find").then(Commands.argument("center", BlockPosArgument.blockPos())
                        .then(Commands.argument("radius", IntegerArgumentType.integer(1, 96)).then(Commands.argument("block", StringArgumentType.greedyString()).executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    BlockPos c = BlockPosArgument.getBlockPos(ctx, "center");
                    int r = IntegerArgumentType.getInteger(ctx, "radius");
                    Block block = BuiltInRegistries.BLOCK.get(new ResourceLocation(StringArgumentType.getString(ctx, "block")));
                    List<BlockPos> hits = new java.util.ArrayList<>();
                    for (BlockPos p : BlockPos.betweenClosed(c.getX() - r, level.getMinBuildHeight(), c.getZ() - r, c.getX() + r, level.getMaxBuildHeight() - 1, c.getZ() + r)) {
                        if (level.getBlockState(p).is(block)) hits.add(p.immutable());
                    }
                    String out = hits.size() + " x " + block + (hits.isEmpty() ? "" : ": " + hits.subList(0, Math.min(6, hits.size())).stream().map(BlockPos::toShortString).toList());
                    ctx.getSource().sendSuccess(() -> Component.literal(out), false);
                    return hits.size();
                })))))
                // 575 yuvası mı: /scpfacility haunt <konum> — o yapının kaç parçası yuva
                .then(Commands.literal("haunt").then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    BlockPos p = BlockPosArgument.getBlockPos(ctx, "pos");
                    StructureStart start = level.structureManager().getStructureWithPieceAt(p, com.scpkorku.scp575.Scp575.HAUNTS);
                    BoundingBox nest = start.isValid() ? com.scpkorku.scp575.Scp575.nestPiece(level, start) : null;
                    String out = (start.isValid() ? level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getKey(start.getStructure()) : "yapı yok")
                            + " yuva burada=" + com.scpkorku.scp575.CalciumTrap.inLiveHaunt(level, p) + " yuva parçası " + nest
                            + " parça sayısı " + (start.isValid() ? start.getPieces().size() : 0);
                    int h = nest == null ? 0 : 1;
                    ctx.getSource().sendSuccess(() -> Component.literal(out), false);
                    return h;
                })))
                // Yuva yapısına kemik yığınını hemen koyar (oyuncusuz): /scpfacility nest <konum>
                .then(Commands.literal("nest").then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    BlockPos p = BlockPosArgument.getBlockPos(ctx, "pos");
                    StructureStart start = level.structureManager().getStructureWithPieceAt(p, com.scpkorku.scp575.Scp575.HAUNTS);
                    String out = start.isValid() ? com.scpkorku.scp575.BonePileBlock.nest(level, start, null, p.getY()) : "yapı yok";
                    ctx.getSource().sendSuccess(() -> Component.literal(out), false);
                    return 1;
                })))
                // Katman katman kaba harita: /scpfacility dump <köşe> <köşe>
                .then(Commands.literal("dump").then(Commands.argument("from", BlockPosArgument.blockPos())
                        .then(Commands.argument("to", BlockPosArgument.blockPos()).executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    BlockPos a = BlockPosArgument.getBlockPos(ctx, "from"), b = BlockPosArgument.getBlockPos(ctx, "to");
                    StringBuilder out = new StringBuilder();
                    for (int y = a.getY(); y <= b.getY(); y++) {
                        out.append("y=").append(y).append(":");
                        for (int z = a.getZ(); z <= b.getZ(); z++) {
                            out.append(" ");
                            for (int x = a.getX(); x <= b.getX(); x++) {
                                BlockState st = level.getBlockState(new BlockPos(x, y, z));
                                String n = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
                                out.append(st.isAir() ? '.' : n.contains("door") ? 'D' : n.contains("bed") ? 'B' : n.contains("glass") ? 'G'
                                        : n.contains("stairs") ? 'S' : n.contains("slab") ? 's' : n.contains("fence") ? 'F' : n.contains("carpet") ? 'c'
                                        : st.isSolidRender(level, new BlockPos(x, y, z)) ? '#' : '?');
                            }
                        }
                        out.append("\n");
                    }
                    String o = out.toString();
                    ctx.getSource().sendSuccess(() -> Component.literal(o), false);
                    return 1;
                }))))
                // Kutudaki SAVE kipli structure block'ların hepsine diske kaydettirir (redstone yalnız belleğe kaydeder)
                .then(Commands.literal("export").then(Commands.argument("from", BlockPosArgument.blockPos())
                        .then(Commands.argument("to", BlockPosArgument.blockPos()).executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    BlockPos a = BlockPosArgument.getLoadedBlockPos(ctx, "from"), b = BlockPosArgument.getLoadedBlockPos(ctx, "to");
                    int saved = 0;
                    for (BlockPos p : BlockPos.betweenClosed(a, b)) {
                        if (level.getBlockEntity(p) instanceof StructureBlockEntity be && be.getMode() == StructureMode.SAVE && be.saveStructure(true)) saved++;
                    }
                    int n = saved;
                    ctx.getSource().sendSuccess(() -> Component.literal("SAVED " + n), false);
                    return n;
                })))));
    }

    static String taslak(ServerLevel level, BlockPos c) {
        BoundingBox all = place(level, c, List.of(new TesisTaslak(575L, c)));
        StringBuilder out = new StringBuilder("BBOX " + all);
        String[] names = {"scpkorku:tesis/muhafaza", "scpkorku:tesis/yuzey"};
        int[][] boxes = {TesisTaslak.MUHAFAZA, TesisTaslak.YUZEY};
        for (int i = 0; i < 2; i++) {
            BoundingBox b = TesisTaslak.worldBox(c, boxes[i]);
            // Blok kutunun dışında, köşesinin çaprazında durur ki şablona girmesin
            BlockPos at = new BlockPos(b.minX() - 1, b.minY(), b.minZ() - 1);
            level.setBlock(at, Blocks.STRUCTURE_BLOCK.defaultBlockState().setValue(StructureBlock.MODE, StructureMode.SAVE), Block.UPDATE_ALL);
            if (!(level.getBlockEntity(at) instanceof StructureBlockEntity be)) continue;
            CompoundTag tag = be.saveWithoutMetadata();
            tag.putString("name", names[i]);
            tag.putString("author", "SS-out");
            tag.putString("mode", "SAVE");
            tag.putInt("posX", 1);
            tag.putInt("posY", 0);
            tag.putInt("posZ", 1);
            tag.putInt("sizeX", b.getXSpan());
            tag.putInt("sizeY", b.getYSpan());
            tag.putInt("sizeZ", b.getZSpan());
            tag.putBoolean("showboundingbox", true);
            tag.putBoolean("ignoreEntities", true);
            be.load(tag);
            be.setChanged();
            level.sendBlockUpdated(at, be.getBlockState(), be.getBlockState(), Block.UPDATE_ALL);
            out.append(" | ").append(names[i]).append(" @ ").append(at.toShortString()).append(" ").append(b.getXSpan()).append("x")
                    .append(b.getYSpan()).append("x").append(b.getZSpan()).append(be.saveStructure(true) ? " SAVED" : " NOT SAVED");
        }
        return out.toString();
    }

    static BoundingBox build(ServerLevel level, BlockPos c) {
        long seed = 575L;
        return place(level, c, List.of(
                new FacilityMainPiece(seed, c.getX(), c.getY(), c.getZ(), Direction.NORTH, DEPTH),
                new FacilitySurfacePiece(seed, c.getX(), c.getY(), c.getZ(), Direction.NORTH, DEPTH)));
    }

    static BoundingBox place(ServerLevel level, BlockPos c, List<StructurePiece> pieces) {
        long seed = 575L;
        BoundingBox all = pieces.get(0).getBoundingBox();
        for (StructurePiece p : pieces) all = BoundingBox.encapsulatingBoxes(List.of(all, p.getBoundingBox())).orElse(all);
        RandomSource random = RandomSource.create(seed);
        // Dünya üretimindeki gibi chunk chunk: her parça yalnız verilen kutunun içine yazar
        for (int cx = all.minX() >> 4; cx <= all.maxX() >> 4; cx++) {
            for (int cz = all.minZ() >> 4; cz <= all.maxZ() >> 4; cz++) {
                ChunkPos chunk = new ChunkPos(cx, cz);
                level.getChunk(cx, cz);
                BoundingBox box = new BoundingBox(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(),
                        chunk.getMaxBlockX(), level.getMaxBuildHeight() - 1, chunk.getMaxBlockZ());
                for (StructurePiece p : pieces) {
                    p.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), random, box, chunk, c);
                }
            }
        }
        // Dünya üretiminde sonradan yapılan iş: cam, parmaklık ve duvarlar komşularına bağlansın
        for (BlockPos p : BlockPos.betweenClosed(all.minX(), all.minY(), all.minZ(), all.maxX(), all.maxY(), all.maxZ())) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof CrossCollisionBlock || s.getBlock() instanceof WallBlock) {
                BlockState u = Block.updateFromNeighbourShapes(s, level, p);
                if (u != s) level.setBlock(p, u, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        return all;
    }
}
