package com.scpkorku.scp469;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.scpkorku.ModRegistry;
import com.scpkorku.ScpKorku;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Deneme komutları: {@code /scp469 summon|wake|sleep|bell|grow|voices|where|status}. */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class Scp469Command {
    private Scp469Command() {}

    @SubscribeEvent
    public static void onRegisterScp469(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("scp469").requires(s -> s.hasPermission(2))
                .then(Commands.literal("summon").executes(c -> summon(c, Scp469.SIZE_START))
                        .then(Commands.argument("boyut", FloatArgumentType.floatArg(Scp469.SIZE_MIN, Scp469.SIZE_MAX))
                                .executes(c -> summon(c, FloatArgumentType.getFloat(c, "boyut")))))
                .then(Commands.literal("wake").executes(c -> with(c, a -> a.rouse(1.06F))))
                .then(Commands.literal("sleep").executes(c -> with(c, a -> a.rouse(0.0F))))
                .then(Commands.literal("bell").executes(c -> with(c, a -> {
                    BlockPos at = BlockPos.containing(c.getSource().getPosition());
                    if (a.sealed()) a.breakout(c.getSource().getLevel(), at);
                    else a.called(c.getSource().getLevel(), at);
                })))
                .then(Commands.literal("grow").then(Commands.argument("boyut", FloatArgumentType.floatArg(Scp469.SIZE_MIN, Scp469.SIZE_MAX))
                        .executes(c -> with(c, a -> a.setSize(FloatArgumentType.getFloat(c, "boyut"))))))
                .then(Commands.literal("voices").then(Commands.argument("ses", IntegerArgumentType.integer(1, 99))
                        .executes(c -> with(c, a -> a.setVoices(IntegerArgumentType.getInteger(c, "ses"))))))
                .then(Commands.literal("where").executes(Scp469Command::where))
                .then(Commands.literal("status").executes(c -> with(c, a -> a.describe().forEach(line -> say(c, line))))));
    }

    private static int summon(CommandContext<CommandSourceStack> c, float size) {
        ServerLevel level = c.getSource().getLevel();
        Vec3 at = c.getSource().getPosition().add(Vec3.directionFromRotation(0, c.getSource().getRotation().y).scale(size + 7));
        AngelEntity a = ModRegistry.ANGEL.get().create(level);
        if (a == null) return 0;
        a.setSize(size);
        BlockPos p = BlockPos.containing(at);
        for (int i = 0; i < 12 && !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP); i++) p = p.below();
        a.setPos(at.x, p.getY(), at.z);
        a.setYRot(c.getSource().getRotation().y + 180); // yüzü çağırana dönük
        level.addFreshEntity(a);
        say(c, "SCP-469: " + p.toShortString());
        return 1;
    }

    private static int with(CommandContext<CommandSourceStack> c, Consumer<AngelEntity> action) throws CommandSyntaxException {
        AngelEntity a = Angels.nearest(c.getSource().getLevel(), c.getSource().getPosition(), 400);
        if (a == null) {
            c.getSource().sendFailure(Component.translatable("commands.scpkorku.scp469_none"));
            return 0;
        }
        action.accept(a);
        return 1;
    }

    private static int where(CommandContext<CommandSourceStack> c) {
        Map<UUID, BlockPos> all = Angels.of(c.getSource().getLevel()).places();
        if (all.isEmpty()) c.getSource().sendFailure(Component.translatable("commands.scpkorku.scp469_none"));
        all.values().forEach(p -> say(c, "SCP-469: " + p.toShortString()));
        return all.size();
    }

    private static void say(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text), false);
    }
}
