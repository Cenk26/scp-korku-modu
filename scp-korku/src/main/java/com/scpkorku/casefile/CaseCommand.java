package com.scpkorku.casefile;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.scpkorku.ScpKorku;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Deneme komutları: {@code /scpcase reset} bütün dosyaları kapatır, {@code /scpcase reveal scp575} o dosyayı açıp
 * bütün kanıtlarını bulunmuş sayar.
 */
@Mod.EventBusSubscriber(modid = ScpKorku.MODID)
public final class CaseCommand {
    private CaseCommand() {}

    @SubscribeEvent
    public static void onRegisterCaseCommand(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("scpcase").requires(s -> s.hasPermission(2))
                .then(Commands.literal("reset").executes(ctx -> {
                    CaseFiles.reset(ctx.getSource().getServer());
                    return 1;
                }))
                .then(Commands.literal("reveal").then(Commands.argument("scp", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(ScpCase.ALL.stream().map(ScpCase::id), b))
                        .executes(ctx -> {
                            ScpCase c = ScpCase.byId(StringArgumentType.getString(ctx, "scp"));
                            if (c == null) return 0;
                            MinecraftServer server = ctx.getSource().getServer();
                            CaseFiles.open(server, c.id());
                            c.clues().forEach(clue -> CaseFiles.clue(server, c.id(), clue.id()));
                            return 1;
                        }))));
    }
}
