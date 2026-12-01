package com.cpvp;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryEntryLookup;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Unit;

import java.util.ArrayList;
import java.util.List;

public class CpvpMod implements ModInitializer {

    @Override
    public void onInitialize() {

        // 1. Infinite Totems for Bot1 (Refills every tick when popped)
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (Entity entity : world.iterateEntities()) {
                if (entity instanceof HuskEntity bot && entity.getCommandTags().contains("cpvp_bot")) {
                    if (bot.getOffHandStack().isEmpty()) {
                        bot.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
                    }
                    if (bot.getMainHandStack().isEmpty()) {
                        bot.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
                    }
                }
            }
        });

        // 2. Register Commands: /spawn bot1, /remove, /kit
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {

            // /spawn bot1
            dispatcher.register(CommandManager.literal("spawn")
                .then(CommandManager.literal("bot1")
                    .executes(context -> {
                        ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                        ServerWorld world = context.getSource().getWorld();
                        spawnBot(world, player);
                        player.sendMessage(Text.literal("Spawned Immortal Bot1!").formatted(Formatting.GREEN), false);
                        return 1;
                    })
                )
            );

            // /remove
            dispatcher.register(CommandManager.literal("remove")
                .executes(context -> {
                    ServerWorld world = context.getSource().getWorld();
                    List<Entity> toRemove = new ArrayList<>();
                    for (Entity entity : world.iterateEntities()) {
                        if (entity.getCommandTags().contains("cpvp_bot")) {
                            toRemove.add(entity);
                        }
                    }
                    for (Entity e : toRemove) {
                        e.discard();
                    }
                    context.getSource().sendMessage(Text.literal("Removed " + toRemove.size() + " bots!").formatted(Formatting.RED));
                    return 1;
                })
            );

            // /kit
            dispatcher.register(CommandManager.literal("kit")
                .executes(context -> {
                    ServerPlayerEntity player = context.getSource().getPlayerOrThrow();
                    ServerWorld world = context.getSource().getWorld();
                    openKitMenu(player, world);
                    return 1;
                })
            );
        });
    }

    private void spawnBot(ServerWorld world, ServerPlayerEntity player) {
        HuskEntity bot = new HuskEntity(EntityType.HUSK, world);

        bot.refreshPositionAndAngles(player.getX(), player.getY(), player.getZ(), player.getYaw(), 0);
        bot.addCommandTag("cpvp_bot");
        bot.setCustomName(Text.literal("Bot1").formatted(Formatting.RED));
        bot.setCustomNameVisible(true);
        bot.setPersistent();
        bot.setSilent(true);

        // Doesn't walk or attack, but still takes crystal & mace knockback
        bot.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, -1, 255, false, false));
        bot.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, -1, 255, false, false));

        RegistryEntryLookup<Enchantment> enchants = world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);

        bot.equipStack(EquipmentSlot.HEAD, createArmor(Items.NETHERITE_HELMET, enchants));
        bot.equipStack(EquipmentSlot.CHEST, createArmor(Items.NETHERITE_CHESTPLATE, enchants));
        bot.equipStack(EquipmentSlot.LEGS, createArmor(Items.NETHERITE_LEGGINGS, enchants));
        bot.equipStack(EquipmentSlot.FEET, createArmor(Items.NETHERITE_BOOTS, enchants));

        bot.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        bot.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));

        for (EquipmentSlot slot : EquipmentSlot.values()) {
            bot.setEquipmentDropChance(slot, 0.0f);
        }

        world.spawnEntity(bot);
    }

    private void openKitMenu(ServerPlayerEntity player, ServerWorld world) {
        SimpleInventory guiInventory = new SimpleInventory(27);

        // End Crystal Logo in the middle of the chest (Slot 13)
        ItemStack crystalLogo = new ItemStack(Items.END_CRYSTAL);
        crystalLogo.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Crystal + Mace Kit").formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD));
        guiInventory.setStack(13, crystalLogo);

        player.openHandledScreen(new SimpleNamedScreenHandlerFactory((syncId, playerInventory, p) ->
            new GenericContainerScreenHandler(ScreenHandlerType.GENERIC_9X3, syncId, playerInventory, guiInventory, 3) {
                @Override
                public void onSlotClick(int slotIndex, int button, SlotActionType actionType, PlayerEntity clickingPlayer) {
                    if (slotIndex == 13) {
                        if (clickingPlayer instanceof ServerPlayerEntity serverPlayer) {
                            giveCpvpMaceKit(serverPlayer, world);
                            serverPlayer.closeHandledScreen();
                            serverPlayer.sendMessage(Text.literal("Equipped Full Crystal + Mace Kit!").formatted(Formatting.GREEN), true);
                        }
                        return;
                    }
                    if (slotIndex >= 0 && slotIndex < 27) return;
                    super.onSlotClick(slotIndex, button, actionType, clickingPlayer);
                }
            }, Text.literal("Kit Menu")));
    }

    private void giveCpvpMaceKit(ServerPlayerEntity player, ServerWorld world) {
        PlayerInventory inv = player.getInventory();
        inv.clear();

        RegistryEntryLookup<Enchantment> enchants = world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);

        // Full Netherite Armor
        player.equipStack(EquipmentSlot.HEAD, createArmor(Items.NETHERITE_HELMET, enchants));
        player.equipStack(EquipmentSlot.CHEST, createArmor(Items.NETHERITE_CHESTPLATE, enchants));
        player.equipStack(EquipmentSlot.LEGS, createArmor(Items.NETHERITE_LEGGINGS, enchants));
        ItemStack boots = createArmor(Items.NETHERITE_BOOTS, enchants);
        boots.addEnchantment(enchants.getOrThrow(Enchantments.FEATHER_FALLING), 4);
        player.equipStack(EquipmentSlot.FEET, boots);

        // Weapons & Tools
        ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
        sword.set(DataComponentTypes.UNBREAKABLE, Unit.INSTANCE);
        sword.addEnchantment(enchants.getOrThrow(Enchantments.SHARPNESS), 5);

        ItemStack mace = new ItemStack(Items.MACE);
        mace.set(DataComponentTypes.UNBREAKABLE, Unit.INSTANCE);
        mace.addEnchantment(enchants.getOrThrow(Enchantments.DENSITY), 5);
        mace.addEnchantment(enchants.getOrThrow(Enchantments.WIND_BURST), 3);

        ItemStack pickaxe = new ItemStack(Items.NETHERITE_PICKAXE);
        pickaxe.set(DataComponentTypes.UNBREAKABLE, Unit.INSTANCE);
        pickaxe.addEnchantment(enchants.getOrThrow(Enchantments.EFFICIENCY), 5);

        // Hotbar
        inv.setStack(0, sword);
        inv.setStack(1, new ItemStack(Items.END_CRYSTAL, 64));
        inv.setStack(2, new ItemStack(Items.OBSIDIAN, 64));
        inv.setStack(3, new ItemStack(Items.RESPAWN_ANCHOR, 64));
        inv.setStack(4, new ItemStack(Items.GLOWSTONE, 64));
        inv.setStack(5, mace);
        inv.setStack(6, new ItemStack(Items.WIND_CHARGE, 64));
        inv.setStack(7, new ItemStack(Items.GOLDEN_APPLE, 64));
        inv.setStack(8, new ItemStack(Items.ENDER_PEARL, 16));

        // Offhand Totem
        player.setStackInHand(Hand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));

        // Inventory Extras + Totems
        inv.setStack(9, pickaxe);
        inv.setStack(10, new ItemStack(Items.END_CRYSTAL, 64));
        inv.setStack(11, new ItemStack(Items.OBSIDIAN, 64));
        inv.setStack(12, new ItemStack(Items.WIND_CHARGE, 64));
        inv.setStack(13, new ItemStack(Items.ENDER_PEARL, 16));

        for (int i = 14; i < 36; i++) {
            inv.setStack(i, new ItemStack(Items.TOTEM_OF_UNDYING));
        }
    }

    private ItemStack createArmor(Item item, RegistryEntryLookup<Enchantment> enchants) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponentTypes.UNBREAKABLE, Unit.INSTANCE);
        stack.addEnchantment(enchants.getOrThrow(Enchantments.PROTECTION), 4);
        return stack;
    }
                                       }
