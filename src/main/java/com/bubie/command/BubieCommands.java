package com.bubie.command;

import com.bubie.Bubie;
import com.bubie.data.DeliveryConsent;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /bubie demo}: says what the demo does to the world around you; {@code /bubie demo confirm} builds it
 * ({@link DemoScene}). Needs cheats (permission level 2), like other world-changing commands.
 * <p>{@code /bubie accept <player>} and {@code /bubie decline <player>}: for everyone. They answer a player whose
 * Bubie wants to deliver items to you ({@link DeliveryConsent}); decline also takes an earlier yes back.
 */
@EventBusSubscriber(modid = Bubie.MOD_ID)
public final class BubieCommands {
    private BubieCommands() {
    }

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("bubie")
                .then(Commands.literal("accept").then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .executes(context -> answer(context, true))))
                .then(Commands.literal("decline").then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .executes(context -> answer(context, false))))
                .then(Commands.literal("demo")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> {
                            context.getSource().sendSuccess(() -> Component.translatable("bubie.demo.confirm", DemoScene.RADIUS * 2 + 1), false);
                            return 1;
                        })
                        .then(Commands.literal("confirm")
                                .executes(context -> {
                                    ServerPlayer player = context.getSource().getPlayerOrException();
                                    Component result = DemoScene.build(player);
                                    context.getSource().sendSuccess(() -> result, false);
                                    return 1;
                                }))));
    }

    private static int answer(CommandContext<CommandSourceStack> context, boolean yes) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        var profiles = GameProfileArgument.getGameProfiles(context, "player");
        if (profiles.size() != 1) throw EntityArgument.ERROR_NOT_SINGLE_PLAYER.create();
        GameProfile owner = profiles.iterator().next();
        DeliveryConsent consent = DeliveryConsent.get(player.server);
        if (yes) consent.accept(player.getUUID(), owner.getId());
        else consent.decline(player.getUUID(), owner.getId());
        String key = "bubie.message.consent." + (yes ? "accepted" : "declined");
        player.sendSystemMessage(Component.translatable(key, owner.getName()));
        ServerPlayer other = player.server.getPlayerList().getPlayer(owner.getId());
        if (other != null && other != player) other.sendSystemMessage(Component.translatable(key + "_owner", player.getGameProfile().getName()));
        return 1;
    }
}
